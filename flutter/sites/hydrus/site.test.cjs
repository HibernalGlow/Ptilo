const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const bundle = fs.readFileSync(path.join(__dirname, '../../lib/workspace/ptilo_qjs_hydrus.dart'), 'utf8')
  .split("hydrusQjsBundle = r'''")[1].split("'''")[0];

function load(fetchImpl) {
  const ctx = { module: { exports: {} }, fetch: fetchImpl };
  vm.runInNewContext(bundle, ctx);
  return ctx.module.exports;
}

test('search chains search_files + file_metadata and forwards access key header', async () => {
  const seen = [];
  const site = load(async (url, opts) => {
    seen.push({ url, key: opts.headers['Hydrus-Client-API-Access-Key'] });
    if (url.includes('/search_files')) {
      return { ok: true, status: 200, text: async () => JSON.stringify({ file_ids: [101, 102] }) };
    }
    return {
      ok: true, status: 200,
      text: async () => JSON.stringify({
        metadata: [{
          file_id: 101, hash: 'deadbeef', width: 1000, height: 1000, mime: 'image/png',
          tags: { svc1: { display_tags: { '0': ['character:ptilopsis', '1girl'] } } },
        }],
      }),
    };
  });

  const res = await site.search({ baseUrl: 'http://localhost:45869', apiKey: 'demo-key', page: 1, limit: 1 });
  assert.equal(seen[0].key, 'demo-key');
  assert.equal(res.items[0].nativeId, '101');
  assert.equal(res.items[0].mediaHeaders['Hydrus-Client-API-Access-Key'], 'demo-key');
  assert.equal(res.hasNext, true);
});
