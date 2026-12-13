import type { SiteInfo, SiteNavigation } from 'ptilo-plugin-kit';
import { booruPage } from '../packages/booru-core/index';

type Args = {
  baseUrl: string;
  apiKey?: string;
  cookie?: string;
  page?: number;
  query?: string;
  ratings?: string[];
  sort?: string;
  range?: string;
  postId?: string;
  artist?: string;
  tag?: string;
};
type Row = Record<string, any>;

const navigation = [{
  id: 'home',
  views: [
    { id: 'latest', method: 'search' },
    { id: 'day', method: 'popular' },
    { id: 'week', method: 'popular' },
    { id: 'month', method: 'popular' },
  ],
}] as const satisfies readonly SiteNavigation[];

function origin(a: Args) {
  const base = String(a.baseUrl || '').trim().replace(/\/+$/, '');
  if (!/^https?:\/\/[^/?#@\s]+(?:\/[^?#]*)?$/i.test(base)) throw Error('Invalid baseUrl');
  return base;
}

function apiOrigin(base: string) {
  return base.endsWith('/api/v1') ? base : base + '/api/v1';
}

function webOrigin(base: string) {
  return base.replace(/\/api\/v1$/i, '');
}

function wallhavenId(id: unknown): string {
  const value = String(id ?? '').trim();
  if (!/^[a-zA-Z0-9-]+$/.test(value)) throw Error('Invalid Wallhaven post ID');
  return value;
}

function purityBits(ratings?: string[], hasApiKey = false): string {
  if (!ratings?.length) return hasApiKey ? '111' : '110';
  let sfw = false;
  let sketchy = false;
  let nsfw = false;
  for (const r of ratings) {
    const low = r.trim().toLowerCase();
    if (['g', 's', 'safe', 'general', 'sfw'].includes(low)) sfw = true;
    else if (['q', 'sensitive', 'questionable', 'sketchy'].includes(low)) sketchy = true;
    else if (['e', 'explicit', 'nsfw'].includes(low)) nsfw = true;
  }
  const bits = `${sfw ? '1' : '0'}${sketchy ? '1' : '0'}${nsfw && hasApiKey ? '1' : '0'}`;
  return bits === '000' ? '100' : bits;
}

function sortingParams(sort?: string): { sorting: string; order: string } {
  switch ((sort || 'date_desc').trim().toLowerCase()) {
    case 'date_asc':
    case 'oldest':
      return { sorting: 'date_added', order: 'asc' };
    case 'score_desc':
    case 'popular_desc':
    case 'fav_desc':
    case 'favorites':
      return { sorting: 'favorites', order: 'desc' };
    case 'views':
      return { sorting: 'views', order: 'desc' };
    case 'hot':
      return { sorting: 'hot', order: 'desc' };
    case 'random':
      return { sorting: 'random', order: 'desc' };
    default:
      return { sorting: 'date_added', order: 'desc' };
  }
}

async function get(a: Args, path: string, params: Record<string, string | number>) {
  const headers: Record<string, string> = {
    Accept: 'application/json',
    'User-Agent': 'Ptilo/1.0.0 (+https://github.com/HibernalGlow/Ptilo)',
  };
  if (a.apiKey) headers['X-API-Key'] = String(a.apiKey).trim();
  if (a.cookie) headers.Cookie = String(a.cookie).trim();
  const q = Object.entries(params)
    .filter(([, v]) => v !== '' && v !== undefined && v !== null)
    .map(([k, v]) => encodeURIComponent(k) + '=' + encodeURIComponent(String(v)))
    .join('&');
  const response = await fetch(apiOrigin(origin(a)) + path + (q ? '?' + q : ''), { method: 'GET', headers });
  const raw = await response.text();
  if (!response.ok) throw Error('Wallhaven HTTP ' + response.status);
  try {
    return JSON.parse(raw);
  } catch {
    throw Error('Invalid Wallhaven JSON');
  }
}

function mapPost(p: Row, a: Args) {
  const web = webOrigin(origin(a));
  const nativeId = wallhavenId(p.id);
  const originalUrl = String(p.path || '');
  const previewUrl = String(p.thumbs?.original || p.thumbs?.large || p.thumbs?.small || originalUrl);
  const tags = Array.isArray(p.tags)
    ? p.tags.map((t: Row | string) => (typeof t === 'string' ? t : String(t?.name || ''))).filter(Boolean)
    : [];
  const purity = String(p.purity || 'sfw').toLowerCase();
  const rating = purity === 'nsfw' ? 'explicit' : purity === 'sketchy' ? 'questionable' : 'general';
  const uploader = String(p.uploader?.username || '');
  const favs = p.favorites == null ? undefined : Number(p.favorites);
  return {
    id: nativeId,
    nativeId,
    sourceId: 'wallhaven',
    sourceDisplayName: 'Wallhaven',
    title: tags.length ? tags.slice(0, 3).join(' ') : 'Wallhaven #' + nativeId,
    tags,
    authorName: '',
    authorNativeId: '',
    uploaderName: uploader,
    sourceUrl: String(p.url || web + '/w/' + nativeId),
    originUrl: typeof p.source === 'string' && /^https?:\/\//i.test(p.source.trim()) ? p.source.trim() : '',
    originalUrl,
    previewUrl,
    sampleUrl: String(p.thumbs?.large || previewUrl),
    pageUrls: originalUrl ? [originalUrl] : [],
    primaryFileType: 'image',
    rating,
    isR18: rating === 'explicit' || rating === 'questionable',
    publishedAt: String(p.created_at || ''),
    width: Number(p.dimension_x || 0),
    height: Number(p.dimension_y || 0),
    score: favs,
    totalBookmarks: favs,
    fileSize: typeof p.file_size === 'number' && p.file_size >= 0 ? p.file_size : undefined,
    mediaHeaders: { Referer: web + '/' },
  };
}

const methods = {
  getNavigation: () => ({ items: navigation }),
  async search(a: Args) {
    const page = booruPage(a.page);
    const { sorting, order } = sortingParams(a.sort);
    const params: Record<string, string | number> = {
      sorting,
      order,
      categories: '010',
      purity: purityBits(a.ratings, Boolean(a.apiKey)),
      page,
    };
    const q = String(a.query ?? '').trim();
    if (q) params.q = q;
    const raw = await get(a, '/search', params);
    const rows = Array.isArray(raw?.data) ? raw.data : null;
    if (!rows) throw Error('Invalid Wallhaven search');
    const items = rows.filter((p: Row) => p?.id).map((p: Row) => mapPost(p, a));
    const current = Number(raw?.meta?.current_page || page);
    const last = Number(raw?.meta?.last_page || current);
    const hasNext = current < last && items.length > 0;
    return { items, page: current, hasNext, hasNextPage: hasNext, ...(hasNext ? { nextPage: current + 1 } : {}) };
  },
  async popular(a: Args) {
    const page = booruPage(a.page);
    const range = a.range || 'month';
    const topRange = range === 'day' ? '1d' : range === 'week' ? '1w' : '1M';
    const raw = await get(a, '/search', {
      sorting: 'toplist',
      order: 'desc',
      topRange,
      categories: '010',
      purity: purityBits(a.ratings, Boolean(a.apiKey)),
      page,
    });
    const rows = Array.isArray(raw?.data) ? raw.data : null;
    if (!rows) throw Error('Invalid Wallhaven toplist');
    const items = rows.filter((p: Row) => p?.id).map((p: Row) => mapPost(p, a));
    const current = Number(raw?.meta?.current_page || page);
    const last = Number(raw?.meta?.last_page || current);
    const hasNext = current < last && items.length > 0;
    return { items, page: current, hasNext, hasNextPage: hasNext, ...(hasNext ? { nextPage: current + 1 } : {}) };
  },
  async getDetail(a: Args) {
    const id = wallhavenId(a.postId);
    const raw = await get(a, '/w/' + id, {});
    const post = raw?.data ?? raw;
    if (String(post?.id) !== id) throw Error('Unexpected Wallhaven post');
    return mapPost(post, a);
  },
  buildWebLinks(a: Args) {
    const web = webOrigin(origin(a));
    const searchUrl = (s: string) => web + '/search?q=' + encodeURIComponent(s);
    return {
      homeUrl: web,
      postUrl: a.postId ? web + '/w/' + wallhavenId(a.postId) : null,
      tagUrl: a.tag ? searchUrl(a.tag) : null,
      artistUrl: a.artist ? searchUrl(a.artist.replace(/^booru:[^:]+:/, '')) : null,
    };
  },
};

export = {
  getInfo(): SiteInfo & { functions: string[]; archetype: string } {
    const capabilities = Object.keys(methods);
    return {
      uuid: 'ptilo.site.wallhaven',
      name: 'Wallhaven',
      version: '1.0.0',
      iconUrl: '',
      describe: 'Wallhaven API v1 site adapter',
      function: [],
      functions: capabilities,
      archetype: 'booru',
      ptilo: {
        apiVersion: 1,
        archetype: 'booru',
        contentTypes: ['illustration'],
        capabilities,
        navigation,
        sorts: ['date_desc', 'date_asc', 'score_desc', 'random'],
      },
    };
  },
  ...methods,
};
