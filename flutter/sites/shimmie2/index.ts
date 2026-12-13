import type { SiteInfo, SiteNavigation } from 'ptilo-plugin-kit';
import { booruPage, booruPostId } from '../packages/booru-core/index';
import { buildQuery, htmlAttr, inferFileType, origin, resolveUrl, words } from '../packages/longtail-core/index';

type Args = {
  baseUrl: string;
  apiKey?: string;
  cookie?: string;
  page?: number;
  query?: string;
  limit?: number;
  postId?: string;
  artist?: string;
  tag?: string;
};

const navigation = [{
  id: 'home',
  views: [{ id: 'latest', method: 'search' }],
}] as const satisfies readonly SiteNavigation[];

function parseXmlPosts(xml: string, base: string) {
  const items: Record<string, any>[] = [];
  const re = /<(?:post|tag)\s+([^>]+)>/gi;
  let m: RegExpExecArray | null;
  while ((m = re.exec(xml)) !== null) {
    const attrs = m[1];
    const nativeId = htmlAttr(attrs, 'id').trim();
    if (!nativeId) continue;
    const originalUrl = resolveUrl(base, htmlAttr(attrs, 'file_url'));
    const previewUrl = resolveUrl(base, htmlAttr(attrs, 'preview_url')) || originalUrl;
    if (!previewUrl && !originalUrl) continue;
    const tags = words(htmlAttr(attrs, 'tags'));
    const rawRating = (htmlAttr(attrs, 'rating') || 's').toLowerCase();
    const rating = rawRating === 'e' ? 'explicit' : (rawRating === 'q' ? 'questionable' : 'general');
    const primaryFileType = inferFileType(originalUrl || previewUrl);
    const source = htmlAttr(attrs, 'source').trim();
    const scoreRaw = htmlAttr(attrs, 'score');
    items.push({
      id: nativeId,
      nativeId,
      sourceId: 'shimmie2',
      sourceDisplayName: 'Shimmie2',
      title: tags.length ? tags.slice(0, 4).join(' ') : 'Shimmie2 #' + nativeId,
      tags,
      authorName: '',
      authorNativeId: '',
      uploaderName: htmlAttr(attrs, 'author').trim(),
      sourceUrl: base + '/post/view/' + nativeId,
      originUrl: /^https?:\/\//i.test(source) ? source : '',
      originalUrl,
      previewUrl,
      sampleUrl: originalUrl,
      pageUrls: originalUrl && primaryFileType !== 'video' ? [originalUrl] : [],
      primaryFileType,
      rating,
      isR18: rating === 'explicit' || rating === 'questionable',
      publishedAt: htmlAttr(attrs, 'date').trim(),
      width: Number(htmlAttr(attrs, 'width') || 0),
      height: Number(htmlAttr(attrs, 'height') || 0),
      score: scoreRaw ? Number(scoreRaw) : undefined,
      md5: htmlAttr(attrs, 'md5').trim(),
      mediaHeaders: { Referer: base + '/' },
    });
  }
  return items;
}

async function fetchXml(a: Args, params: Record<string, string | number>) {
  const base = origin(a.baseUrl);
  const headers: Record<string, string> = {
    Accept: 'application/xml, text/xml, */*',
    'User-Agent': 'Ptilo/1.0.0 (+https://github.com/HibernalGlow/Ptilo)',
    Referer: base + '/',
  };
  if (a.cookie) headers.Cookie = String(a.cookie).trim();
  if (a.apiKey) params.api_key = String(a.apiKey).trim();
  const qs = buildQuery(params);
  const res = await fetch(`${base}/api/danbooru/find_posts${qs ? '?' + qs : ''}`, { method: 'GET', headers });
  const xml = await res.text();
  if (!res.ok) throw Error('Shimmie2 HTTP ' + res.status);
  return parseXmlPosts(xml, base);
}

const methods = {
  getNavigation: () => ({ items: navigation }),
  async search(a: Args) {
    const page = booruPage(a.page);
    const limit = Math.min(100, Math.max(1, Number(a.limit || 40)));
    const tags = words(a.query).join(' ');
    const items = await fetchXml(a, { page, limit, ...(tags ? { tags } : {}) });
    const hasNext = items.length >= limit;
    return { items, page, hasNext, hasNextPage: hasNext, ...(hasNext ? { nextPage: page + 1 } : {}) };
  },
  async getDetail(a: Args) {
    const id = booruPostId(a.postId);
    const items = await fetchXml(a, { tags: 'id:' + id, page: 1, limit: 1 });
    const match = items.find(p => p.nativeId === id);
    if (!match) throw Error('Shimmie2 post not found');
    return match;
  },
  buildWebLinks(a: Args) {
    const base = origin(a.baseUrl);
    return {
      homeUrl: base,
      postUrl: a.postId ? base + '/post/view/' + booruPostId(a.postId) : null,
      tagUrl: a.tag ? base + '/post/list/' + encodeURIComponent(a.tag) + '/1' : null,
      artistUrl: a.artist ? base + '/post/list/' + encodeURIComponent(a.artist) + '/1' : null,
    };
  },
};

export = {
  getInfo(): SiteInfo & { functions: string[]; archetype: string } {
    const capabilities = Object.keys(methods);
    return {
      uuid: 'ptilo.site.shimmie2',
      name: 'Shimmie2',
      version: '1.0.0',
      iconUrl: '',
      describe: 'Shimmie2 Danbooru XML API site adapter',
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
