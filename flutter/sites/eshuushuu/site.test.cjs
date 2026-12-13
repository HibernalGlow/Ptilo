const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const bundle = fs.readFileSync(path.join(__dirname, '../../lib/workspace/ptilo_qjs_eshuushuu.dart'), 'utf8')
  .split("eshuushuuQjsBundle = r'''")[1].split("'''")[0];

function load(fetchImpl) {
  const ctx = { module: { exports: {} }, fetch: fetchImpl };
  vm.runInNewContext(bundle, ctx);
  return ctx.module.exports;
}

test('search resolves tag name to numeric ID and maps image fields', async () => {
  const seen = [];
  const site = load(async (url) => {
    seen.push(url);
    if (url.includes('/api/v1/tags/')) {
      return { ok: true, status: 200, text: async () => JSON.stringify({ tags: [{ tag_id: 42, title: 'owl' }] }) };
    }
    return {
      ok: true, status: 200,
      text: async () => JSON.stringify({
        images: [{
          image_id: 9981,
          url: '/images/9981.png',
          thumbnail_url: '/images/thumbs/9981.jpeg',
          width: 1200, height: 1600, favorites: 55,
          user: { user_id: 7, username: 'alice' },
          tags: [{ tag_id: 42, title: 'owl' }],
        }],
      }),
    };
  });

  const res = await site.search({ baseUrl: 'https://example.test', query: 'owl', page: 1 });
  assert.match(seen[1], /tags=42/);
  assert.equal(res.items[0].nativeId, '9981');
  assert.equal(res.items[0].originalUrl, 'https://example.test/images/9981.png');
  assert.equal(res.items[0].uploaderName, 'alice');
});
