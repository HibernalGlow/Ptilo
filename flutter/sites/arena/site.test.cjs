const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const bundle = fs.readFileSync(path.join(__dirname, '../../lib/workspace/ptilo_qjs_arena.dart'), 'utf8')
  .split("arenaQjsBundle = r'''")[1].split("'''")[0];

function load(fetchImpl) {
  const ctx = { module: { exports: {} }, fetch: fetchImpl };
  vm.runInNewContext(bundle, ctx);
  return ctx.module.exports;
}

test('search expands channels into image blocks and maps tags', async () => {
  const site = load(async (url) => {
    if (url.includes('/search?')) {
      return { ok: true, status: 200, text: async () => JSON.stringify({ channels: [{ id: 9, title: 'Swiss Design', slug: 'swiss-design' }] }) };
    }
    return {
      ok: true, status: 200,
      text: async () => JSON.stringify({
        contents: [
          {
            id: 11, class: 'Image', title: 'Poster', comment_count: 3,
            user: { username: 'Ann Lee' },
            image: {
              original: { url: 'https://cdn.example.test/o.png', width: 800, height: 600 },
              display: { url: 'https://cdn.example.test/d.jpg' },
            },
          },
          { id: 12, class: 'Text', content: 'skip' },
        ],
      }),
    };
  });

  const res = await site.search({ baseUrl: 'https://api.example.test/v2', query: 'swiss', page: 1 });
  assert.equal(res.items.length, 1);
  assert.equal(res.items[0].nativeId, '11');
  assert.equal(res.items[0].originalUrl, 'https://cdn.example.test/o.png');
  assert.deepEqual([...res.items[0].tags], ['are.na', 'swiss_design', 'ann_lee']);
});
