import type { SiteInfo, SiteNavigation } from 'ptilo-plugin-kit';
import { booruPage, booruPostId, booruArtist } from '../packages/booru-core/index';

type Args = {
  baseUrl: string;
  login?: string;
  apiKey?: string;
  cookie?: string;
  page?: number;
  query?: string;
  limit?: number;
  ratings?: string[];
  sort?: string;
  range?: string;
  date?: string;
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

const sorts: Record<string, string> = {
  date_desc: '',
  date_asc: 'id_asc',
  score_desc: 'score',
  popular_desc: 'favcount',
  fav_desc: 'favcount',
  random: 'random',
};

const ratingTokens: Record<string, string> = {
  safe: 's',
  general: 's',
  sensitive: 'q',
  questionable: 'q',
  explicit: 'e',
};

const words = (value: unknown) => String(value ?? '').trim().split(/\s+/).filter(Boolean);

function origin(a: Args) {
  const base = String(a.baseUrl || '').trim().replace(/\/+$/, '');
  if (!/^https?:\/\/[^/?#@\s]+(?:\/[^?#]*)?$/i.test(base)) throw Error('Invalid baseUrl');
  return base;
}

function buildTags(a: Args): string {
  const parts = words(a.query);
  const order = sorts[a.sort || 'date_desc'];
  if (order && !parts.some(t => /^order:/i.test(t))) parts.push('order:' + order);
  const r = a.ratings?.length === 1 && ratingTokens[a.ratings[0]];
  if (r && !parts.some(t => /^-?rating:/i.test(t))) parts.push('rating:' + r);
  return parts.join(' ');
}

async function get(a: Args, path: string, params: Record<string, string | number>) {
  const headers: Record<string, string> = {
    Accept: 'application/json',
    'User-Agent': 'Ptilo/1.0.0 (+https://github.com/HibernalGlow/Ptilo)',
  };
  if (a.cookie) headers.Cookie = String(a.cookie).trim();
  if (a.login && a.apiKey) {
    params.login = a.login;
    params.api_key = a.apiKey;
  }
  const q = Object.entries(params)
    .filter(([, v]) => v !== '' && v !== undefined && v !== null)
    .map(([k, v]) => encodeURIComponent(k) + '=' + encodeURIComponent(String(v)))
    .join('&');
  const response = await fetch(origin(a) + path + (q ? '?' + q : ''), { method: 'GET', headers });
  const raw = await response.text();
  if (!response.ok) throw Error('e621 HTTP ' + response.status);
  try {
    return JSON.parse(raw);
  } catch {
    throw Error('Invalid e621 JSON');
  }
}

function mapPost(p: Row, a: Args) {
  const base = origin(a);
  const nativeId = booruPostId(p.id);
  const tagGroups: Record<string, string[]> = {};
  const allTags: string[] = [];
  if (p.tags && typeof p.tags === 'object') {
    for (const k of ['artist', 'copyright', 'character', 'species', 'general', 'meta']) {
      const arr = Array.isArray(p.tags[k]) ? p.tags[k].map(String).filter(Boolean) : [];
      if (arr.length) {
        tagGroups[k] = arr;
        allTags.push(...arr);
      }
    }
  }
  const artist = booruArtist((tagGroups.artist ?? []).filter(t => t.toLowerCase() !== 'conditional_dnp'));
  const originalUrl = String(p.file?.url || '');
  const sampleUrl = String(p.sample?.url || '');
  const previewUrl = String(p.preview?.url || sampleUrl || originalUrl);
  const ext = String(p.file?.ext || '').toLowerCase();
  const isVideo = /^(mp4|webm|mov)$/i.test(ext);
  const rating = ({ s: 'general', q: 'questionable', e: 'explicit' } as Row)[String(p.rating || '').toLowerCase()] || 'general';
  const sources = Array.isArray(p.sources) ? p.sources : [];
  const originUrl = sources.find((s: unknown) => typeof s === 'string' && /^https?:\/\//i.test(s.trim())) || '';
  return {
    id: nativeId,
    nativeId,
    sourceId: 'e621',
    sourceDisplayName: 'e621 / e926',
    title: artist ? artist + ' #' + nativeId : '#' + nativeId,
    caption: String(p.description || ''),
    description: String(p.description || ''),
    tags: allTags,
    tagGroups,
    authorName: artist,
    authorNativeId: artist,
    uploaderName: String(p.uploader_name || ''),
    sourceUrl: base + '/posts/' + nativeId,
    originUrl,
    originalUrl,
    previewUrl,
    sampleUrl,
    pageUrls: originalUrl && !isVideo ? [originalUrl] : [],
    primaryFileType: isVideo ? 'video' : 'image',
    rating,
    isR18: rating === 'explicit' || rating === 'questionable',
    publishedAt: String(p.created_at || ''),
    width: Number(p.file?.width || 0),
    height: Number(p.file?.height || 0),
    score: p.score?.total == null ? undefined : Number(p.score.total),
    totalBookmarks: p.fav_count == null ? undefined : Number(p.fav_count),
    md5: String(p.file?.md5 || ''),
    fileSize: typeof p.file?.size === 'number' && p.file.size >= 0 ? p.file.size : undefined,
    mediaHeaders: { Referer: base + '/' },
  };
}

const methods = {
  getNavigation: () => ({ items: navigation }),
  async search(a: Args) {
    const page = booruPage(a.page);
    const limit = Math.min(100, Math.max(1, Number(a.limit || 40)));
    const data = await get(a, '/posts.json', { page, limit, tags: buildTags(a) });
    const rows = Array.isArray(data?.posts) ? data.posts : null;
    if (!rows) throw Error('Invalid e621 posts');
    const items = rows
      .filter((p: Row) => p?.id && (p.preview?.url || p.sample?.url || p.file?.url))
      .map((p: Row) => mapPost(p, a));
    const hasNext = rows.length >= limit;
    return { items, page, hasNext, hasNextPage: hasNext, ...(hasNext ? { nextPage: page + 1 } : {}) };
  },
  async popular(a: Args) {
    const page = booruPage(a.page);
    if (page > 1) return { items: [], page, hasNext: false, hasNextPage: false };
    const scale = a.range || 'day';
    if (!['day', 'week', 'month'].includes(scale)) throw Error('Unsupported period');
    const data = await get(a, '/popular.json', { scale, ...(a.date ? { date: a.date } : {}) });
    const rows = Array.isArray(data?.posts) ? data.posts : (Array.isArray(data) ? data : null);
    if (!rows) throw Error('Invalid e621 popular posts');
    const items = rows
      .filter((p: Row) => p?.id && (p.preview?.url || p.sample?.url || p.file?.url))
      .map((p: Row) => mapPost(p, a));
    return { items, page, hasNext: false, hasNextPage: false };
  },
  async getDetail(a: Args) {
    const id = booruPostId(a.postId);
    const data = await get(a, '/posts/' + id + '.json', {});
    const post = data?.post ?? data;
    if (String(post?.id) !== id) throw Error('Unexpected e621 post');
    return mapPost(post, a);
  },
  async autocomplete(a: Args) {
    const q = String(a.query ?? '').trim();
    if (!q) return { items: [] };
    const limit = Math.min(30, Math.max(1, Number(a.limit || 20)));
    const rows = await get(a, '/tags/autocomplete.json', { 'search[name_matches]': q, expiry: 7 });
    if (!Array.isArray(rows)) throw Error('Invalid e621 suggestions');
    return {
      items: rows
        .filter((e: Row) => typeof e?.name === 'string' && e.name)
        .slice(0, limit)
        .map((e: Row) => ({ name: e.name, label: e.name, category: e.category, postCount: e.post_count })),
    };
  },
  buildWebLinks(a: Args) {
    const base = origin(a);
    const tagUrl = (s: string) => base + '/posts?tags=' + encodeURIComponent(s);
    return {
      homeUrl: base,
      postUrl: a.postId ? base + '/posts/' + booruPostId(a.postId) : null,
      tagUrl: a.tag ? tagUrl(a.tag) : null,
      artistUrl: a.artist ? tagUrl(a.artist.replace(/^booru:[^:]+:/, '')) : null,
    };
  },
};

export = {
  getInfo(): SiteInfo & { functions: string[]; archetype: string } {
    const capabilities = Object.keys(methods);
    return {
      uuid: 'ptilo.site.e621',
      name: 'e621 / e926',
      version: '1.0.0',
      iconUrl: '',
      describe: 'e621 / e926 JSON API site adapter',
      function: [],
      functions: capabilities,
      archetype: 'booru',
      ptilo: {
        apiVersion: 1,
        archetype: 'booru',
        contentTypes: ['illustration', 'video'],
        capabilities,
        navigation,
        sorts: ['date_desc', 'date_asc', 'score_desc', 'fav_desc', 'random'],
      },
    };
  },
  ...methods,
};
