const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const bundle = fs.readFileSync(path.join(__dirname, '../../lib/workspace/ptilo_qjs_szurubooru.dart'), 'utf8')
  .split("szurubooruQjsBundle = r'''")[1].split("'''")[0];

function load(fetchImpl) {
  const ctx = { module: { exports: {} }, fetch: fetchImpl };
  vm.runInNewContext(bundle, ctx);
  return ctx.module.exports;
}

test('search encodes Token auth header and resolves relative media paths', async () => {
  let authHeader = '';
  const site = load(async (url, opts) => {
    authHeader = opts.headers.Authorization || '';
    return {
      ok: true, status: 200,
      text: async () => JSON.stringify({
        total: 1,
        results: [{
          id: 77, safety: 'sketchy', type: 'animation',
          canvasWidth: 800, canvasHeight: 600, score: 9, favoriteCount: 3,
          thumbnailUrl: 'data/thumbs/77.jpg', contentUrl: 'data/posts/77.gif',
          tags: [{ names: ['ptilopsis'] }], user: { name: 'admin' },
        }],
      }),
    };
  });

  const res = await site.search({ baseUrl: 'https://example.test', login: 'alice', apiKey: 'sec', page: 1 });
  assert.equal(authHeader, 'Token ' + Buffer.from('alice:sec').toString('base64'));
  assert.equal(res.items[0].rating, 'questionable');
  assert.equal(res.items[0].primaryFileType, 'gif');
  assert.equal(res.items[0].originalUrl, 'https://example.test/data/posts/77.gif');
});
