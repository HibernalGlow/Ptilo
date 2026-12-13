import type { SiteInfo, SiteNavigation } from 'ptilo-plugin-kit';
import { booruPage, booruPostId } from '../packages/booru-core/index';
import { buildQuery, origin, resolveUrl, words } from '../packages/longtail-core/index';

type Args = {
  baseUrl: string;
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
  date_desc: 'id',
  popular_desc: 'fav',
  favorites: 'fav',
  score: 'fav',
  score_desc: 'fav',
  random: 'random',
};

async function getJson(a: Args, url: string) {
  const headers: Record<string, string> = {
    Accept: 'application/json',
    'User-Agent': 'Ptilo/1.0.0 (+https://github.com/HibernalGlow/Ptilo)',
  };
  if (a.cookie) headers.Cookie = String(a.cookie).trim();
  const res = await fetch(url, { method: 'GET', headers });
  const raw = await res.text();
  if (!res.ok) throw Error('Zerochan HTTP ' + res.status);
  try {
    return JSON.parse(raw);
  } catch {
    throw Error('Invalid Zerochan JSON');
  }
}

function mapPost(p: Row, base: string) {
  const nativeId = booruPostId(p.id);
  const tags = Array.isArray(p.tags) ? p.tags.map(String).filter(Boolean) : [];
  const primaryTag = String(p.tag || p.primary || '').trim();
  const originalUrl = resolveUrl(base, p.full || p.large || '');
  const sampleUrl = resolveUrl(base, p.large || p.medium || '');
  const previewUrl = resolveUrl(base, p.thumbnail || p.medium || p.large || p.full || '');
  const fav = Number(p.fav || 0);
  const title = primaryTag || (tags.length ? tags.slice(0, 3).join(' ') : 'Zerochan #' + nativeId);
  const originUrl = typeof p.source === 'string' && /^https?:\/\//i.test(p.source.trim()) ? p.source.trim() : '';
  return {
    id: nativeId,
    nativeId,
    sourceId: 'zerochan',
    sourceDisplayName: 'Zerochan',
    title,
    tags,
    authorName: '',
    authorNativeId: '',
    sourceUrl: base + '/' + nativeId,
    originUrl,
    originalUrl,
    previewUrl,
    sampleUrl,
    pageUrls: originalUrl ? [originalUrl] : [],
    primaryFileType: 'image',
    rating: 'general',
    isR18: false,
    width: Number(p.width || 0),
    height: Number(p.height || 0),
    score: fav,
    totalBookmarks: fav,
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
    const q = words(a.query).join(',');
    const s = sorts[String(a.sort || 'date_desc').toLowerCase()] || 'id';
    const qs = buildQuery({ p: page, l: limit, s });
    const url = q
      ? `${base}/${encodeURIComponent(q)}?json&${qs}`
      : `${base}/?json&${qs}`;
    const data = await getJson(a, url);
    const rows = Array.isArray(data?.items) ? data.items : [];
    const items = rows
      .filter((p: Row) => p?.id && (p.thumbnail || p.medium || p.large || p.full))
      .map((p: Row) => mapPost(p, base));
    const hasNext = rows.length >= limit;
    return { items, page, hasNext, hasNextPage: hasNext, ...(hasNext ? { nextPage: page + 1 } : {}) };
  },
  async popular(a: Args) {
    return methods.search({ ...a, sort: 'popular_desc' });
  },
  async getDetail(a: Args) {
    const base = origin(a.baseUrl);
    const id = booruPostId(a.postId);
    const data = await getJson(a, `${base}/${id}?json`);
    if (!data || String(data.id) !== id) throw Error('Zerochan post not found');
    return mapPost(data, base);
  },
  buildWebLinks(a: Args) {
    const base = origin(a.baseUrl);
    return {
      homeUrl: base,
      postUrl: a.postId ? base + '/' + booruPostId(a.postId) : null,
      tagUrl: a.tag ? base + '/' + encodeURIComponent(a.tag) : null,
      artistUrl: a.artist ? base + '/' + encodeURIComponent(a.artist) : null,
    };
  },
};

export = {
  getInfo(): SiteInfo & { functions: string[]; archetype: string } {
    const capabilities = Object.keys(methods);
    return {
      uuid: 'ptilo.site.zerochan',
      name: 'Zerochan',
      version: '1.0.0',
      iconUrl: '',
      describe: 'Zerochan JSON site adapter',
      function: [],
      functions: capabilities,
      archetype: 'booru',
      ptilo: {
        apiVersion: 1,
        archetype: 'booru',
        contentTypes: ['illustration'],
        capabilities,
        navigation,
        sorts: ['date_desc', 'popular_desc', 'random'],
      },
    };
  },
  ...methods,
};
