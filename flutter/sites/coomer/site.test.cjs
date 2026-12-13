const test = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const fs = require('node:fs');

const code = fs.readFileSync('../../lib/workspace/ptilo_qjs_coomer.dart', 'utf8')
  .split("coomerQjsBundle = r'''")[1].split("'''")[0];
const baseUrl = 'https://example.test';

function fixture(data = []) {
  const calls = [];
  const site = vm.runInNewContext(code + '\nmodule.exports;', {
    module: { exports: {} },
    fetch: async (url, options) => {
      calls.push({ url: new URL(url), method: options.method });
      return { ok: true, text: async () => JSON.stringify(data) };
    },
  });
  return { calls, site };
}

test('search and web links use coomer identity and img host', async () => {
  const { calls, site } = fixture([
    { id: '77', service: 'fansly', user: 'alice', title: 'Set 1', file: { path: '/aa/bb/aabbcc.jpg' } },
  ]);
  const res = await site.search({ baseUrl, creatorService: 'fansly', page: 1 });
  assert.equal(calls[0].url.origin, 'https://example.test');
  assert.equal(res.items[0].sourceId, 'coomer');
  assert.equal(res.items[0].artistId, 'booru:coomer:fansly:alice');
  assert.equal(res.items[0].previewUrl, 'https://img.example.test/thumbnail/data/aa/bb/aabbcc.jpg');
  const links = site.buildWebLinks({ baseUrl, postId: 'fansly:alice:77' });
  assert.equal(links.postUrl, 'https://example.test/fansly/user/alice/post/77');
});
