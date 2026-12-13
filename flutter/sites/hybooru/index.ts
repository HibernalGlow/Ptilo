import type { SiteInfo, SiteNavigation } from 'ptilo-plugin-kit';
import { booruPage, booruPostId } from '../packages/booru-core/index';
import { buildQuery, inferFileType, origin, words } from '../packages/longtail-core/index';

type Args = {
  baseUrl: string;
  cookie?: string;
  page?: number;
  query?: string;
  limit?: number;
  postId?: string;
  tag?: string;
};
type Row = Record<string, any>;

const navigation = [{
  id: 'home',
  views: [{ id: 'latest', method: 'search' }],
}] as const satisfies readonly SiteNavigation[];

async function getJson(a: Args, path: string, params: Record<string, string | number>) {
  const base = origin(a.baseUrl);
  const headers: Record<string, string> = {
    Accept: 'application/json',
    'User-Agent': 'Ptilo/1.0.0 (+https://github.com/HibernalGlow/Ptilo)',
    Referer: base + '/',
  };
  if (a.cookie) headers.Cookie = String(a.cookie).trim();
  const qs = buildQuery(params);
  const res = await fetch(base + path + (qs ? '?' + qs : ''), { method: 'GET', headers });
  const raw = await res.text();
  if (!res.ok) throw Error('Hybooru HTTP ' + res.status);
  try {
    return JSON.parse(raw);
  } catch {
    throw Error('Invalid Hybooru JSON');
  }
}

function mapPost(p: Row, base: string) {
  const nativeId = booruPostId(p.id);
  const hash = String(p.sha256 || p.hash || '').trim();
  const ext = String(p.extension || '.jpg').replace(/^\.+/, '') || 'jpg';
  const originalUrl = hash ? `${base}/files/f${hash}.${ext}` : '';
  const previewUrl = hash ? `${base}/files/t${hash}.thumbnail` : originalUrl;
  const tags = Array.isArray(p.tags)
    ? p.tags.map(String).filter(Boolean)
    : (p.tags && typeof p.tags === 'object' ? Object.keys(p.tags) : []);
  const sources = Array.isArray(p.sources) ? p.sources : [];
  const originUrl = sources.find((s: unknown) => typeof s === 'string' && /^https?:\/\//i.test(s.trim())) || '';
  const primaryFileType = inferFileType(originalUrl);
  return {
    id: nativeId,
    nativeId,
    sourceId: 'hybooru',
    sourceDisplayName: 'Hybooru',
    title: 'Hybooru #' + nativeId,
    tags,
    authorName: '',
    authorNativeId: '',
    sourceUrl: `${base}/posts/${nativeId}`,
    originUrl,
    originalUrl,
    previewUrl,
    sampleUrl: originalUrl,
    pageUrls: originalUrl && primaryFileType !== 'video' ? [originalUrl] : [],
    primaryFileType,
    rating: 'general',
    isR18: false,
    publishedAt: String(p.posted || ''),
    width: Number(p.width || 0),
    height: Number(p.height || 0),
    md5: String(p.md5 || hash),
    mediaHeaders: { Referer: base + '/' },
  };
}

const methods = {
  getNavigation: () => ({ items: navigation }),
  async search(a: Args) {
    const base = origin(a.baseUrl);
    const page = booruPage(a.page);
    const limit = Math.min(100, Math.max(1, Number(a.limit || 40)));
    const q = words(a.query).join(' ');
    const data = await getJson(a, '/api/post', { page, pageSize: limit, ...(q ? { query: q } : {}) });
    const rows = Array.isArray(data?.posts) ? data.posts : [];
    const items = rows.filter((p: Row) => p?.id != null).map((p: Row) => mapPost(p, base));
    const hasNext = items.length >= limit;
    return { items, page, hasNext, hasNextPage: hasNext, ...(hasNext ? { nextPage: page + 1 } : {}) };
  },
  async getDetail(a: Args) {
    const base = origin(a.baseUrl);
    const id = booruPostId(a.postId);
    const data = await getJson(a, '/api/post/' + id, {});
    if (String(data?.id) !== id) throw Error('Hybooru post not found');
    return mapPost(data, base);
  },
  buildWebLinks(a: Args) {
    const base = origin(a.baseUrl);
    return {
      homeUrl: base,
      postUrl: a.postId ? `${base}/posts/${booruPostId(a.postId)}` : null,
      tagUrl: a.tag ? `${base}/posts?query=${encodeURIComponent(a.tag)}` : null,
      artistUrl: null,
    };
  },
};

export = {
  getInfo(): SiteInfo & { functions: string[]; archetype: string } {
    const capabilities = Object.keys(methods);
    return {
      uuid: 'ptilo.site.hybooru',
      name: 'Hybooru',
      version: '1.0.0',
      iconUrl: '',
      describe: 'Hybooru self-hosted JSON API site adapter',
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
