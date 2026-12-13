import type { SiteInfo, SiteNavigation } from 'ptilo-plugin-kit';
import { booruArtist, booruPage, booruPostId } from '../packages/booru-core/index';
import { buildQuery, origin, resolveUrl, words } from '../packages/longtail-core/index';

type Args = {
  baseUrl: string;
  sourceId?: string;
  apiKey?: string;
  cookie?: string;
  page?: number;
  query?: string;
  limit?: number;
  sort?: string;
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
  ],
}] as const satisfies readonly SiteNavigation[];

const sorts: Record<string, string> = {
  date_desc: 'created_at',
  popular_desc: 'wilson_score',
  score: 'wilson_score',
  score_desc: 'wilson_score',
  favorites: 'faves',
  random: 'random',
};

async function getJson(a: Args, path: string, params: Record<string, string | number>) {
  const headers: Record<string, string> = {
    Accept: 'application/json',
    'User-Agent': 'Ptilo/1.0.0 (+https://github.com/HibernalGlow/Ptilo)',
  };
  if (a.cookie) headers.Cookie = String(a.cookie).trim();
  if (a.apiKey) params.key = String(a.apiKey).trim();
  const qs = buildQuery(params);
  const res = await fetch(origin(a.baseUrl) + path + (qs ? '?' + qs : ''), { method: 'GET', headers });
  const raw = await res.text();
  if (!res.ok) throw Error('Philomena HTTP ' + res.status);
  try {
    return JSON.parse(raw);
  } catch {
    throw Error('Invalid Philomena JSON');
  }
}

function mapPost(p: Row, base: string, sourceId: string) {
  const nativeId = booruPostId(p.id);
  const tags = Array.isArray(p.tags) ? p.tags.map(String).filter(Boolean) : [];
  const artistTags = tags.filter(t => t.startsWith('artist:')).map(t => t.slice(7));
  const artist = booruArtist(artistTags);
  const reps = p.representations && typeof p.representations === 'object' ? p.representations : {};
  const originalUrl = resolveUrl(base, reps.full || p.view_url || '');
  const sampleUrl = resolveUrl(base, reps.large || reps.medium || '');
  const previewUrl = resolveUrl(base, reps.medium || reps.thumb || reps.full || '');
  const lowerTags = tags.map(t => t.toLowerCase());
  const rating = lowerTags.includes('explicit')
    ? 'explicit'
    : (lowerTags.includes('questionable') || lowerTags.includes('suggestive') ? 'questionable' : 'general');
  const fmt = String(p.format || '').toLowerCase();
  const primaryFileType = fmt === 'webm' || fmt === 'mp4' ? 'video' : (fmt === 'gif' ? 'gif' : 'image');
  return {
    id: nativeId,
    nativeId,
    sourceId,
    sourceDisplayName: 'Philomena',
    title: tags.length ? tags.slice(0, 3).join(', ') : '#' + nativeId,
    caption: String(p.description || ''),
    description: String(p.description || ''),
    tags,
    authorName: artist,
    authorNativeId: artist,
    uploaderName: String(p.uploader || ''),
    sourceUrl: base + '/images/' + nativeId,
    originUrl: typeof p.source_url === 'string' && /^https?:\/\//i.test(p.source_url.trim()) ? p.source_url.trim() : '',
    originalUrl,
    previewUrl,
    sampleUrl,
    pageUrls: originalUrl && primaryFileType !== 'video' ? [originalUrl] : [],
    primaryFileType,
    rating,
    isR18: rating === 'explicit' || rating === 'questionable',
    publishedAt: String(p.created_at || ''),
    width: Number(p.width || 0),
    height: Number(p.height || 0),
    score: p.score == null ? undefined : Number(p.score),
    totalBookmarks: p.faves == null ? undefined : Number(p.faves),
    md5: typeof p.sha512_hash === 'string' ? p.sha512_hash : '',
    mediaHeaders: { Referer: base + '/' },
  };
}

const methods = {
  getNavigation: () => ({ items: navigation }),
  async search(a: Args) {
    const base = origin(a.baseUrl);
    const page = booruPage(a.page);
    const perPage = Math.min(50, Math.max(1, Number(a.limit || 25)));
    const q = String(a.query ?? '').trim() || '*';
    const sf = sorts[String(a.sort || 'date_desc').toLowerCase()] || 'created_at';
    const data = await getJson(a, '/api/v1/json/search/images', { q, page, per_page: perPage, sf });
    const rows = Array.isArray(data?.images) ? data.images : null;
    if (!rows) throw Error('Invalid Philomena images');
    const sourceId = (a.sourceId || 'philomena').replace(/^booru\./i, '') || 'philomena';
    const items = rows
      .filter((p: Row) => p?.id && (p.representations?.medium || p.representations?.thumb || p.representations?.full))
      .map((p: Row) => mapPost(p, base, sourceId));
    const total = Number(data?.total || 0);
    const hasNext = page * perPage < total && items.length > 0;
    return { items, page, total, hasNext, hasNextPage: hasNext, ...(hasNext ? { nextPage: page + 1 } : {}) };
  },
  async popular(a: Args) {
    return methods.search({ ...a, sort: 'popular_desc' });
  },
  async getDetail(a: Args) {
    const base = origin(a.baseUrl);
    const id = booruPostId(a.postId);
    const data = await getJson(a, '/api/v1/json/images/' + id, {});
    const image = data?.image ?? data;
    if (String(image?.id) !== id) throw Error('Philomena image not found');
    const sourceId = (a.sourceId || 'philomena').replace(/^booru\./i, '') || 'philomena';
    return mapPost(image, base, sourceId);
  },
  async getComments(a: Args) {
    const id = booruPostId(a.postId);
    const data = await getJson(a, '/api/v1/json/search/comments', { q: 'image_id:' + id, per_page: 50 });
    const rows = Array.isArray(data?.comments) ? data.comments : [];
    return {
      items: rows.map((c: Row) => ({
        id: String(c.id ?? ''),
        authorName: String(c.author || 'anonymous'),
        body: String(c.body || ''),
        publishedAt: String(c.created_at || ''),
      })),
    };
  },
  async autocomplete(a: Args) {
    const q = words(a.query).join(' ');
    if (!q) return { items: [] };
    const limit = Math.min(30, Math.max(1, Number(a.limit || 20)));
    const data = await getJson(a, '/api/v1/json/search/tags', { q: `name:${q}*`, per_page: limit });
    const rows = Array.isArray(data?.tags) ? data.tags : [];
    return {
      items: rows
        .filter((t: Row) => typeof t?.name === 'string' && t.name)
        .slice(0, limit)
        .map((t: Row) => ({ name: t.name, label: t.name, category: t.category || 'general', postCount: Number(t.images || 0) })),
    };
  },
  buildWebLinks(a: Args) {
    const base = origin(a.baseUrl);
    return {
      homeUrl: base,
      postUrl: a.postId ? base + '/images/' + booruPostId(a.postId) : null,
      tagUrl: a.tag ? base + '/search?q=' + encodeURIComponent(a.tag) : null,
      artistUrl: a.artist ? base + '/search?q=' + encodeURIComponent('artist:' + a.artist) : null,
    };
  },
};

export = {
  getInfo(): SiteInfo & { functions: string[]; archetype: string } {
    const capabilities = Object.keys(methods);
    return {
      uuid: 'ptilo.site.philomena',
      name: 'Philomena',
      version: '1.0.0',
      iconUrl: '',
      describe: 'Philomena REST v1 site adapter (Derpibooru / Furbooru)',
      function: [],
      functions: capabilities,
      archetype: 'booru',
      ptilo: {
        apiVersion: 1,
        archetype: 'booru',
        contentTypes: ['illustration', 'video'],
        capabilities,
        navigation,
        sorts: ['date_desc', 'popular_desc', 'favorites', 'random'],
      },
    };
  },
  ...methods,
};
