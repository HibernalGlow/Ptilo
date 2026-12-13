const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const bundle = fs.readFileSync(path.join(__dirname, '../../lib/workspace/ptilo_qjs_sankaku.dart'), 'utf8')
  .split("sankakuQjsBundle = r'''")[1].split("'''")[0];

function load(fetchImpl) {
  const ctx = { module: { exports: {} }, fetch: fetchImpl };
  vm.runInNewContext(bundle, ctx);
  return ctx.module.exports;
}

test('search sends Bearer token, maps artist tag and video type, and supports autocomplete', async () => {
  const seen = [];
  const site = load(async (url, opts) => {
    seen.push({ url, headers: opts.headers });
    if (url.includes('/tags/autosuggestCreating')) {
      return { ok: true, status: 200, text: async () => JSON.stringify([{ name: 'owl', type: 0, count: 99 }]) };
    }
    return {
      ok: true, status: 200,
      text: async () => JSON.stringify([{
        id: 998877, width: 1200, height: 1800, rating: 's', total_score: 42, fav_count: 30,
        file_type: 'video/mp4',
        sample_url: 'https://cdn.example.test/sample.jpg',
        file_url: 'https://cdn.example.test/video.mp4',
        tags: [{ name: 'artist_alpha', type: 1 }, { name: 'owl', type: 0 }],
      }]),
    };
  });

  const res = await site.search({ baseUrl: 'https://example.test', apiKey: 'tok-123', query: 'owl', page: 1 });
  assert.equal(seen[0].headers.Authorization, 'Bearer tok-123');
  assert.equal(res.items[0].authorName, 'artist_alpha');
  assert.equal(res.items[0].primaryFileType, 'video');

  const ac = await site.autocomplete({ baseUrl: 'https://example.test', query: 'ow' });
  assert.equal(ac.items[0].name, 'owl');
});
