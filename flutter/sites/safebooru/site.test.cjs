const test = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const fs = require('node:fs');

const code = fs.readFileSync('../../lib/workspace/ptilo_qjs_safebooru.dart', 'utf8')
  .split("safebooruQjsBundle = r'''")[1].split("'''")[0];
const baseUrl = 'https://example.test';

function fixture(data = []) {
  const calls = [];
  const site = vm.runInNewContext(code + '\nmodule.exports;', {
    module: { exports: {} },
    fetch: async (url) => {
      calls.push(new URL(url));
      return { ok: true, text: async () => typeof data === 'string' ? data : JSON.stringify(data) };
    },
  });
  return { calls, site };
}

test('search reconstructs Safebooru directory/image paths and handles empty body', async () => {
  const { calls, site } = fixture([
    { id: 42, directory: '23', image: 'sample.png', rating: 's', tags: 'sky cloud', owner: 'user1' },
  ]);
  const res = await site.search({ baseUrl, query: 'sky', ratings: ['safe'], page: 1 });
  assert.equal(calls[0].searchParams.get('page'), 'dapi');
  assert.equal(calls[0].searchParams.get('tags'), 'sky rating:safe');
  assert.equal(res.items[0].originalUrl, 'https://example.test/images/23/sample.png');
  assert.equal(res.items[0].previewUrl, 'https://example.test/thumbnails/23/thumbnail_sample.jpg');
  assert.equal(res.items[0].authorName, '');
  assert.equal(res.items[0].uploaderName, 'user1');

  const empty = fixture('');
  const emptyRes = await empty.site.search({ baseUrl, query: 'none' });
  assert.equal(emptyRes.items.length, 0);
});

test('autocomplete queries /autocomplete.php', async () => {
  const { calls, site } = fixture([{ value: 'blue_sky', label: 'blue_sky (100)' }]);
  const res = await site.autocomplete({ baseUrl, query: 'blue', limit: 5 });
  assert.equal(calls[0].pathname, '/autocomplete.php');
  assert.equal(res.items[0].name, 'blue_sky');
});
