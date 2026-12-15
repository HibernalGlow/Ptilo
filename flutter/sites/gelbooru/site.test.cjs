const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const code = fs.readFileSync('../../lib/workspace/ptilo_qjs_gelbooru.dart','utf8').split("'''")[3];

function plugin(body, inspect = () => {}, status = 200) {
  const fetch = async (url, options) => {
    inspect(new URL(url),options);
    return new Response(body,{status});
  };
  return vm.runInNewContext(code,{module:{exports:{}},fetch});
}
const detail = '<section data-id="42" data-tags="sky water" data-rating="general" data-width="1200" data-height="800"></section>' +
  '<a href="/images/example.jpg">Original image</a><h2>User Comments:</h2><br />';
const end = '<div id="paginator">';
const postId = '42';

test('latest navigation, encoded mirror links and no fabricated capabilities', () => {
  const site = plugin('');
  assert.equal(JSON.stringify(site.getNavigation().items),JSON.stringify([{id:'home',views:[{id:'latest',method:'search'}]}]));
  assert.equal(site.getInfo().functions.includes('getRelated'),false);
  const links = site.buildWebLinks({baseUrl:'https://mirror.test/',postId,tag:'a&b',artist:'x y'});
  assert.equal(links.postUrl,'https://mirror.test/index.php?page=post&s=view&id=42');
  assert.ok(links.tagUrl.endsWith('tags=a%26b'));
  assert.ok(links.artistUrl.endsWith('tags=x%20y'));
});

test('public offsets, cookie, deduplication and thumbnail-only cards', async () => {
  const card = '<a href="?page=post&amp;s=view&amp;id=42"><img src="/thumbnails/a.jpg" title="water score:4 rating:general"></a>';
  const site = plugin(card+card+'<a href="?page=post&amp;s=list&amp;pid=84">3</a>',(url,options) => {
    assert.equal(options.headers.Cookie,'example=1');
    assert.equal(url.searchParams.get('pid'),'42');
    assert.equal(url.searchParams.get('tags'),'water rating:general');
  });
  const result = await site.search({page:2,query:'water',ratings:['safe'],sort:'date_desc',cookie:'example=1'});
  assert.equal(result.items.length,1);
  assert.equal(result.items[0].originalUrl,'');
  assert.equal(result.items[0].nativeId,postId);
  assert.equal(result.nextPage,3);
});

test('DAPI page index and total', async () => {
  const response = {'@attributes':{count:43},post:[{id:42,tags:'water',rating:'general',file_url:'/images/a.jpg'}]};
  const site = plugin(JSON.stringify(response),url => {
    assert.equal(url.searchParams.get('pid'),'1');
    assert.equal(url.searchParams.get('limit'),'42');
    assert.equal(url.searchParams.get('api_key'),'test&key');
    assert.equal(url.searchParams.get('user_id'),'7');
  });
  const result = await site.search({page:2,userId:'7',apiKey:'test&key'});
  assert.equal(result.hasNext,false);
  assert.equal(result.items[0].nativeId,postId);
});

test('login failures and malformed pages propagate, genuine empty page succeeds', async () => {
  await assert.rejects(plugin('').search({userId:'7'}),/credentials/);
  await assert.rejects(plugin('',undefined,401).search({userId:'7',apiKey:'test'}),/401/);
  await assert.rejects(plugin('<html>Login</html>').search({}),/listing/);
  await assert.rejects(plugin('{"success":false}').autocomplete({query:'water'}));
  assert.equal((await plugin('<h1>Nobody here but us chickens!</h1>').search({})).items.length,0);
});

test('autocomplete keeps underscores, encodes terms and honors limit', async () => {
  const site = plugin('[{"value":"blue_sky","label":"blue sky"},{"value":"sky"}]',url => {
    assert.equal(url.searchParams.get('term'),'sky&');
    assert.equal(url.searchParams.get('type'),'tag_query');
  });
  const result = await site.autocomplete({query:'sky&',limit:1});
  assert.equal(result.items.length,1);
  assert.equal(result.items[0].name,'blue_sky');
});

test('matching detail, empty comments and nonempty comments', async () => {
  const site = plugin(detail+end);
  assert.equal((await site.getDetail({postId})).nativeId,postId);
  await assert.rejects(site.getDetail({postId:'43'}),/mismatch/);
  assert.equal((await site.getComments({postId})).items.length,0);
  const comment = '<div class="commentBody "><a><b>Guest</b></a> commented at 2010-10-18 03:07:29 &raquo; #123<br /><br />Sky &amp; water<br /><br /><span style="font-size: .9em;">';
  const result = await plugin(detail+comment+end).getComments({postId});
  assert.equal(result.items[0].body,'Sky & water');
  assert.equal(result.items[0].id,'123');
});

test('explicit sorting takes precedence and safe aliases normalize once', async () => {
  const empty = '<h1>Nobody here but us chickens!</h1>';
  for (const [query,sort,expected] of [
    ['sky rating:safe sort:random:123','popular_desc','sky rating:general sort:random:123'],
    ['sky','updated_desc','sky rating:general sort:updated:desc'],
    ['sky','date_asc','sky rating:general sort:id:asc'],
    ['sky','popular_desc','sky rating:general sort:score:desc'],
  ]) {
    let actual;
    await plugin(empty,url => {actual = url.searchParams.get('tags');})
      .search({query,sort,ratings:['safe','general']});
    assert.equal(actual,expected);
  }
});

test('prefer original dimensions and never offer samples as originals', async () => {
  const page = detail + '<li>Size: 1978x2048<br /></li><img id="image" src="/samples/sample_42.jpg">';
  const item = await plugin(page).getDetail({postId});
  assert.equal(item.width, 1978);
  assert.equal(item.height, 2048);
  assert.equal(item.originalUrl, 'https://gelbooru.com/images/example.jpg');
  const limited = await plugin(page.replace('/images/example.jpg', '/samples/sample_42.jpg')).getDetail({postId});
  assert.equal(limited.originalUrl, '');
  assert.equal(limited.pageUrls.length, 0);
});

test('video poster stays separate from original and player fallback', async () => {
  const player = '<video id="gelcomVideoPlayer" poster="/poster.jpg"><source src="/play.mp4"></video>';
  const section = '<li>Id: 42<br /></li><li>Rating: General<br /></li><li>Size: 1920x1080<br /></li>';
  for (const original of ['','/original.webm']) {
    const result = await plugin(section+'<meta property="og:image" content="'+original+'">'+player)
      .getDetail({postId});
    assert.equal(result.primaryFileType,'video');
    assert.equal(result.width,1920);
    assert.equal(result.rating,'general');
    assert.equal(result.previewUrl,'https://gelbooru.com/poster.jpg');
    assert.equal(result.originalUrl,'https://gelbooru.com'+(original || '/play.mp4'));
  }
});

test('comment offsets are multiples of ten, independent of post list size', async () => {
  let offset;
  const site = plugin(detail+end+'<a href="?id=42&amp;pid=20">3</a></div>',url => {
    offset = url.searchParams.get('pid');
  });
  const result = await site.getComments({postId,page:2});
  assert.equal(offset,'10');
  assert.equal(result.hasNext,true);
  await assert.rejects(site.getComments({postId,page:0}),/page/);
});

test('detail groups typed tags, separates artists from uploader and preserves origin', async () => {
  const rows = [['artist','first artist'],['artist','second'],['copyright','series'],
    ['character','hero'],['metadata','highres'],['general','sky'],['species','bird']];
  const markup = rows.map(([kind,name]) =>
    '<li class="tag-type-'+kind+'"><a href="?page=wiki&amp;s=list">?</a>'+
    '<a href="?page=post&amp;s=list&amp;tags='+name+'">'+name+'</a></li>').join('');
  const info = '<li>Posted: 2010-10-18 03:00:53<br /> Uploader: <a href="#">Alice</a></li>'+
    '<li>Source: <a href="https://example.org/art">link</a></li>';
  const item = await plugin(detail+markup+info).getDetail({postId});
  assert.deepEqual(JSON.parse(JSON.stringify(item.tagGroups)),{
    artist:['first_artist','second'],copyright:['series'],character:['hero'],
    meta:['highres'],general:['sky'],species:['bird'],
  });
  assert.equal(item.authorNativeId,'first_artist');
  assert.equal(item.authorName,'first_artist');
  assert.equal(item.uploaderName,'Alice');
  assert.equal(item.originUrl,'https://example.org/art');
  assert.equal(item.publishedAt,'2010-10-18 03:00:53');
  assert.equal(item.tags.filter(tag => tag === 'sky').length,1);
  assert.equal(item.fileSize,undefined);
  assert.equal(item.totalBookmarks,undefined);
  const unknown = await plugin(detail+info).getDetail({postId});
  assert.equal(unknown.authorName,'');
  assert.equal(unknown.authorNativeId,'');
});

test('DAPI supplies original file metadata without guessing artist from owner', async () => {
  const post = {id:42,owner:'Alice',tags:'tree',file_url:'/images/example.png',rating:'general',
    file_size:'1705',md5:'a'.repeat(32),fav_count:0,score:12};
  const site = plugin(JSON.stringify({'@attributes':{count:1},post:[post]}));
  const [item] = (await site.search({userId:'7',apiKey:'fixture'})).items;
  assert.equal(item.fileSize,1705);
  assert.equal(item.totalBookmarks,0);
  assert.equal(item.md5,post.md5);
  assert.equal(item.authorName,'');
  assert.equal(item.uploaderName,'Alice');
  assert.equal(item.originalUrl,'https://gelbooru.com/images/example.png');
});

test('random sort and user rating metatags are preserved', async () => {
  const empty = '<h1>Nobody here but us chickens!</h1>';
  const seen = [];
  const site = plugin(empty, url => { seen.push(url.searchParams.get('tags')); });
  await site.search({query:'sky',sort:'random'});
  await site.search({query:'sky -rating:explicit',ratings:['general']});
  assert.equal(seen[0],'sky sort:random');
  assert.equal(seen[1],'sky -rating:explicit');
  assert.ok(site.getInfo().ptilo.sorts.includes('random'));
});
