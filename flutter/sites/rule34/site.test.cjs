const test = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const fs = require('node:fs');

const code = fs.readFileSync('../../lib/workspace/ptilo_qjs_rule34.dart', 'utf8')
  .split("rule34QjsBundle = r'''")[1].split("'''")[0];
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

test('search forwards credentials and maps video post', async () => {
  const { calls, site } = fixture([
    { id: 901, tags: 'animated', rating: 'e', file_url: 'https://cdn.example.test/901.mp4', preview_url: 'https://cdn.example.test/thumb_901.jpg' },
  ]);
  const res = await site.search({ baseUrl, userId: 'u1', apiKey: 'k1', sort: 'score_desc', page: 2 });
  assert.equal(calls[0].searchParams.get('user_id'), 'u1');
  assert.equal(calls[0].searchParams.get('api_key'), 'k1');
  assert.equal(calls[0].searchParams.get('pid'), '1');
  assert.equal(calls[0].searchParams.get('tags'), 'sort:score:desc');
  assert.equal(res.items[0].primaryFileType, 'video');
  assert.equal(res.items[0].isR18, true);
});
