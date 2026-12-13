const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const bundle = fs.readFileSync(path.join(__dirname, '../../lib/workspace/ptilo_qjs_zerochan.dart'), 'utf8')
  .split("zerochanQjsBundle = r'''")[1].split("'''")[0];

function load(fetchImpl) {
  const ctx = { module: { exports: {} }, fetch: fetchImpl };
  vm.runInNewContext(bundle, ctx);
  return ctx.module.exports;
}

test('search and detail map Zerochan JSON and sort by fav for popular', async () => {
  const seen = [];
  const site = load(async (url) => {
    seen.push(url);
    if (url.includes('/4123456?json')) {
      return {
        ok: true, status: 200,
        text: async () => JSON.stringify({
          id: 4123456, width: 1600, height: 2200, tag: 'Ptilopsis',
          tags: ['Ptilopsis', 'Arknights'],
          thumbnail: 'https://cdn.example.test/thumb.jpg',
          full: 'https://cdn.example.test/full.png',
          fav: 120,
        }),
      };
    }
    return {
      ok: true, status: 200,
      text: async () => JSON.stringify({
        items: [{
          id: 4123456, width: 1600, height: 2200, tag: 'Ptilopsis',
          tags: ['Ptilopsis', 'Arknights'],
          thumbnail: 'https://cdn.example.test/thumb.jpg',
          full: 'https://cdn.example.test/full.png',
          fav: 120,
        }],
      }),
    };
  });

  const res = await site.popular({ baseUrl: 'https://example.test', page: 1, limit: 20 });
  assert.match(seen[0], /s=fav/);
  assert.equal(res.items.length, 1);
  assert.equal(res.items[0].nativeId, '4123456');
  assert.equal(res.items[0].title, 'Ptilopsis');
  assert.equal(res.items[0].score, 120);

  const detail = await site.getDetail({ baseUrl: 'https://example.test', postId: '4123456' });
  assert.equal(detail.originalUrl, 'https://cdn.example.test/full.png');
  assert.equal(site.buildWebLinks({ baseUrl: 'https://example.test', postId: '4123456' }).postUrl, 'https://example.test/4123456');
});
