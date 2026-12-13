import type { SiteInfo, SiteNavigation } from 'ptilo-plugin-kit';
import { booruPage, booruPostId } from '../packages/booru-core/index';

type Args = {
  baseUrl: string;
  cookie?: string;
  page?: number;
  query?: string;
  sort?: string;
  postId?: string;
  artist?: string;
  tag?: string;
};
type Row = Record<string, any>;

const navigation = [{
  id: 'home',
  views: [{ id: 'latest', method: 'search' }],
}] as const satisfies readonly SiteNavigation[];

function origin(a: Args) {
  const base = String(a.baseUrl || '').trim().replace(/\/+$/, '');
  if (!/^https?:\/\/[^/?#@\s]+(?:\/[^?#]*)?$/i.test(base)) throw Error('Invalid baseUrl');
  return base;
}

function apiOrigin(base: string) {
  if (base.endsWith('/api/v3')) return base;
  if (/^https?:\/\/(?:www\.)?anime-pictures\.net$/i.test(base)) {
    return base.replace(/^(https?:\/\/)(?:www\.)?/i, '$1api.') + '/api/v3';
  }
  return base + '/api/v3';
}

function webOrigin(base: string) {
  return base.replace(/\/api\/v3$/i, '').replace(/^(https?:\/\/)api\.anime-pictures\.net$/i, '$1anime-pictures.net');
}

function orderBy(sort?: string): string {
  switch ((sort || 'date_desc').trim().toLowerCase()) {
    case 'date_asc':
    case 'oldest':
      return 'date_r';
    case 'score_desc':
    case 'popular_desc':
      return 'rating';
    case 'views':
      return 'views';
    default:
      return '';
  }
}

function originalUrl(base: string, rawFileUrl: unknown): string {
  const fileUrl = String(rawFileUrl ?? '').trim();
  if (!fileUrl) return '';
  if (/^https?:\/\//i.test(fileUrl)) return fileUrl;
  const segments = fileUrl.replace(/^\/+/, '').split('/').filter(Boolean);
  if (!segments.length || segments.some(s => s === '.' || s === '..')) {
    throw Error('Invalid Anime-Pictures file_url');
  }
  const host = apiOrigin(base).replace(/\/api\/v3$/i, '');
  return host + '/pictures/download_image/' + segments.map(encodeURIComponent).join('/');
}

async function get(a: Args, path: string, params: Record<string, string | number>) {
  const headers: Record<string, string> = {
    Accept: 'application/json',
    'User-Agent': 'Ptilo/1.0.0 (+https://github.com/HibernalGlow/Ptilo)',
  };
  if (a.cookie) headers.Cookie = String(a.cookie).trim();
  const q = Object.entries(params)
    .filter(([, v]) => v !== '' && v !== undefined && v !== null)
    .map(([k, v]) => encodeURIComponent(k) + '=' + encodeURIComponent(String(v)))
    .join('&');
  const response = await fetch(apiOrigin(origin(a)) + path + (q ? '?' + q : ''), { method: 'GET', headers });
  const raw = await response.text();
  if (!response.ok) throw Error('Anime-Pictures HTTP ' + response.status);
  try {
    return JSON.parse(raw);
  } catch {
    throw Error('Invalid Anime-Pictures JSON');
  }
}

function mapPost(p: Row, a: Args) {
  const base = origin(a);
  const web = webOrigin(base);
  const nativeId = booruPostId(p.id);
  const md5 = String(p.md5 || '').trim();
  const validMd5 = /^[a-f0-9]{32}$/i.test(md5);
  const opreviewHost = /^https?:\/\/(?:www\.|api\.)?anime-pictures\.net$/i.test(web)
    ? 'https://opreviews.anime-pictures.net'
    : web;
  const previewUrl = validMd5 ? `${opreviewHost}/${md5.slice(0, 3)}/${md5}_cp.avif` : '';
  const sampleUrl = validMd5 ? `${opreviewHost}/${md5.slice(0, 3)}/${md5}_bp.avif` : '';
  const fileUrl = p.file_url ? originalUrl(base, p.file_url) : '';
  const tags = Array.isArray(p.tags)
    ? p.tags.map((item: Row) => String(item?.tag?.tag || item?.tag?.name || item?.name || '')).filter(Boolean)
    : [];
  const erotics = Number(p.erotics || 0);
  const rating = erotics === 0 ? 'general' : erotics === 1 ? 'sensitive' : erotics === 2 ? 'questionable' : 'explicit';
  const uploader = String(p.user?.name || p.user_name || '');
  return {
    id: nativeId,
    nativeId,
    sourceId: 'anime_pictures',
    sourceDisplayName: 'Anime-Pictures',
    title: tags.length ? tags.slice(0, 3).join(' ') : 'Anime-Pictures #' + nativeId,
    tags,
    authorName: '',
    authorNativeId: '',
    uploaderName: uploader,
    sourceUrl: web + '/posts/' + nativeId,
    originUrl: '',
    originalUrl: fileUrl,
    previewUrl: previewUrl || sampleUrl || fileUrl,
    sampleUrl,
    pageUrls: fileUrl ? [fileUrl] : [],
    primaryFileType: 'image',
    rating,
    isR18: rating === 'explicit' || rating === 'questionable',
    publishedAt: String(p.pubtime || ''),
    width: Number(p.width || 0),
    height: Number(p.height || 0),
    score: p.score == null ? undefined : Number(p.score),
    md5: validMd5 ? md5 : '',
    mediaHeaders: { Referer: web + '/' },
  };
}

const methods = {
  getNavigation: () => ({ items: navigation }),
  async search(a: Args) {
    const page = booruPage(a.page);
    const params: Record<string, string | number> = {
      page: page - 1,
      lang: 'en',
      ldate: 0,
    };
    const q = String(a.query ?? '').trim();
    if (q) params.search_tag = q;
    const ob = orderBy(a.sort);
    if (ob) params.order_by = ob;
    const raw = await get(a, '/posts', params);
    const rows = Array.isArray(raw?.posts) ? raw.posts : null;
    if (!rows) throw Error('Invalid Anime-Pictures posts');
    const items = rows.filter((p: Row) => p?.id).map((p: Row) => mapPost(p, a));
    const maxPages = Number(raw?.max_pages ?? raw?.pages ?? 0);
    const hasNext = items.length > 0 && (!maxPages || page < maxPages);
    return { items, page, hasNext, hasNextPage: hasNext, ...(hasNext ? { nextPage: page + 1 } : {}) };
  },
  async getDetail(a: Args) {
    const id = booruPostId(a.postId);
    const raw = await get(a, '/posts/' + id, {});
    const post: Row = { ...(raw?.post ?? raw) };
    for (const k of ['file_url', 'tags', 'user', 'user_name']) {
      if (raw?.[k] !== undefined && post[k] === undefined) post[k] = raw[k];
    }
    if (String(post?.id) !== id) throw Error('Unexpected Anime-Pictures post');
    return mapPost(post, a);
  },
  buildWebLinks(a: Args) {
    const web = webOrigin(origin(a));
    const searchUrl = (s: string) => web + '/posts?search_tag=' + encodeURIComponent(s);
    return {
      homeUrl: web,
      postUrl: a.postId ? web + '/posts/' + booruPostId(a.postId) : null,
      tagUrl: a.tag ? searchUrl(a.tag) : null,
      artistUrl: a.artist ? searchUrl(a.artist.replace(/^booru:[^:]+:/, '')) : null,
    };
  },
};

export = {
  getInfo(): SiteInfo & { functions: string[]; archetype: string } {
    const capabilities = Object.keys(methods);
    return {
      uuid: 'ptilo.site.anime_pictures',
      name: 'Anime-Pictures',
      version: '1.0.0',
      iconUrl: '',
      describe: 'Anime-Pictures API v3 site adapter',
      function: [],
      functions: capabilities,
      archetype: 'booru',
      ptilo: {
        apiVersion: 1,
        archetype: 'booru',
        contentTypes: ['illustration'],
        capabilities,
        navigation,
        sorts: ['date_desc', 'date_asc', 'score_desc'],
      },
    };
  },
  ...methods,
};
