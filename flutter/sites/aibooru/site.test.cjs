const test = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const fs = require('node:fs');

const code = fs.readFileSync('../../lib/workspace/ptilo_qjs_aibooru.dart', 'utf8')
  .split("aibooruQjsBundle = r'''")[1].split("'''")[0];
const baseUrl = 'https://example.test';

function fixture(data = [], ok = true, status = 200) {
  const calls = [];
  const site = vm.runInNewContext(code + '\nmodule.exports;', {
    module: { exports: {} },
    fetch: async (url) => {
      calls.push(new URL(url));
      return { ok, status, text: async () => typeof data === 'string' ? data : JSON.stringify(data) };
    },
  });
  return { calls, site };
}

test('search and detail map Danbooru v2 fields under aibooru sourceId', async () => {
  const { calls, site } = fixture([
    { id: 77, rating: 'g', tag_string: 'sky', tag_string_artist: 'ai_maker', preview_file_url: 'https://example.test/p.jpg', file_url: 'https://example.test/f.png', score: 12 },
  ]);
  const res = await site.search({ baseUrl, query: 'sky', sort: 'score_desc', ratings: ['safe'] });
  assert.equal(calls[0].searchParams.get('tags'), 'sky order:score rating:g');
  assert.equal(res.items[0].sourceId, 'aibooru');
  assert.equal(res.items[0].authorName, 'ai_maker');
  assert.equal(res.items[0].tagGroups.artist[0], 'ai_maker');
});

test('server 422 tag limit returns tag_limit errorCode', async () => {
  const { site } = fixture('You cannot search for more than 2 tags at a time', false, 422);
  const res = await site.search({ baseUrl, query: 'a b c' });
  assert.equal(res.errorCode, 'tag_limit');
});

test('normalizes protocol-relative CDN URLs, media_asset.variants fallback, and mediaHeaders', async () => {
  const { site } = fixture([
    {
      id: 88,
      rating: 'g',
      tag_string: 'girl',
      preview_file_url: 'https://example.test//cdn.example.test/preview/88.jpg',
      file_url: '//cdn.example.test/original/88.png',
    },
    {
      id: 89,
      rating: 'g',
      tag_string: 'landscape',
      media_asset: {
        variants: [
          { type: '360x360', url: '//cdn.example.test/360/89.jpg' },
          { type: '720x720', url: '//cdn.example.test/720/89.jpg' },
          { type: 'original', url: '//cdn.example.test/orig/89.png' },
        ],
      },
    },
  ]);
  const res = await site.search({ baseUrl, query: '' });
  assert.equal(res.items[0].previewUrl, 'https://cdn.example.test/preview/88.jpg');
  assert.equal(res.items[0].originalUrl, 'https://cdn.example.test/original/88.png');
  assert.equal(res.items[0].mediaHeaders.Referer, 'https://example.test/');
  assert.ok(res.items[0].mediaHeaders['User-Agent']);
  assert.equal(res.items[1].previewUrl, 'https://cdn.example.test/360/89.jpg');
  assert.equal(res.items[1].sampleUrl, 'https://cdn.example.test/720/89.jpg');
  assert.equal(res.items[1].originalUrl, 'https://cdn.example.test/orig/89.png');
});

test('multi-rating emits comma syntax and respects user negated rating', async () => {
  const { calls, site } = fixture([]);
  await site.search({ baseUrl, query: '1girl', ratings: ['general', 'sensitive'] });
  await site.search({ baseUrl, query: '1girl -rating:e', ratings: ['general'] });
  assert.equal(calls[0].searchParams.get('tags'), '1girl rating:g,s');
  assert.equal(calls[1].searchParams.get('tags'), '1girl -rating:e');
});
