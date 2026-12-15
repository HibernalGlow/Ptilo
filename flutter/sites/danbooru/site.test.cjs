const test = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const fs = require('node:fs');
const code = fs.readFileSync('../../lib/workspace/ptilo_qjs_danbooru.dart','utf8').split("danbooruQjsBundle = r'''")[1].split("'''")[0];
const baseUrl='https://example.test';
function fixture(data=[]) {
  const calls=[];
  const site=vm.runInNewContext(code+'\nmodule.exports;', {module:{exports:{}},fetch:async (url, options)=>{
    assert.match(options.headers['User-Agent'], /^Ptilo\//);
    calls.push(new URL(url));
    return {ok:true,text:async()=>JSON.stringify(data)};
  }});
  return {calls,site};
}
test('unlimited ratings and unique tags, explicit order wins', async()=>{
  const {calls,site}=fixture();
  await site.search({baseUrl,query:'one one two',ratings:['safe']});
  await site.search({baseUrl,query:'one order:score',sort:'date_asc'});
  assert.equal(calls[0].searchParams.get('tags'),'one one two rating:g');
  assert.equal(calls[1].searchParams.get('tags'),'one order:score');
});
test('rejects over-limit anonymous requests without dropping terms', async()=>{
  const {calls,site}=fixture();
  const result=await site.search({baseUrl,query:'one two',sort:'score_desc'});
  assert.equal(result.errorCode,'tag_limit');
  assert.equal(calls.length,0);
  await site.search({baseUrl,query:'one two three',login:'fixture',apiKey:'fixture'});
  assert.equal(calls[0].searchParams.get('tags'),'one two three');
});
test('date, score, update and favorites use Danbooru order', async()=>{
  const {calls,site}=fixture();
  for(const sort of ['date_asc','score_desc','updated_desc','fav_desc']) await site.search({baseUrl,sort});
  assert.deepEqual(calls.map(u=>u.searchParams.get('tags')),['order:id_asc','order:score','order:updated','order:favcount']);
});
test('original video and artist tags are distinct from sample and uploader',async()=>{
  const {site}=fixture({id:9,tag_string_artist:'artist_request author',tag_string_character:'c',file_ext:'webm',file_url:'original',large_file_url:'sample',uploader_name:'other',rating:'s',file_size:55});
  const post=await site.getDetail({baseUrl,postId:'9'});
  assert.equal(post.authorName,'author');
  assert.equal(post.uploaderName,'other');
  assert.equal(post.tagGroups.character[0],'c');
  assert.equal(post.originalUrl,'original');
  assert.equal(post.rating,'sensitive');
  assert.equal(post.primaryFileType,'video');
  await assert.rejects(site.getDetail({baseUrl,postId:'10'}));
});
test('no fabricated original or artist',async()=>{
  const {site}=fixture({id:1,preview_file_url:'preview',uploader_name:'other'});
  const post=await site.getDetail({baseUrl,postId:'1'});
  assert.equal(post.authorName,'');
  assert.equal(post.originalUrl,'');
});
test('explicit uploader projection never replaces missing artist',async()=>{
  const {site,calls}=fixture({id:11,uploader:{name:'poster'},tag_string_general:'sky'});
  const post=await site.getDetail({baseUrl,postId:'11'});
  assert.ok(calls[0].searchParams.get('only').includes('uploader[name]'));
  assert.equal(post.uploaderName,'poster');
  assert.equal(post.authorName,'');
});
test('multi-rating emits comma syntax and respects user negated rating',async()=>{
  const {calls,site}=fixture();
  await site.search({baseUrl,query:'sky',ratings:['general','sensitive']});
  await site.search({baseUrl,query:'sky -rating:e',ratings:['general']});
  assert.equal(calls[0].searchParams.get('tags'),'sky rating:g,s');
  assert.equal(calls[1].searchParams.get('tags'),'sky -rating:e');
});
