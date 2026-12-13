const test = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const fs = require('node:fs');

const code = fs.readFileSync('../../lib/workspace/ptilo_qjs_anime_pictures.dart', 'utf8')
  .split("animePicturesQjsBundle = r'''")[1].split("'''")[0];
const baseUrl = 'https://example.test';

function fixture(data = {}) {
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

test('search uses zero-based page and maps previews without fabricating original', async () => {
  const { calls, site } = fixture({
    posts: [{
      id: 834153,
      width: 1309,
      height: 2000,
      md5: 'abcdef0123456789abcdef0123456789',
      erotics: 1,
      score: 18,
    }],
    max_pages: 5,
  });
  const res = await site.search({ baseUrl, query: 'ptilopsis', sort: 'score_desc', page: 2 });
  assert.equal(calls[0].pathname, '/api/v3/posts');
  assert.equal(calls[0].searchParams.get('page'), '1');
  assert.equal(calls[0].searchParams.get('order_by'), 'rating');
  assert.equal(res.hasNext, true);
  assert.equal(res.items[0].rating, 'sensitive');
  assert.equal(res.items[0].previewUrl, 'https://example.test/abc/abcdef0123456789abcdef0123456789_cp.avif');
  assert.equal(res.items[0].originalUrl, '');
});

test('detail merges top-level file_url and tags', async () => {
  const { site } = fixture({
    post: { id: 834153, md5: 'abcdef0123456789abcdef0123456789', erotics: 0 },
    file_url: '834153-image.png',
    user: { name: 'Alice' },
    tags: [{ tag: { tag: 'ptilopsis' } }],
  });
  const detail = await site.getDetail({ baseUrl, postId: '834153' });
  assert.equal(detail.originalUrl, 'https://example.test/pictures/download_image/834153-image.png');
  assert.equal(detail.uploaderName, 'Alice');
  assert.equal(detail.tags[0], 'ptilopsis');
});
