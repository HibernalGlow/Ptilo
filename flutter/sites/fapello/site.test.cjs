const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const bundle = fs.readFileSync(path.join(__dirname, '../../lib/workspace/ptilo_qjs_fapello.dart'), 'utf8')
  .split("fapelloQjsBundle = r'''")[1].split("'''")[0];

function load(fetchImpl) {
  const ctx = { module: { exports: {} }, fetch: fetchImpl };
  vm.runInNewContext(bundle, ctx);
  return ctx.module.exports;
}

test('search maps JSON API media with video filter and detects Cloudflare challenge', async () => {
  const site = load(async () => ({
    ok: true, status: 200,
    text: async () => JSON.stringify([
      { id: 5, type: '1', newUrl: 'https://cdn.example.test/5.jpg', newUrlThumb: 'https://cdn.example.test/5_t.jpg', likes: '7', lastUpdate: '1700000000' },
      { id: 6, type: '2', newUrl: 'https://cdn.example.test/6.mp4' },
    ]),
  }));

  const vids = await site.search({ baseUrl: 'https://example.test', query: 'anna video', page: 1 });
  assert.equal(vids.items.length, 1);
  assert.equal(vids.items[0].nativeId, 'anna:6');
  assert.equal(vids.items[0].primaryFileType, 'video');

  const blocked = load(async () => ({ ok: false, status: 403, text: async () => '<html>Just a moment...</html>' }));
  await assert.rejects(() => blocked.search({ baseUrl: 'https://example.test', query: 'anna', page: 1 }), /Cloudflare/);
});
