const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const bundle = fs.readFileSync(path.join(__dirname, '../../lib/workspace/ptilo_qjs_rule34us.dart'), 'utf8')
  .split("rule34usQjsBundle = r'''")[1].split("'''")[0];

function load(fetchImpl) {
  const ctx = { module: { exports: {} }, fetch: fetchImpl };
  vm.runInNewContext(bundle, ctx);
  return ctx.module.exports;
}

test('search derives media URLs from thumbnail HTML and detail prefers mp4', async () => {
  const site = load(async (url) => {
    if (url.includes('posts/view')) {
      return {
        ok: true, status: 200,
        text: async () => `<video width="640" height="480" poster="/p.jpg"><source src="/a.webm"><source src="/a.mp4"></video>
          <li class="artist-tag"><a href="index.php?r=posts/index&amp;q=some+artist">x</a></li>`,
      };
    }
    return {
      ok: true, status: 200,
      text: async () => `<div style="border: 3px solid #0000ff;"><a id="42" href="index.php?r=posts/view&id=42"><img src="https://img.example.test/thumbnails/f1/44/thumbnail_abc123.jpg" title="owl, video"></a></div>
        <div><a id="43" href="index.php?r=posts/view&id=43"><img src="https://img.example.test/thumbnails/aa/bb/thumbnail_def456.jpg" title="cat, png"></a></div>`,
    };
  });

  const res = await site.search({ baseUrl: 'https://example.test', page: 1 });
  assert.equal(res.items.length, 2);
  assert.equal(res.items[0].primaryFileType, 'video');
  assert.equal(res.items[1].originalUrl, 'https://img.example.test/images/aa/bb/def456.png');

  const detail = await site.getDetail({ baseUrl: 'https://example.test', postId: '42' });
  assert.equal(detail.originalUrl, 'https://example.test/a.mp4');
  assert.equal(detail.width, 640);
  assert.deepEqual([...detail.tags], ['some_artist']);
});
