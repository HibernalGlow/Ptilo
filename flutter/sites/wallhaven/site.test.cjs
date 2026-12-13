const test = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const fs = require('node:fs');

const code = fs.readFileSync('../../lib/workspace/ptilo_qjs_wallhaven.dart', 'utf8')
  .split("wallhavenQjsBundle = r'''")[1].split("'''")[0];
const baseUrl = 'https://example.test';

function fixture(data = {}) {
  const calls = [];
  const site = vm.runInNewContext(code + '\nmodule.exports;', {
    module: { exports: {} },
    fetch: async (url, options) => {
      calls.push({ url: new URL(url), headers: options.headers });
      return { ok: true, text: async () => JSON.stringify(data) };
    },
  });
  return { calls, site };
}

test('search maps purity bits, API key header and alphanumeric ID', async () => {
  const { calls, site } = fixture({
    data: [{
      id: '94x38z',
      url: 'https://example.test/w/94x38z',
      purity: 'sketchy',
      dimension_x: 1920,
      dimension_y: 1080,
      favorites: 88,
      path: 'https://cdn.example.test/full/94/wallhaven-94x38z.jpg',
      thumbs: { original: 'https://cdn.example.test/orig/94/94x38z.jpg' },
      uploader: { username: 'Alice' },
      tags: [{ name: 'scenery' }],
    }],
    meta: { current_page: 1, last_page: 3 },
  });
  const res = await site.search({ baseUrl, query: 'scenery', sort: 'score_desc', ratings: ['safe', 'questionable'], apiKey: 'secret' });
  assert.equal(calls[0].url.pathname, '/api/v1/search');
  assert.equal(calls[0].url.searchParams.get('purity'), '110');
  assert.equal(calls[0].url.searchParams.get('sorting'), 'favorites');
  assert.equal(calls[0].headers['X-API-Key'], 'secret');
  assert.equal(res.hasNext, true);
  assert.equal(res.items[0].nativeId, '94x38z');
  assert.equal(res.items[0].uploaderName, 'Alice');
  assert.equal(res.items[0].authorName, '');
  assert.equal(res.items[0].rating, 'questionable');
});

test('popular uses toplist and topRange, detail validates alphanumeric id', async () => {
  const { calls, site } = fixture({ data: [], meta: { current_page: 1, last_page: 1 } });
  await site.popular({ baseUrl, range: 'week', page: 1 });
  assert.equal(calls[0].url.searchParams.get('sorting'), 'toplist');
  assert.equal(calls[0].url.searchParams.get('topRange'), '1w');

  const d = fixture({ data: { id: 'ab12cd', path: 'https://cdn.example.test/full/ab/ab12cd.png', purity: 'sfw' } });
  const post = await d.site.getDetail({ baseUrl, postId: 'ab12cd' });
  assert.equal(post.nativeId, 'ab12cd');
  await assert.rejects(d.site.getDetail({ baseUrl, postId: '../bad' }));
});
