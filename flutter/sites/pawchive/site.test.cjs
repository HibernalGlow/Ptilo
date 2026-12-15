const test = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const fs = require('node:fs');
const path = require('node:path');

const dart = fs.readFileSync(path.join(__dirname, '../../lib/workspace/ptilo_qjs_pawchive.dart'), 'utf8');
const source = dart.split("pawchiveQjsBundle = r'''\n")[1].split("''';")[0];
const args = {baseUrl: 'https://mirror.example/'};
function load(reply) {
  const module = {};
  async function fetch(url, options) {
    const data = reply(url, options);
    return {ok: !data?.httpError, status:data?.httpError || 200, text: async () => typeof data === 'string' ? data : JSON.stringify(data)};
  }
  vm.runInNewContext(source, {module, fetch});
  return module.exports;
}

test('plugin identity matches the package and Dart registry version', () => {
  const info = load().getInfo();
  assert.equal(info.uuid, 'ptilo.site.pawchive');
  assert.equal(info.version, require('./package.json').version);
  assert.ok(dart.includes("pawchiveQjsVersion = '" + info.version + "'"));
});

test('search uses the configured mirror, offset and image gallery', async () => {
  const plugin = load(url => {
    assert.equal(url, 'https://mirror.example/api/v1/posts?o=50&q=a%20b');
    return [{service:'s', user:'u', id:'1', file:{path:'/a.jpg'},
      attachments:[{path:'/a.jpg'}, {path:'/b.zip'}]}];
  });
  const page = await plugin.search({...args, page:2, query:'a b'});
  assert.equal(page.items[0].nativeId, 's:u:1');
  assert.deepEqual([...page.items[0].pageUrls], ['https://mirror.example/data/a.jpg']);
  assert.equal(page.hasNextPage, false);
});

test('preview-only posts keep a thumbnail without claiming a download or dimensions', async () => {
  const plugin = load(() => [{service:'s',user:'u',id:'1',
    file:{path:'/a.jpg',preview_only:true}, attachments:[{path:'/b.zip'}]}]);
  const {items:[post]} = await plugin.search(args);
  assert.ok(post.previewUrl);
  assert.equal(post.attachments[0].previewOnly,true);
  assert.equal(post.attachments[1].kind,'file');
  assert.equal(post.originalUrl,'');
  assert.equal(post.pageUrls.length,0);
  assert.equal(post.width,undefined);
});

test('popular preserves the server order and period', async () => {
  const plugin = load(url => {
    assert.equal(url, 'https://mirror.example/posts/popular?period=week&date=2026-12-01&o=0');
    return [3,1,2].map(id => '<article><a href="/s/user/u/post/' + id + '"></a></article>').join('');
  });
  const page = await plugin.popular({...args, range:'week', date:'2026-12-01'});
  assert.deepEqual(Array.from(page.items, row => row.id), ['s:u:3','s:u:1','s:u:2']);
});

test('signed-out writes fail before any request', async () => {
  const plugin = load(() => assert.fail('Unexpected request'));
  await assert.rejects(plugin.toggleFavorite(args), /login required/);
  await assert.rejects(plugin.toggleFollow(args), /login required/);
});
test('404 alone is insufficient evidence for an empty comment feed', async () => {
  const input = {...args,postId:'s:1:2'};
  const reply = html => load(url => url.includes('/api/') ? {httpError:404} : html);
  assert.equal((await reply('<div class="post__comments--no-comments"></div>').getComments(input)).items.length,0);
  await assert.rejects(reply('<body>unavailable</body>').getComments(input),/404/);
  await assert.rejects(load(()=>({httpError:403})).getComments(input),/403/);
});

test('detail, comments and related keep composite identity and separate file types', async () => {
  const input = {...args,postId:'s:1:2'};
  const post = {id:'2',user:'1',service:'s',content:'<p>A &amp; B</p>',
    attachments:['test.gif','test.mp4','test.zip'].map(name=>({path:'/'+name}))};
  const plugin = load(url => url.endsWith('/comments') ? [{id:3,content:'OK',commenter_name:'Test'}]
    : url.includes('/post/') ? {post} : [post,{...post,id:'3'}]);
  const detail = await plugin.getDetail(input);
  assert.equal(detail.caption,'A & B');
  assert.equal(detail.pageUrls.length,1);
  assert.deepEqual(Array.from(detail.attachments,f=>f.kind),['image','video','file']);
  assert.equal((await plugin.getComments(input)).items[0].body,'OK');
  assert.deepEqual(Array.from((await plugin.getRelated(input)).items,p=>p.id),['s:1:3']);
  assert.equal(plugin.buildWebLinks({...args,artist:'booru:pawarchive:s:1'}).artistUrl,
    'https://mirror.example/s/user/1');
  await assert.rejects(plugin.getDetail({...input,postId:'s:2:3'}),/mismatch/);
});

test('favorite and follow send the explicit target state once', async () => {
  const requests = [];
  const plugin=load((url,options) => {
    requests.push([url.replace('https://mirror.example/api/v1/favorites/',''),options.method]);
    return '';
  });
  const input={...args,postId:'s:1:2',cookie:'test-fixture'};
  for (const enabled of [true,false]) {
    await plugin.toggleFavorite({...input,favorite:enabled});
    await plugin.toggleFollow({...input,following:enabled});
  }
  assert.deepEqual(requests,[['post/s/1/2','POST'],['creator/s/1','POST'],
    ['post/s/1/2','DELETE'],['creator/s/1','DELETE']]);
  await assert.rejects(plugin.toggleFollow(input),/target state/);
});

test('reject malformed payloads, preserve empty pages, hash and creator paging', async () => {
  await assert.rejects(load(()=>({})).search(args),/Invalid posts/);
  assert.equal((await load(()=>[]).search(args)).items.length,0);
  await assert.rejects(load().searchHash({...args,hash:'bad'}),/SHA-256/);
  const creators = Array.from({length:52},(_,id)=>({id,name:'X'}));
  assert.equal((await load(()=>creators).getCreators({...args,page:2})).items.length,2);
});

test('search extracts tag: and service: tokens alongside plain text query', async () => {
  let requestedUrl = '';
  const plugin = load(url => {
    requestedUrl = url;
    return [
      {service:'patreon', user:'1', id:'10', file:{path:'/a.jpg'}},
      {service:'fanbox', user:'2', id:'11', file:{path:'/b.jpg'}},
    ];
  });
  const page = await plugin.search({...args, query:'sketch tag:psd tag:wip service:fanbox'});
  assert.equal(requestedUrl, 'https://mirror.example/api/v1/posts?o=0&q=sketch&tag=psd&tag=wip');
  assert.equal(page.items.length, 1);
  assert.equal(page.items[0].creatorService, 'fanbox');
});
