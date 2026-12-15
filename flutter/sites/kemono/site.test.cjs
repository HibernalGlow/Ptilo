const test = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const fs = require('node:fs');

const code = fs.readFileSync('../../lib/workspace/ptilo_qjs_kemono.dart', 'utf8')
  .split("kemonoQjsBundle = r'''")[1].split("'''")[0];
const baseUrl = 'https://example.test';

function fixture(data = []) {
  const calls = [];
  const site = vm.runInNewContext(code + '\nmodule.exports;', {
    module: { exports: {} },
    fetch: async (url, options) => {
      calls.push({ url: new URL(url), method: options.method, headers: options.headers });
      return { ok: true, text: async () => JSON.stringify(data) };
    },
  });
  return { calls, site };
}

test('search maps Kemono composite ID, img host thumbnail and server file URL', async () => {
  const { calls, site } = fixture([
    {
      id: '900',
      service: 'fanbox',
      user: '123',
      title: 'Sketch Pack',
      file: { path: '/ab/cd/abcdef.png', name: 'cover.png', server: 'https://n2.example.test' },
      attachments: [{ path: '/11/22/clip.mp4', name: 'clip.mp4' }],
    },
  ]);
  const res = await site.search({ baseUrl, query: 'sketch', page: 2 });
  assert.equal(calls[0].url.pathname, '/api/v1/posts');
  assert.equal(calls[0].url.searchParams.get('o'), '50');
  const item = res.items[0];
  assert.equal(item.sourceId, 'kemono');
  assert.equal(item.nativeId, 'fanbox:123:900');
  assert.equal(item.artistId, 'booru:kemono:fanbox:123');
  assert.equal(item.originalUrl, 'https://n2.example.test/data/ab/cd/abcdef.png');
  assert.equal(item.previewUrl, 'https://img.example.test/thumbnail/data/ab/cd/abcdef.png');
  assert.equal(item.attachments.length, 2);
});

test('signed-out writes fail before request and signed-in writes use explicit method', async () => {
  const { calls, site } = fixture({});
  await assert.rejects(site.toggleFollow({ baseUrl, service: 'fanbox', creatorId: '123', following: true }));
  assert.equal(calls.length, 0);
  const res = await site.toggleFollow({ baseUrl, cookie: 'session=ok', service: 'fanbox', creatorId: '123', following: true });
  assert.equal(res.following, true);
  assert.equal(calls[0].method, 'POST');
  assert.equal(calls[0].url.pathname, '/api/v1/account/favorites/creator/fanbox/123');
});

test('search extracts tag: and service: tokens alongside plain text query', async () => {
  const { calls, site } = fixture([
    { id: '1', service: 'patreon', user: '10', title: 'A', file: { path: '/aa/bb/a.png' } },
    { id: '2', service: 'fanbox', user: '20', title: 'B', file: { path: '/cc/dd/b.png' } },
  ]);
  const res = await site.search({ baseUrl, query: 'commission tag:highres tag:psd service:patreon' });
  assert.equal(calls[0].url.searchParams.get('q'), 'commission');
  assert.deepEqual(calls[0].url.searchParams.getAll('tag'), ['highres', 'psd']);
  assert.equal(res.items.length, 1);
  assert.equal(res.items[0].creatorService, 'patreon');
});
