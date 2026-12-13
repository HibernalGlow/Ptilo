import type { SiteInfo, SiteNavigation } from 'ptilo-plugin-kit';
import { booruPage, booruPostId } from '../packages/booru-core/index';
import { buildQuery, dedup, origin, words } from '../packages/longtail-core/index';

type Args = {
  baseUrl: string;
  apiKey?: string;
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
  const headers: Record<string, string> = {
    Accept: 'application/json',
    'User-Agent': 'Ptilo/1.0.0 (+https://github.com/HibernalGlow/Ptilo)',
  };
  if (a.apiKey) headers['Hydrus-Client-API-Access-Key'] = String(a.apiKey).trim();
  const qs = buildQuery(params);
  const res = await fetch(origin(a.baseUrl) + path + (qs ? '?' + qs : ''), { method: 'GET', headers });
  const raw = await res.text();
  if (!res.ok) throw Error('Hydrus HTTP ' + res.status);
  try {
    return JSON.parse(raw);
  } catch {
    throw Error('Invalid Hydrus JSON');
  }
}

function mapFile(p: Row, base: string, apiKey: string) {
  const nativeId = booruPostId(p.file_id);
  const previewUrl = `${base}/get_files/thumbnail?file_id=${nativeId}`;
  const originalUrl = `${base}/get_files/file?file_id=${nativeId}`;
  const rawTags: string[] = [];
  if (p.tags && typeof p.tags === 'object') {
    for (const svc of Object.values(p.tags as Record<string, any>)) {
      const list = svc?.display_tags?.['0'] ?? svc?.storage_tags?.['0'];
      if (Array.isArray(list)) {
        for (const t of list) if (typeof t === 'string') rawTags.push(t);
      }
    }
  }
  const tags = dedup(rawTags);
  const mime = String(p.mime || '').toLowerCase();
  const primaryFileType = mime.startsWith('video/') ? 'video' : (mime === 'image/gif' ? 'gif' : 'image');
  const mediaHeaders: Record<string, string> = {};
  if (apiKey) mediaHeaders['Hydrus-Client-API-Access-Key'] = apiKey;
  return {
    id: nativeId,
    nativeId,
    sourceId: 'hydrus',
    sourceDisplayName: 'Hydrus',
    title: tags.length ? tags.slice(0, 3).join(' ') : 'Hydrus #' + nativeId,
    tags,
    authorName: '',
    authorNativeId: '',
    sourceUrl: originalUrl,
    originalUrl,
    previewUrl,
    sampleUrl: originalUrl,
    pageUrls: primaryFileType !== 'video' ? [originalUrl] : [],
    primaryFileType,
    rating: 'general',
    isR18: false,
    width: Number(p.width || 0),
    height: Number(p.height || 0),
    md5: typeof p.hash === 'string' ? p.hash : '',
    mediaHeaders,
  };
}

const methods = {
  getNavigation: () => ({ items: navigation }),
  async search(a: Args) {
    const base = origin(a.baseUrl);
    const page = booruPage(a.page);
    const limit = Math.min(100, Math.max(1, Number(a.limit || 40)));
    const tagList = words(a.query);
    const searchData = await getJson(a, '/get_files/search_files', { tags: JSON.stringify(tagList) });
    const allIds = Array.isArray(searchData?.file_ids) ? searchData.file_ids.map(Number).filter(Number.isFinite) : [];
    const start = (page - 1) * limit;
    const slice = allIds.slice(start, start + limit);
    if (!slice.length) {
      return { items: [], page, total: allIds.length, hasNext: false, hasNextPage: false };
    }
    const metaData = await getJson(a, '/get_files/file_metadata', { file_ids: JSON.stringify(slice) });
    const rows = Array.isArray(metaData?.metadata) ? metaData.metadata : [];
    const key = String(a.apiKey || '').trim();
    const items = rows.filter((r: Row) => r?.file_id != null).map((r: Row) => mapFile(r, base, key));
    const hasNext = start + slice.length < allIds.length;
    return { items, page, total: allIds.length, hasNext, hasNextPage: hasNext, ...(hasNext ? { nextPage: page + 1 } : {}) };
  },
  async getDetail(a: Args) {
    const base = origin(a.baseUrl);
    const id = booruPostId(a.postId);
    const metaData = await getJson(a, '/get_files/file_metadata', { file_ids: `[${id}]` });
    const first = Array.isArray(metaData?.metadata) ? metaData.metadata[0] : null;
    if (!first || String(first.file_id) !== id) throw Error('Hydrus file not found');
    return mapFile(first, base, String(a.apiKey || '').trim());
  },
  buildWebLinks(a: Args) {
    const base = origin(a.baseUrl);
    return {
      homeUrl: base,
      postUrl: a.postId ? `${base}/get_files/file?file_id=${booruPostId(a.postId)}` : null,
      tagUrl: a.tag ? `${base}/get_files/search_files?tags=${encodeURIComponent(JSON.stringify([a.tag]))}` : null,
      artistUrl: null,
    };
  },
};

export = {
  getInfo(): SiteInfo & { functions: string[]; archetype: string } {
    const capabilities = Object.keys(methods);
    return {
      uuid: 'ptilo.site.hydrus',
      name: 'Hydrus',
      version: '1.0.0',
      iconUrl: '',
      describe: 'Hydrus Network local Client API site adapter',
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
