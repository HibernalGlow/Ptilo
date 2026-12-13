const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const bundle = fs.readFileSync(path.join(__dirname, '../../lib/workspace/ptilo_qjs_hybooru.dart'), 'utf8')
  .split("hybooruQjsBundle = r'''")[1].split("'''")[0];

function load(fetchImpl) {
  const ctx = { module: { exports: {} }, fetch: fetchImpl };
  vm.runInNewContext(bundle, ctx);
  return ctx.module.exports;
}

test('search builds Hybooru file/thumbnail URLs from sha256 hash', async () => {
  const site = load(async () => ({
    ok: true, status: 200,
    text: async () => JSON.stringify({
      posts: [{
        id: 301, sha256: 'deadbeef', extension: '.webp',
        width: 800, height: 600, tags: { arknights: 10, owl: 4 },
      }],
    }),
  }));

  const res = await site.search({ baseUrl: 'http://localhost:8080', page: 1 });
  assert.equal(res.items[0].nativeId, '301');
  assert.equal(res.items[0].originalUrl, 'http://localhost:8080/files/fdeadbeef.webp');
  assert.equal(res.items[0].previewUrl, 'http://localhost:8080/files/tdeadbeef.thumbnail');
  assert.equal(res.items[0].tags.length, 2);
});
