const test = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const fs = require('node:fs');

const code = fs.readFileSync('../../lib/workspace/ptilo_qjs_yandere.dart', 'utf8')
  .split("yandereQjsBundle = r'''")[1].split("'''")[0];
const baseUrl = 'https://example.test';

function fixture(data = []) {
  const calls = [];
  const site = vm.runInNewContext(code + '\nmodule.exports;', {
    module: { exports: {} },
    fetch: async (url, options) => {
      assert.match(options.headers['User-Agent'], /^Ptilo\//);
      calls.push(new URL(url));
      return { ok: true, text: async () => JSON.stringify(data) };
    },
  });
  return { calls, site };
}

test('search maps Moebooru sort, rating and uploader without fabricating artist', async () => {
  const { calls, site } = fixture([
    { id: 101, tags: 'sky clouds', rating: 's', author: 'uploader_a', score: 42, width: 1920, height: 1080, preview_url: '/preview/101.jpg', file_url: '//files.example.test/101.png', md5: 'a'.repeat(32) },
  ]);
  const res = await site.search({ baseUrl, query: 'sky', sort: 'score_desc', ratings: ['safe'], page: 2, limit: 20 });
  assert.equal(calls[0].pathname, '/post.json');
  assert.equal(calls[0].searchParams.get('tags'), 'sky order:score rating:s');
  assert.equal(calls[0].searchParams.get('page'), '2');
  assert.equal(res.items.length, 1);
  assert.equal(res.items[0].authorName, '');
  assert.equal(res.items[0].uploaderName, 'uploader_a');
  assert.equal(res.items[0].originalUrl, 'https://files.example.test/101.png');
  assert.equal(res.items[0].previewUrl, 'https://example.test/preview/101.jpg');
  assert.equal(res.items[0].rating, 'general');
});

test('popular supports recent period and explicit date', async () => {
  const { calls, site } = fixture([]);
  await site.popular({ baseUrl, range: 'week', page: 1 });
  await site.popular({ baseUrl, range: 'day', date: '2026-12-08', page: 1 });
  assert.equal(calls[0].pathname, '/post/popular_recent.json');
  assert.equal(calls[0].searchParams.get('period'), '1w');
  assert.equal(calls[1].pathname, '/post/popular_by_day.json');
  assert.equal(calls[1].searchParams.get('year'), '2026');
  assert.equal(calls[1].searchParams.get('month'), '12');
  assert.equal(calls[1].searchParams.get('day'), '8');
});

test('detail, autocomplete and web links', async () => {
  const { calls, site } = fixture([{ id: 55, tags: 'cat', rating: 'q', file_url: 'https://example.test/55.png' }]);
  const detail = await site.getDetail({ baseUrl, postId: '55' });
  assert.equal(detail.nativeId, '55');
  assert.equal(detail.rating, 'questionable');
  assert.equal(calls[0].searchParams.get('tags'), 'id:55');
  await assert.rejects(site.getDetail({ baseUrl, postId: '56' }));
  const links = site.buildWebLinks({ baseUrl, postId: '55', tag: 'sky', artist: 'booru:yandere:alice' });
  assert.equal(links.postUrl, 'https://example.test/post/show/55');
  assert.equal(links.artistUrl, 'https://example.test/post?tags=alice');
});
