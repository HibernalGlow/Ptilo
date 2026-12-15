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
  popular_desc: 'score',
  updated_desc: 'updated',
  fav_desc: 'favcount',
  random: 'random',
};
const ratings: Record<string, string> = {
  safe: 'g',
  general: 'g',
  sensitive: 's',
  questionable: 'q',
  explicit: 'e',
};
const words = (value: unknown) => String(value ?? '').trim().split(/\s+/).filter(Boolean);

function tags(a: Args) {
  const parts = words(a.query);
  const order = sorts[a.sort || 'date_desc'];
  if (order && !parts.some(t => /^(order|ordfav|ordvote|ordfavgroup|ordpool):/i.test(t))) {
    parts.push('order:' + order);
  }
  const mappedRatings = [...new Set((a.ratings || []).map(v => ratings[v]).filter(Boolean))];
  if (mappedRatings.length > 0 && mappedRatings.length < 4 && !parts.some(t => /^-?rating:/i.test(t))) {
    parts.push('rating:' + mappedRatings.join(','));
  }
  return parts.join(' ');
}

function origin(a: Args) {
  const base = String(a.baseUrl || '').trim().replace(/\/+$/, '');
  if (!/^https?:\/\/[^/?#@\s]+(?:\/[^?#]*)?$/i.test(base)) throw Error('Invalid baseUrl');
  return base;
}

async function get(a: Args, path: string, params: Record<string, string | number>) {
  const headers: Record<string, string> = {
    Accept: 'application/json',
    'User-Agent': 'Ptilo/1.0.0 (+https://github.com/HibernalGlow/Ptilo)',
  };
  if (a.cookie) headers.Cookie = a.cookie;
  if (a.login && a.apiKey) {
    params.login = a.login;
    params.api_key = a.apiKey;
  }
  const q = Object.entries(params)
    .map(([k, v]) => encodeURIComponent(k) + '=' + encodeURIComponent(v))
    .join('&');
  const response = await fetch(origin(a) + path + (q ? '?' + q : ''), { method: 'GET', headers });
  const data = await response.text();
  if (!response.ok) {
    if (response.status === 422 && /tag limit|too many tags|more than \d+ tags/i.test(data)) return null;
    throw Error('AIBooru HTTP ' + response.status);
  }
  return JSON.parse(data);
}

const IMAGE_USER_AGENT =
  'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';

function mediaUrl(base: string, raw: unknown): string {
  const s = String(raw ?? '').trim();
  if (!s) return '';
  if (/^https?:\/\//i.test(s)) {
    const doubleSlash = s.match(/^https?:\/\/[^/]+\/\/([^/]+\.[^/]+\/.*)$/i);
    return doubleSlash ? 'https://' + doubleSlash[1] : s;
  }
  if (s.startsWith('//')) return 'https:' + s;
  if (s.startsWith('/')) return base + s;
  return base + '/' + s;
}

function variantUrl(p: Row, preferred: string[]): string {
  const variants = p?.media_asset?.variants;
  if (!Array.isArray(variants)) return '';
  for (const kind of preferred) {
    const found = variants.find(
      (v: Row) => String(v?.type ?? '').toLowerCase() === kind && typeof v?.url === 'string' && v.url.trim(),
    );
    if (found) return found.url.trim();
  }
  return '';
}

function mapPost(p: Row, a: Args) {
  const base = origin(a);
  const nativeId = booruPostId(p.id);
  const tagGroups: Record<string, string[]> = {};
  for (const k of ['artist', 'copyright', 'character', 'general', 'meta']) {
    const values = words(p['tag_string_' + k]);
    if (values.length) tagGroups[k] = values;
  }
  const artist = booruArtist(tagGroups.artist ?? []);
  const originalUrl = mediaUrl(
    base,
    p.file_url || variantUrl(p, ['original', 'full', 'sample', '720x720']),
  );
  const sampleUrl = mediaUrl(
    base,
    p.large_file_url || variantUrl(p, ['sample', '720x720']),
  );
  const previewUrl = mediaUrl(
    base,
    p.preview_file_url ||
      variantUrl(p, ['360x360', '180x180', '720x720', 'sample', 'original']) ||
      sampleUrl ||
      originalUrl,
  );
  const rating = ({ g: 'general', s: 'sensitive', q: 'questionable', e: 'explicit' } as Row)[p.rating] || 'general';
  return {
    id: nativeId,
    nativeId,
    sourceId: 'aibooru',
    sourceDisplayName: 'AIBooru',
    title: artist ? artist + ' #' + nativeId : '#' + nativeId,
    tags: words(p.tag_string),
    tagGroups,
    authorName: artist,
    authorNativeId: artist,
    uploaderName: p.uploader?.name || p.uploader_name || '',
    sourceUrl: base + '/posts/' + nativeId,
    originUrl: p.source || '',
    originalUrl,
    previewUrl,
    thumbUrl: previewUrl,
    sampleUrl,
    pageUrls: originalUrl ? [originalUrl] : (previewUrl ? [previewUrl] : []),
    primaryFileType: /^(mp4|webm|mov)$/i.test(p.file_ext) ? 'video' : 'image',
    rating,
    isR18: rating === 'explicit',
    publishedAt: p.created_at,
    width: p.image_width,
    height: p.image_height,
    score: p.score,
    totalBookmarks: p.fav_count,
    md5: p.md5,
    fileSize: p.file_size,
    mediaHeaders: {
      Referer: base + '/',
      'User-Agent': IMAGE_USER_AGENT,
    },
  };
}

const limitError = { errorCode: 'tag_limit' };
async function list(a: Args, popular: boolean) {
  const page = booruPage(a.page);
  const limit = popular ? 20 : Math.min(100, Math.max(1, a.limit || 24));
  const rows = popular
    ? await get(a, '/explore/posts/popular.json', { page, scale: a.range || 'day', ...(a.date ? { date: a.date } : {}) })
    : await get(a, '/posts.json', { page, limit, tags: tags(a) });
  if (rows === null) return limitError;
  if (!Array.isArray(rows)) throw Error('Invalid posts');
  const hasNext = rows.length >= limit;
  return {
    items: rows
      .filter(p => p?.id && (
        p.preview_file_url ||
        p.large_file_url ||
        p.file_url ||
        (Array.isArray(p.media_asset?.variants) && p.media_asset.variants.length > 0)
      ))
      .map(p => mapPost(p, a)),
    page,
    hasNext,
    hasNextPage: hasNext,
  };
}

const methods = {
  getNavigation: () => ({ items: navigation }),
  search: (a: Args) => list(a, false),
  popular: (a: Args) => list(a, true),
  async getDetail(a: Args) {
    const id = booruPostId(a.postId);
    const row = await get(a, '/posts/' + id + '.json', {});
    if (String(row?.id) !== id) throw Error('Unexpected post');
    return mapPost(row, a);
  },
  async autocomplete(a: Args) {
    const q = a.query?.trim();
    if (!q) return { items: [] };
    const rows = await get(a, '/autocomplete.json', { 'search[query]': q, 'search[type]': 'tag_query', limit: Math.min(30, a.limit || 20) });
    return {
      items: rows.map((e: Row) => ({ name: e.value || e.label, label: e.label || e.value, category: e.category, postCount: e.post_count })),
    };
  },
  buildWebLinks(a: Args) {
    const base = origin(a);
    const tag = (s: string) => base + '/posts?tags=' + encodeURIComponent(s);
    return {
      homeUrl: base,
      postUrl: a.postId ? base + '/posts/' + booruPostId(a.postId) : null,
      tagUrl: a.tag ? tag(a.tag) : null,
      artistUrl: a.artist ? tag(a.artist.replace(/^booru:[^:]+:/, '')) : null,
    };
  },
};

export = {
  getInfo(): SiteInfo & { functions: string[]; archetype: string } {
    const capabilities = Object.keys(methods);
    return {
      uuid: 'ptilo.site.aibooru',
      name: 'AIBooru',
      version: '1.0.0',
      iconUrl: '',
      describe: 'AIBooru Danbooru v2 site adapter',
      function: [],
      functions: capabilities,
      archetype: 'booru',
      ptilo: {
        apiVersion: 1,
        archetype: 'booru',
        contentTypes: ['illustration', 'video'],
        capabilities,
        navigation,
        sorts: ['date_desc', 'date_asc', 'score_desc', 'updated_desc', 'fav_desc', 'random'],
      },
    };
  },
  ...methods,
};
