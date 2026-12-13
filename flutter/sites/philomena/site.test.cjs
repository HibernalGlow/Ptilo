const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const bundle = fs.readFileSync(path.join(__dirname, '../../lib/workspace/ptilo_qjs_philomena.dart'), 'utf8')
  .split("philomenaQjsBundle = r'''")[1].split("'''")[0];

function load(fetchImpl) {
  const ctx = { module: { exports: {} }, fetch: fetchImpl };
  vm.runInNewContext(bundle, ctx);
  return ctx.module.exports;
}

test('search extracts artist: tag, comments and autocomplete work over REST v1', async () => {
  const site = load(async (url) => {
    if (url.includes('/search/comments')) {
      return { ok: true, status: 200, text: async () => JSON.stringify({ comments: [{ id: 1, author: 'bob', body: 'hi', created_at: '2026-01-01' }] }) };
    }
    if (url.includes('/search/tags')) {
      return { ok: true, status: 200, text: async () => JSON.stringify({ tags: [{ name: 'owl', category: 'general', images: 12 }] }) };
    }
    return {
      ok: true, status: 200,
      text: async () => JSON.stringify({
        total: 50,
        images: [{
          id: 554433, width: 1920, height: 1080, score: 88, faves: 64, format: 'png',
          tags: ['safe', 'artist:feather', 'owl'],
          representations: {
            medium: 'https://cdn.example.test/med.png',
            full: 'https://cdn.example.test/full.png',
          },
        }],
      }),
    };
  });

  const res = await site.search({ baseUrl: 'https://example.test', page: 1, limit: 25 });
  assert.equal(res.items[0].authorName, 'feather');
  assert.equal(res.items[0].rating, 'general');
  assert.equal(res.hasNext, true);

  const comments = await site.getComments({ baseUrl: 'https://example.test', postId: '554433' });
  assert.equal(comments.items[0].authorName, 'bob');

  const ac = await site.autocomplete({ baseUrl: 'https://example.test', query: 'ow' });
  assert.equal(ac.items[0].name, 'owl');
});
