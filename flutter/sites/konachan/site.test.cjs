const test = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const fs = require('node:fs');

const code = fs.readFileSync('../../lib/workspace/ptilo_qjs_konachan.dart', 'utf8')
  .split("konachanQjsBundle = r'''")[1].split("'''")[0];
const baseUrl = 'https://example.test';

function fixture(data = []) {
  const calls = [];
  const site = vm.runInNewContext(code + '\nmodule.exports;', {
    module: { exports: {} },
    fetch: async (url) => {
      calls.push(new URL(url));
      return { ok: true, text: async () => JSON.stringify(data) };
    },
  });
  return { calls, site };
}

test('search preserves konachan_com sourceId alias and parses Moebooru response', async () => {
  const { calls, site } = fixture([
    { id: 202, tags: 'wallpaper', rating: 's', preview_url: 'https://mirror.example.test/p.jpg', file_url: 'https://mirror.example.test/f.png' },
  ]);
  const res = await site.search({ baseUrl: 'https://mirror.example.test', sourceId: 'booru.konachan_com', query: 'wallpaper', page: 1 });
  assert.equal(calls[0].origin, 'https://mirror.example.test');
  assert.equal(res.items[0].sourceId, 'konachan_com');
  assert.equal(res.items[0].sourceUrl, 'https://mirror.example.test/post/show/202');
});

test('autocomplete queries /tag.json', async () => {
  const { calls, site } = fixture([{ name: 'wallpaper', type: 0, count: 999 }]);
  const res = await site.autocomplete({ baseUrl, query: 'wall', limit: 10 });
  assert.equal(calls[0].pathname, '/tag.json');
  assert.equal(calls[0].searchParams.get('name'), 'wall*');
  assert.equal(res.items[0].name, 'wallpaper');
  assert.equal(res.items[0].postCount, 999);
});
