const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const bundle = fs.readFileSync(path.join(__dirname, '../../lib/workspace/ptilo_qjs_shimmie2.dart'), 'utf8')
  .split("shimmie2QjsBundle = r'''")[1].split("'''")[0];

function load(fetchImpl) {
  const ctx = { module: { exports: {} }, fetch: fetchImpl };
  vm.runInNewContext(bundle, ctx);
  return ctx.module.exports;
}

test('search parses Shimmie2 Danbooru XML posts and resolves relative URLs', async () => {
  const site = load(async () => ({
    ok: true, status: 200,
    text: async () => `<posts count="1">
      <post id="4201" md5="abc123" file_url="/_images/abc123/4201.png"
            preview_url="/_thumbs/abc123/thumb.jpg" width="1920" height="1080"
            rating="s" tags="arknights ptilopsis &amp;owl" score="17" author="hibernal" />
    </posts>`,
  }));

  const res = await site.search({ baseUrl: 'https://example.test', page: 1 });
  assert.equal(res.items.length, 1);
  assert.equal(res.items[0].nativeId, '4201');
  assert.equal(res.items[0].originalUrl, 'https://example.test/_images/abc123/4201.png');
  assert.deepEqual([...res.items[0].tags], ['arknights', 'ptilopsis', '&owl']);
  assert.equal(res.items[0].score, 17);
});
