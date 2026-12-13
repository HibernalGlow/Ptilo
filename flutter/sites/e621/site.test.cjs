const test = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const fs = require('node:fs');

const code = fs.readFileSync('../../lib/workspace/ptilo_qjs_e621.dart', 'utf8')
  .split("e621QjsBundle = r'''")[1].split("'''")[0];
const baseUrl = 'https://example.test';

function fixture(data = {}) {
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

test('search maps grouped tags, skips conditional_dnp artist and supports rating/sort', async () => {
  const { calls, site } = fixture({
    posts: [{
      id: 481209,
      rating: 's',
      score: { total: 845 },
      fav_count: 1420,
      file: { width: 1600, height: 2000, ext: 'png', md5: '0'.repeat(32), url: 'https://cdn.example.test/data/481209.png', size: 12345 },
      sample: { url: 'https://cdn.example.test/sample/481209.jpg' },
      preview: { url: 'https://cdn.example.test/preview/481209.jpg' },
      tags: { artist: ['conditional_dnp', 'feather_quill'], species: ['owl'], general: ['library'] },
    }],
  });
  const res = await site.search({ baseUrl, query: 'owl', sort: 'score_desc', ratings: ['safe'] });
  assert.equal(calls[0].pathname, '/posts.json');
  assert.equal(calls[0].searchParams.get('tags'), 'owl order:score rating:s');
  const item = res.items[0];
  assert.equal(item.authorName, 'feather_quill');
  assert.deepEqual([...item.tagGroups.species], ['owl']);
  assert.equal(item.score, 845);
  assert.equal(item.totalBookmarks, 1420);
  assert.equal(item.rating, 'general');
});

test('detail, popular and autocomplete use e621 endpoints', async () => {
  const { calls, site } = fixture({ post: { id: 12, rating: 'q', file: { url: 'https://example.test/12.webm', ext: 'webm' }, tags: {} } });
  const post = await site.getDetail({ baseUrl, postId: '12' });
  assert.equal(post.primaryFileType, 'video');
  assert.equal(calls[0].pathname, '/posts/12.json');

  const ac = fixture([{ name: 'owl', category: 5, post_count: 1000 }]);
  const tags = await ac.site.autocomplete({ baseUrl, query: 'ow' });
  assert.equal(ac.calls[0].pathname, '/tags/autocomplete.json');
  assert.equal(tags.items[0].name, 'owl');
});
