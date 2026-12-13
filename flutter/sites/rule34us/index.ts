import type { SiteInfo, SiteNavigation } from 'ptilo-plugin-kit';
import { booruPage, booruPostId } from '../packages/booru-core/index';
import { buildQuery, decodeHtml, dedup, htmlAttr, inferFileType, origin, resolveUrl, words } from '../packages/longtail-core/index';

type Args = {
  baseUrl: string;
  cookie?: string;
  page?: number;
  query?: string;
  limit?: number;
  sort?: string;
  postId?: string;
  tag?: string;
};

const navigation = [{
  id: 'home',
  views: [
    { id: 'latest', method: 'search' },
    { id: 'day', method: 'popular' },
  ],
}] as const satisfies readonly SiteNavigation[];

function splitCommaTags(raw: string): string[] {
  return dedup(
    decodeHtml(raw)
      .split(',')
      .map(t => t.trim().replace(/\s+/g, '_'))
      .filter(Boolean),
  );
}

function deriveFromThumb(thumb: string, video: boolean, gif: boolean, png: boolean): { media: string; poster: string } {
  const m = /^(https?:\/\/[^/]+)\/thumbnails\/([a-f0-9]+)\/([a-f0-9]+)\/thumbnail_([a-f0-9]+)\./i.exec(thumb);
  if (!m) return { media: thumb, poster: thumb };
  const [, host, d1, d2, h] = m;
  const poster = `${host}/images/${d1}/${d2}/${h}.jpg`;
  if (video) return { media: `${host}/images/${d1}/${d2}/${h}.mp4`, poster };
  const ext = gif ? 'gif' : (png ? 'png' : 'jpeg');
  return { media: `${host}/images/${d1}/${d2}/${h}.${ext}`, poster };
}

function parseList(html: string, base: string) {
  const out: Record<string, any>[] = [];
  const cardRe = /<div\b([^>]*)>\s*<a\b[^>]*\bid=["']?(\d+)["']?[^>]*href=["']([^"']*id=\d+[^"']*)["'][^>]*>\s*<img\b([^>]*)>/gi;
  let m: RegExpExecArray | null;
  while ((m = cardRe.exec(html)) !== null) {
    const [, divAttrs, nativeId, , imgAttrs] = m;
    const preview = resolveUrl(base, htmlAttr(imgAttrs, 'src'));
    if (!preview) continue;
    const tags = splitCommaTags(htmlAttr(imgAttrs, 'title'));
    const has = (t: string) => tags.includes(t);
    const video = divAttrs.includes('#0000ff') || has('video') || has('mp4') || has('webm');
    const gif = !video && (has('gif') || has('animated_gif'));
    const { media, poster } = deriveFromThumb(preview, video, gif, has('png'));
    const primaryFileType = video ? 'video' : (gif ? 'gif' : 'image');
    out.push({
      id: nativeId,
      nativeId,
      sourceId: 'rule34us',
      sourceDisplayName: 'Rule34.us',
      title: tags.length ? tags.slice(0, 4).join(' ') : '#' + nativeId,
      tags,
      authorName: '',
      authorNativeId: '',
      sourceUrl: `${base}/index.php?r=posts/view&id=${nativeId}`,
      originalUrl: media,
      previewUrl: video ? poster : preview,
      sampleUrl: media,
      pageUrls: !video && media ? [media] : [],
      primaryFileType,
      rating: 'explicit',
      isR18: true,
      width: 0,
      height: 0,
      mediaHeaders: { Referer: base + '/' },
    });
  }
  return out;
}

function parseDetail(id: string, html: string, base: string) {
  const origMatch =
    /<a[^>]+href=["']([^"']+)["'][^>]*>\s*<li[^>]*>\s*Original\s*<\/li>\s*<\/a>/i.exec(html) ||
    /<a[^>]+href=["']([^"']+)["'][^>]*>\s*Original\s*<\/a>/i.exec(html);
  const original = origMatch ? resolveUrl(base, origMatch[1]) : '';
  const videos: string[] = [];
  const srcRe = /<source[^>]+src=["']([^"']+\.(?:webm|mp4)[^"']*)["']/gi;
  let vm: RegExpExecArray | null;
  while ((vm = srcRe.exec(html)) !== null) videos.push(resolveUrl(base, vm[1]));
  videos.sort((a, b) => Number(!a.toLowerCase().includes('.mp4')) - Number(!b.toLowerCase().includes('.mp4')));
  const videoTag = /<video\b[^>]*>/i.exec(html)?.[0] || '';
  const imgTag = /<img\b[^>]*style=["'][^"']*max-width:\s*100%[^"']*["'][^>]*>/i.exec(html)?.[0] || '';
  const imgSrc = resolveUrl(base, htmlAttr(imgTag, 'src'));
  const origOk = Boolean(original && !original.endsWith('/'));
  const video = videos.length > 0 || (origOk && inferFileType(original) === 'video');
  const file = videos[0] || (origOk ? original : '') || imgSrc;
  if (!file) return null;
  const poster = resolveUrl(base, htmlAttr(videoTag, 'poster'));
  const tagList: string[] = [];
  const tagRe = /<li\s+class=["'][^"']+-tag["'][^>]*>[\s\S]*?<a\b[^>]*href=["'][^"']*(?:[?&]|&amp;)q=([^"'&]+)[^"']*["'][^>]*>/gi;
  let tm: RegExpExecArray | null;
  while ((tm = tagRe.exec(html)) !== null) {
    try {
      tagList.push(decodeURIComponent(tm[1].replace(/\+/g, ' ')).replace(/\s+/g, '_'));
    } catch {
      tagList.push(tm[1]);
    }
  }
  const tags = tagList.length ? dedup(tagList) : splitCommaTags(htmlAttr(imgTag, 'alt'));
  const primaryFileType = video ? 'video' : inferFileType(file);
  const width = Number(htmlAttr(imgTag, 'width') || htmlAttr(videoTag, 'width') || 0);
  const height = Number(htmlAttr(imgTag, 'height') || htmlAttr(videoTag, 'height') || 0);
  return {
    id,
    nativeId: id,
    sourceId: 'rule34us',
    sourceDisplayName: 'Rule34.us',
    title: tags.length ? tags.slice(0, 4).join(' ') : '#' + id,
    tags,
    authorName: '',
    authorNativeId: '',
    sourceUrl: `${base}/index.php?r=posts/view&id=${id}`,
    originalUrl: file,
    previewUrl: poster || imgSrc || file,
    sampleUrl: imgSrc || file,
    pageUrls: !video ? [file] : [],
    primaryFileType,
    rating: 'explicit',
    isR18: true,
    width,
    height,
    mediaHeaders: { Referer: base + '/' },
  };
}

async function fetchHtml(a: Args, url: string) {
  const base = origin(a.baseUrl);
  const headers: Record<string, string> = {
    Accept: 'text/html, */*',
    'User-Agent': 'Ptilo/1.0.0 (+https://github.com/HibernalGlow/Ptilo)',
    Referer: base + '/',
  };
  if (a.cookie) headers.Cookie = String(a.cookie).trim();
  const res = await fetch(url, { method: 'GET', headers });
  if (res.status === 404) return '';
  if (!res.ok) throw Error('Rule34.us HTTP ' + res.status);
  return res.text();
}

const methods = {
  getNavigation: () => ({ items: navigation }),
  async search(a: Args) {
    const base = origin(a.baseUrl);
    const page = booruPage(a.page);
    const limit = Math.min(100, Math.max(1, Number(a.limit || 42)));
    const tags = words(a.query).filter(t => t !== 'all');
    if ((a.sort === 'score' || a.sort === 'popular_desc') && !tags.some(t => /^(?:sort|order):/i.test(t))) {
      tags.push('sort:score:desc');
    }
    const qs = buildQuery({ r: 'posts/index', page: page - 1, ...(tags.length ? { q: tags.join(' ') } : {}) });
    const html = await fetchHtml(a, `${base}/index.php?${qs}`);
    const items = parseList(html, base).slice(0, limit);
    const hasNext = items.length > 0;
    return { items, page, hasNext, hasNextPage: hasNext, ...(hasNext ? { nextPage: page + 1 } : {}) };
  },
  async popular(a: Args) {
    return methods.search({ ...a, sort: 'score' });
  },
  async getDetail(a: Args) {
    const base = origin(a.baseUrl);
    const id = booruPostId(a.postId);
    const html = await fetchHtml(a, `${base}/index.php?r=posts/view&id=${encodeURIComponent(id)}`);
    const item = html ? parseDetail(id, html, base) : null;
    if (!item) throw Error('Rule34.us post not found');
    return item;
  },
  buildWebLinks(a: Args) {
    const base = origin(a.baseUrl);
    return {
      homeUrl: base,
      postUrl: a.postId ? `${base}/index.php?r=posts/view&id=${booruPostId(a.postId)}` : null,
      tagUrl: a.tag ? `${base}/index.php?r=posts/index&q=${encodeURIComponent(a.tag)}` : null,
      artistUrl: null,
    };
  },
};

export = {
  getInfo(): SiteInfo & { functions: string[]; archetype: string } {
    const capabilities = Object.keys(methods);
    return {
      uuid: 'ptilo.site.rule34us',
      name: 'Rule34.us',
      version: '1.0.0',
      iconUrl: '',
      describe: 'Rule34.us HTML site adapter',
      function: [],
      functions: capabilities,
      archetype: 'booru',
      ptilo: {
        apiVersion: 1,
        archetype: 'booru',
        contentTypes: ['illustration', 'video'],
        capabilities,
        navigation,
        sorts: ['date_desc', 'score'],
      },
    };
  },
  ...methods,
};
