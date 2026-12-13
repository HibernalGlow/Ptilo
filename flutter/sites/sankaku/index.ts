import type { SiteInfo, SiteNavigation } from 'ptilo-plugin-kit';
import { booruArtist, booruPage, booruPostId } from '../packages/booru-core/index';
import { buildQuery, origin, resolveUrl, words } from '../packages/longtail-core/index';

type Args = {
  baseUrl: string;
  apiKey?: string;
  cookie?: string;
  page?: number;
  query?: string;
  limit?: number;
  ratings?: string[];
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
    { id: 'week', method: 'popular' },
    { id: 'month', method: 'popular' },
  ],
}] as const satisfies readonly SiteNavigation[];

const ratingTokens: Record<string, string> = {
  safe: 's',
  general: 's',
  sensitive: 'q',
  questionable: 'q',
  explicit: 'e',
};

async function getJson(a: Args, path: string, params: Record<string, string | number>) {
  const headers: Record<string, string> = {
    Accept: 'application/json',
    'User-Agent': 'Ptilo/1.0.0 (+https://github.com/HibernalGlow/Ptilo)',
  };
  if (a.apiKey) headers.Authorization = 'Bearer ' + String(a.apiKey).trim();
  if (a.cookie) headers.Cookie = String(a.cookie).trim();
  const qs = buildQuery(params);
  const res = await fetch(origin(a.baseUrl) + path + (qs ? '?' + qs : ''), { method: 'GET', headers });
  const raw = await res.text();
  if (!res.ok) throw Error('Sankaku HTTP ' + res.status);
  try {
    return JSON.parse(raw);
  } catch {
    throw Error('Invalid Sankaku JSON');
  }
}

function mapPost(p: Row, base: string) {
  const nativeId = String(p.id ?? '').trim();
  if (!nativeId) throw Error('Missing Sankaku post id');
  const tags: string[] = [];
  const artistTags: string[] = [];
  if (Array.isArray(p.tags)) {
    for (const t of p.tags) {
      if (typeof t === 'string') {
        tags.push(t);
      } else if (t && typeof t === 'object') {
        const name = String(t.name || t.tagName || '').trim();
        if (name) {
          tags.push(name);
          if (Number(t.type) === 1) artistTags.push(name);
        }
      }
    }
  }
  const artist = booruArtist(artistTags);
  const originalUrl = resolveUrl(base, p.file_url || '');
  const sampleUrl = resolveUrl(base, p.sample_url || '');
  const previewUrl = resolveUrl(base, p.preview_url || p.sample_url || p.file_url || '');
  const ft = String(p.file_type || '').toLowerCase();
  const primaryFileType = ft.startsWith('video/') ? 'video' : (ft === 'image/gif' ? 'gif' : 'image');
  const rating = ({ s: 'general', q: 'questionable', e: 'explicit' } as Row)[String(p.rating || '').toLowerCase()] || 'general';
  const createdSec = Number(p.created_at?.s || 0);
  return {
    id: nativeId,
    nativeId,
    sourceId: 'sankaku',
    sourceDisplayName: 'Sankaku',
    title: tags.length ? tags.slice(0, 3).join(' ') : 'Sankaku #' + nativeId,
    tags,
    authorName: artist,
    authorNativeId: artist,
    uploaderName: String(p.author?.name || ''),
    sourceUrl: base + '/posts/' + nativeId,
    originalUrl,
    previewUrl,
    sampleUrl,
    pageUrls: originalUrl && primaryFileType !== 'video' ? [originalUrl] : [],
    primaryFileType,
    rating,
    isR18: rating === 'explicit' || rating === 'questionable',
    publishedAt: createdSec > 0 ? new Date(createdSec * 1000).toISOString() : '',
    width: Number(p.width || 0),
    height: Number(p.height || 0),
    score: p.total_score == null ? undefined : Number(p.total_score),
    totalBookmarks: p.fav_count == null ? undefined : Number(p.fav_count),
    md5: typeof p.md5 === 'string' ? p.md5 : '',
    mediaHeaders: { Referer: base + '/' },
  };
}

const methods = {
  getNavigation: () => ({ items: navigation }),
  async search(a: Args) {
    const base = origin(a.baseUrl);
    const page = booruPage(a.page);
    const limit = Math.min(100, Math.max(1, Number(a.limit || 40)));
    const parts = words(a.query);
    if (a.sort === 'popular_desc' && !parts.some(t => /^order:/i.test(t))) parts.push('order:popularity');
    else if ((a.sort === 'score' || a.sort === 'score_desc') && !parts.some(t => /^order:/i.test(t))) parts.push('order:quality');
    const r = a.ratings?.length === 1 && ratingTokens[a.ratings[0]];
    if (r && !parts.some(t => /^-?rating:/i.test(t))) parts.push('rating:' + r);
    const data = await getJson(a, '/posts', { tags: parts.join(' '), page, limit });
    const rows = Array.isArray(data) ? data : (Array.isArray(data?.data) ? data.data : null);
    if (!rows) throw Error('Invalid Sankaku posts');
    const items = rows
      .filter((p: Row) => p?.id && (p.preview_url || p.sample_url || p.file_url))
      .map((p: Row) => mapPost(p, base));
    const hasNext = rows.length >= limit;
    return { items, page, hasNext, hasNextPage: hasNext, ...(hasNext ? { nextPage: page + 1 } : {}) };
  },
  async popular(a: Args) {
    return methods.search({ ...a, sort: 'popular_desc' });
  },
  async getDetail(a: Args) {
    const base = origin(a.baseUrl);
    const id = String(a.postId ?? '').trim();
    if (!id) throw Error('Invalid post ID');
    const data = await getJson(a, '/posts/' + encodeURIComponent(id), {});
    const post = Array.isArray(data) ? data[0] : data;
    if (!post?.id) throw Error('Sankaku post not found');
    return mapPost(post, base);
  },
  async autocomplete(a: Args) {
    const q = String(a.query ?? '').trim();
    if (!q) return { items: [] };
    const limit = Math.min(30, Math.max(1, Number(a.limit || 20)));
    const rows = await getJson(a, '/tags/autosuggestCreating', { tag: q, show_meta: 1 });
    if (!Array.isArray(rows)) throw Error('Invalid Sankaku suggestions');
    return {
      items: rows
        .filter((e: Row) => typeof e?.name === 'string' && e.name)
        .slice(0, limit)
        .map((e: Row) => ({ name: e.name, label: e.name, category: e.type, postCount: e.count })),
    };
  },
  buildWebLinks(a: Args) {
    const base = origin(a.baseUrl);
    return {
      homeUrl: base,
      postUrl: a.postId ? base + '/posts/' + encodeURIComponent(String(a.postId).trim()) : null,
      tagUrl: a.tag ? base + '/?tags=' + encodeURIComponent(a.tag) : null,
      artistUrl: a.artist ? base + '/?tags=' + encodeURIComponent(a.artist) : null,
    };
  },
};

export = {
  getInfo(): SiteInfo & { functions: string[]; archetype: string } {
    const capabilities = Object.keys(methods);
    return {
      uuid: 'ptilo.site.sankaku',
      name: 'Sankaku',
      version: '1.0.0',
      iconUrl: '',
      describe: 'Sankaku REST v2 site adapter',
      function: [],
      functions: capabilities,
      archetype: 'booru',
      ptilo: {
        apiVersion: 1,
        archetype: 'booru',
        contentTypes: ['illustration', 'video'],
        capabilities,
        navigation,
        sorts: ['date_desc', 'popular_desc', 'score'],
      },
    };
  },
  ...methods,
};
