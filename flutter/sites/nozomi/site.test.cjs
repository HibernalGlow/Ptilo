const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const bundle = fs.readFileSync(path.join(__dirname, '../../lib/workspace/ptilo_qjs_nozomi.dart'), 'utf8')
  .split("nozomiQjsBundle = r'''")[1].split("'''")[0];

function load(fetchImpl) {
  const ctx = { module: { exports: {} }, fetch: fetchImpl };
  vm.runInNewContext(bundle, ctx);
  return ctx.module.exports;
}

test('search decodes big-endian u32 binary .nozomi index and loads post JSON', async () => {
  const buf = new ArrayBuffer(4);
  new DataView(buf).setUint32(0, 123456, false);

  const site = load(async (url) => {
    if (url.endsWith('.nozomi')) {
      return { ok: true, status: 206, arrayBuffer: async () => buf };
    }
    return {
      ok: true, status: 200,
      text: async () => JSON.stringify({
        postid: 123456,
        dataid: 'abcdef987',
        type: 'png',
        width: 1440,
        height: 2560,
        artist: [{ tag: 'demo_artist' }],
        general: [{ tag: 'solo' }],
      }),
    };
  });

  const res = await site.search({ baseUrl: 'https://example.test', page: 1, limit: 10 });
  assert.equal(res.items.length, 1);
  assert.equal(res.items[0].nativeId, '123456');
  assert.equal(res.items[0].authorName, 'demo_artist');
  assert.match(res.items[0].originalUrl, /7\/98\/abcdef987\.webp$/);
});
