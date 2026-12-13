import type { SiteInfo, SiteNavigation } from 'ptilo-plugin-kit';
import { booruPage, booruPostId } from '../packages/booru-core/index';
import { buildQuery, origin, resolveUrl, toBase64 } from '../packages/longtail-core/index';

type Args = {
  baseUrl: string;
  login?: string;
  apiKey?: string;
  cookie?: string;
  page?: number;
  query?: string;
  limit?: number;
  postId?: string;
  artist?: string;
  tag?: string;
};
type Row = Record<string, any>;

const navigation = [{
  id: 'home',
  views: [{ id: 'latest', method: 'search' }],
}] as const satisfies readonly SiteNavigation[];

async function getJson(a: Args, path: string, params: Record<string, string | number>) {
  const headers: Record<string, string> = {
    Accept: 'application/json',
    'User-Agent': 'Ptilo/1.0.0 (+https://github.com/HibernalGlow/Ptilo)',
  };
  if (a.login && a.apiKey) {
    headers.Authorization = 'Token ' + toBase64(`${String(a.login).trim()}:${String(a.apiKey).trim()}`);
  }
  if (a.cookie) headers.Cookie = String(a.cookie).trim();
  const qs = buildQuery(params);
  const res = await fetch(origin(a.baseUrl) + path + (qs ? '?' + qs : ''), { method: 'GET', headers });
  const raw = await res.text();
  if (!res.ok) throw Error('Szurubooru HTTP ' + res.status);
  try {
    return JSON.parse(raw);
  } catch {
    throw Error('Invalid Szurubooru JSON');
  }
}

function mapPost(p: Row, base: string) {
  const nativeId = booruPostId(p.id);
  const originalUrl = resolveUrl(base, p.contentUrl || '');
  const previewUrl = resolveUrl(base, p.thumbnailUrl || p.contentUrl || '');
  const tags = Array.isArray(p.tags)
    ? p.tags
        .map((t: any) => (typeof t === 'string' ? t : (Array.isArray(t?.names) ? String(t.names[0] || '') : '')))
        .filter(Boolean)
    : [];
  const safety = String(p.safety || 'safe').toLowerCase();
  const rating = safety === 'unsafe' ? 'explicit' : (safety === 'sketchy' ? 'questionable' : 'general');
  const postType = String(p.type || 'image').toLowerCase();
  const primaryFileType = postType === 'video' ? 'video' : (postType === 'animation' ? 'gif' : 'image');
  return {
    id: nativeId,
    nativeId,
    sourceId: 'szurubooru',
    sourceDisplayName: 'Szurubooru',
    title: tags.length ? tags.slice(0, 3).join(' ') : 'Szurubooru #' + nativeId,
    tags,
    authorName: '',
    authorNativeId: '',
    uploaderName: String(p.user?.name || ''),
    sourceUrl: base + '/post/' + nativeId,
    originalUrl,
    previewUrl,
    sampleUrl: originalUrl,
    pageUrls: originalUrl && primaryFileType !== 'video' ? [originalUrl] : [],
    primaryFileType,
    rating,
    isR18: rating === 'explicit' || rating === 'questionable',
    publishedAt: String(p.creationTime || ''),
    width: Number(p.canvasWidth || 0),
    height: Number(p.canvasHeight || 0),
    score: p.score == null ? undefined : Number(p.score),
    totalBookmarks: p.favoriteCount == null ? undefined : Number(p.favoriteCount),
    md5: typeof p.checksumMD5 === 'string' ? p.checksumMD5 : '',
    mediaHeaders: { Referer: base + '/' },
  };
}

const methods = {
  getNavigation: () => ({ items: navigation }),
  async search(a: Args) {
    const base = origin(a.baseUrl);
    const page = booruPage(a.page);
    const limit = Math.min(100, Math.max(1, Number(a.limit || 40)));
    const offset = (page - 1) * limit;
    const data = await getJson(a, '/api/posts/', { query: String(a.query ?? '').trim(), offset, limit });
    const rows = Array.isArray(data?.results) ? data.results : null;
    if (!rows) throw Error('Invalid Szurubooru posts');
    const items = rows
      .filter((p: Row) => p?.id && (p.thumbnailUrl || p.contentUrl))
      .map((p: Row) => mapPost(p, base));
    const total = Number(data?.total || 0);
    const hasNext = offset + items.length < total && items.length > 0;
    return { items, page, total, hasNext, hasNextPage: hasNext, ...(hasNext ? { nextPage: page + 1 } : {}) };
  },
  async getDetail(a: Args) {
    const base = origin(a.baseUrl);
    const id = booruPostId(a.postId);
    const data = await getJson(a, '/api/post/' + id, {});
    if (String(data?.id) !== id) throw Error('Szurubooru post not found');
    return mapPost(data, base);
  },
  async autocomplete(a: Args) {
    const q = String(a.query ?? '').trim();
    if (!q) return { items: [] };
    const limit = Math.min(30, Math.max(1, Number(a.limit || 20)));
    const data = await getJson(a, '/api/tags/', { query: q + '*', limit });
    const rows = Array.isArray(data?.results) ? data.results : [];
    return {
      items: rows
        .map((t: Row) => {
          const name = Array.isArray(t?.names) ? String(t.names[0] || '') : '';
          return { name, label: name, category: String(t.category || 'general'), postCount: Number(t.usages || 0) };
        })
        .filter((x: Row) => x.name)
        .slice(0, limit),
    };
  },
  buildWebLinks(a: Args) {
    const base = origin(a.baseUrl);
    return {
      homeUrl: base,
      postUrl: a.postId ? base + '/post/' + booruPostId(a.postId) : null,
      tagUrl: a.tag ? base + '/posts/query=' + encodeURIComponent(a.tag) : null,
      artistUrl: a.artist ? base + '/posts/query=' + encodeURIComponent(a.artist) : null,
    };
  },
};

export = {
  getInfo(): SiteInfo & { functions: string[]; archetype: string } {
    const capabilities = Object.keys(methods);
    return {
      uuid: 'ptilo.site.szurubooru',
      name: 'Szurubooru',
      version: '1.0.0',
      iconUrl: '',
      describe: 'Szurubooru self-hosted REST API site adapter',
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
