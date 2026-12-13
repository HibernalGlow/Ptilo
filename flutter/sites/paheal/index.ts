import type { SiteInfo, SiteNavigation } from 'ptilo-plugin-kit';
import { booruPage, booruPostId } from '../packages/booru-core/index';
import { decodeHtml, dedup, htmlAttr, origin, resolveUrl, words } from '../packages/longtail-core/index';

type Args = {
  baseUrl: string;
  cookie?: string;
  page?: number;
  query?: string;
  limit?: number;
  postId?: string;
  tag?: string;
};

const navigation = [{
  id: 'home',
  views: [{ id: 'latest', method: 'search' }],
}] as const satisfies readonly SiteNavigation[];

function splitSpaceTags(raw: string): string[] {
  return dedup(decodeHtml(raw).replace(/,/g, ' ').split(/\s+/).map(t => t.toLowerCase()).filter(Boolean));
}

function pahealType(v: string): 'video' | 'gif' | 'image' {
  const l = v.toLowerCase();
  if (l.includes('webm') || l.includes('mp4')) return 'video';
  if (l.includes('gif')) return 'gif';
  return 'image';
}

function parseDetail(id: string, html: string, base: string) {
  const fileMatch =
    /<a[^>]+href=['"]([^'"]+)['"][^>]*>\s*(?:File|Image) Only\s*<\/a>/i.exec(html) ||
    /<(?:img|video|source)[^>]+src=['"]([^'"]+(?:jpg|jpeg|png|gif|webm|mp4)[^'"]*)['"]/i.exec(html);
  const ogMatch = /<meta[^>]+property=['"]og:image['"][^>]+content=['"]([^'"]+)['"]/i.exec(html);
  const kwMatch = /<meta[^>]+name=['"]keywords['"][^>]+content=['"]([^'"]+)['"]/i.exec(html);
  const file = fileMatch ? resolveUrl(base, fileMatch[1]) : '';
  const preview = ogMatch ? resolveUrl(base, ogMatch[1]) : '';
  const media = file || preview;
  if (!media) return null;
  const tags = kwMatch ? splitSpaceTags(kwMatch[1]) : [];
  const primaryFileType = pahealType(media);
  return {
    id,
    nativeId: id,
    sourceId: 'paheal',
    sourceDisplayName: 'Rule34 Paheal',
    title: tags.length ? tags.slice(0, 4).join(' ') : '#' + id,
    tags,
    authorName: '',
    authorNativeId: '',
    sourceUrl: `${base}/post/view/${id}`,
    originalUrl: media,
    previewUrl: preview || media,
    sampleUrl: media,
    pageUrls: primaryFileType !== 'video' ? [media] : [],
    primaryFileType,
    rating: 'explicit',
    isR18: true,
    width: 0,
    height: 0,
    mediaHeaders: { Referer: base + '/' },
  };
}

function parseList(html: string, base: string) {
  const out: Record<string, any>[] = [];
  const thumbRe = /<div[^>]+class=['"][^'"]*\bshm-thumb\b[^'"]*['"][\s\S]*?<\/div>/gi;
  let m: RegExpExecArray | null;
  while ((m = thumbRe.exec(html)) !== null) {
    const block = m[0];
    const nativeId = htmlAttr(block, 'data-post-id').trim();
    const fileMatch = /<a[^>]+href=['"]([^'"]+)['"][^>]*>\s*(?:File|Image) Only\s*<\/a>/i.exec(block);
    const imgMatch = /<img[^>]+src=['"]([^'"]+)['"]/i.exec(block);
    const file = fileMatch ? resolveUrl(base, fileMatch[1]) : '';
    const preview = imgMatch ? resolveUrl(base, imgMatch[1]) : '';
    const media = file || preview;
    if (!nativeId || !media) continue;
    const dim = /(\d+)x(\d+)/.exec(htmlAttr(block, 'title'));
    const tags = splitSpaceTags(htmlAttr(block, 'data-tags'));
    const primaryFileType = pahealType(`${htmlAttr(block, 'data-ext')} ${media}`);
    out.push({
      id: nativeId,
      nativeId,
      sourceId: 'paheal',
      sourceDisplayName: 'Rule34 Paheal',
      title: tags.length ? tags.slice(0, 4).join(' ') : '#' + nativeId,
      tags,
      authorName: '',
      authorNativeId: '',
      sourceUrl: `${base}/post/view/${nativeId}`,
      originalUrl: media,
      previewUrl: preview || media,
      sampleUrl: media,
      pageUrls: primaryFileType !== 'video' ? [media] : [],
      primaryFileType,
      rating: 'explicit',
      isR18: true,
      width: dim ? Number(dim[1]) : 0,
      height: dim ? Number(dim[2]) : 0,
      mediaHeaders: { Referer: base + '/' },
    });
  }
  if (!out.length) {
    const viewMatch = /\/post\/view\/(\d+)/.exec(html);
    if (viewMatch) {
      const single = parseDetail(viewMatch[1], html, base);
      if (single) out.push(single);
    }
  }
  return out;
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
  if (!res.ok) throw Error('Paheal HTTP ' + res.status);
  return res.text();
}

const methods = {
  getNavigation: () => ({ items: navigation }),
  async search(a: Args) {
    const base = origin(a.baseUrl);
    const page = booruPage(a.page);
    const limit = Math.min(100, Math.max(1, Number(a.limit || 50)));
    const q = words(a.query)
      .filter(t => t !== 'all')
      .map(t => encodeURIComponent(t.replace(/\s+/g, '_')));
    const url = q.length ? `${base}/post/list/${q.join('%20')}/${page}` : `${base}/post/list/${page}`;
    const html = await fetchHtml(a, url);
    const items = parseList(html, base).slice(0, limit);
    const hasNext = items.length > 0;
    return { items, page, hasNext, hasNextPage: hasNext, ...(hasNext ? { nextPage: page + 1 } : {}) };
  },
  async getDetail(a: Args) {
    const base = origin(a.baseUrl);
    const id = booruPostId(a.postId);
    const html = await fetchHtml(a, `${base}/post/view/${encodeURIComponent(id)}`);
    const item = html ? parseDetail(id, html, base) : null;
    if (!item) throw Error('Paheal post not found');
    return item;
  },
  buildWebLinks(a: Args) {
    const base = origin(a.baseUrl);
    return {
      homeUrl: base,
      postUrl: a.postId ? `${base}/post/view/${booruPostId(a.postId)}` : null,
      tagUrl: a.tag ? `${base}/post/list/${encodeURIComponent(a.tag)}/1` : null,
      artistUrl: null,
    };
  },
};

export = {
  getInfo(): SiteInfo & { functions: string[]; archetype: string } {
    const capabilities = Object.keys(methods);
    return {
      uuid: 'ptilo.site.paheal',
      name: 'Rule34 Paheal',
      version: '1.0.0',
      iconUrl: '',
      describe: 'Rule34 Paheal HTML site adapter',
      function: [],
      functions: capabilities,
      archetype: 'booru',
      ptilo: {
        apiVersion: 1,
        archetype: 'booru',
        contentTypes: ['illustration', 'video'],
        capabilities,
        navigation,
        sorts: ['date_desc'],
      },
    };
  },
  ...methods,
};
