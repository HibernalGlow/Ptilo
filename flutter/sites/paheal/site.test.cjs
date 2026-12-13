const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const bundle = fs.readFileSync(path.join(__dirname, '../../lib/workspace/ptilo_qjs_paheal.dart'), 'utf8')
  .split("pahealQjsBundle = r'''")[1].split("'''")[0];

function load(fetchImpl) {
  const ctx = { module: { exports: {} }, fetch: fetchImpl };
  vm.runInNewContext(bundle, ctx);
  return ctx.module.exports;
}

test('search parses Paheal shm-thumb HTML and handles single-post fallback', async () => {
  const site = load(async () => ({
    ok: true, status: 200,
    text: async () => `<div class="shm-thumb thumb" data-post-id="7" data-tags="Owl Night" data-ext="jpg" title="Owl // 800x600 // 1MB"><img src="/thumbs/7.jpg"><a href="https://cdn.example.test/7.jpg">File Only</a></div>`,
  }));

  const res = await site.search({ baseUrl: 'https://example.test', page: 1 });
  assert.equal(res.items.length, 1);
  assert.equal(res.items[0].width, 800);
  assert.equal(res.items[0].height, 600);
  assert.deepEqual([...res.items[0].tags], ['owl', 'night']);
  assert.equal(res.items[0].previewUrl, 'https://example.test/thumbs/7.jpg');
});
