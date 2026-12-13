const test = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const fs = require('node:fs');

const code = fs.readFileSync('../../lib/workspace/ptilo_qjs_realbooru.dart', 'utf8')
  .split("realbooruQjsBundle = r'''")[1].split("'''")[0];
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

test('search and detail work over DAPI v0.2', async () => {
  const { calls, site } = fixture([
    { id: 303, tags: 'outdoor', rating: 's', file_url: 'https://example.test/images/1/303.jpg', preview_url: 'https://example.test/thumbs/1/303.jpg' },
  ]);
  const detail = await site.getDetail({ baseUrl, postId: '303' });
  assert.equal(calls[0].searchParams.get('id'), '303');
  assert.equal(detail.sourceId, 'realbooru');
  assert.equal(detail.nativeId, '303');
  assert.equal(site.getInfo().ptilo.capabilities.includes('autocomplete'), false);
});
