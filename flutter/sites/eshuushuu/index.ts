import type { SiteInfo, SiteNavigation } from 'ptilo-plugin-kit';
import { booruPage, booruPostId } from '../packages/booru-core/index';
import { buildQuery, inferFileType, origin, resolveUrl, words } from '../packages/longtail-core/index';

type Args = {
  baseUrl: string;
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
  if (!res.ok) throw Error('E-Shuushuu HTTP ' + res.status);
  try {
    return JSON.parse(raw);
  } catch {
    throw Error('Invalid E-Shuushuu JSON');
  }
}

function mapPost(p: Row, base: string) {
  const nativeId = booruPostId(p.image_id);
  const originalUrl = resolveUrl(base, p.url || p.large_url || '');
  const previewUrl = resolveUrl(base, p.thumbnail_url || p.medium_url || '') || originalUrl;
  const tags = Array.isArray(p.tags)
    ? p.tags.map((t: Row) => String(t?.title || '').trim()).filter(Boolean)
    : [];
  const caption = String(p.caption || '').trim();
  const title = caption || String(p.original_filename || p.filename || '') || 'e-shuushuu #' + nativeId;
  const favorites = Number(p.favorites || 0);
  const primaryFileType = inferFileType(originalUrl || previewUrl);
  return {
    id: nativeId,
    nativeId,
    sourceId: 'eshuushuu',
    sourceDisplayName: 'E-Shuushuu',
    title,
    caption,
    description: caption,
    tags,
    authorName: '',
    authorNativeId: '',
    uploaderName: String(p.user?.username || ''),
    sourceUrl: `${base}/image/${nativeId}/`,
    originalUrl,
    previewUrl,
    sampleUrl: resolveUrl(base, p.medium_url || '') || originalUrl,
    pageUrls: originalUrl && primaryFileType !== 'video' ? [originalUrl] : [],
    primaryFileType,
    rating: 'general',
    isR18: false,
    publishedAt: String(p.date_added || ''),
    width: Number(p.width || 0),
    height: Number(p.height || 0),
    score: favorites,
    totalBookmarks: favorites,
    md5: typeof p.md5_hash === 'string' ? p.md5_hash : '',
    mediaHeaders: { Referer: base + '/' },
  };
}

const methods = {
  getNavigation: () => ({ items: navigation }),
  async search(a: Args) {
    const base = origin(a.baseUrl);
    const page = booruPage(a.page);
    const limit = Math.min(50, Math.max(1, Number(a.limit || 25)));
    const tagIds: string[] = [];
    for (const token of words(a.query)) {
      if (/^\d+$/.test(token)) {
        tagIds.push(token);
        continue;
      }
      try {
        const res = await getJson(a, '/api/v1/tags/', { search: token, limit: 1 });
        const list = Array.isArray(res?.tags) ? res.tags : (Array.isArray(res) ? res : []);
        const tid = list[0]?.tag_id ?? list[0]?.id;
        if (tid != null) tagIds.push(String(tid));
      } catch {
        // Ignore unresolved tag lookup
      }
    }
    const params: Record<string, string | number> = { per_page: limit };
    if (page > 1) params.page = page;
    if (tagIds.length) params.tags = tagIds.join('+');
    const data = await getJson(a, '/api/v1/images', params);
    const rows = Array.isArray(data?.images) ? data.images : [];
    const items = rows.filter((p: Row) => p?.image_id).map((p: Row) => mapPost(p, base));
    const hasNext = items.length >= limit;
    return { items, page, hasNext, hasNextPage: hasNext, ...(hasNext ? { nextPage: page + 1 } : {}) };
  },
  async getDetail(a: Args) {
    const base = origin(a.baseUrl);
    const id = booruPostId(a.postId);
    const data = await getJson(a, '/api/v1/images/' + id, {});
    if (String(data?.image_id) !== id) throw Error('E-Shuushuu image not found');
    return mapPost(data, base);
  },
  async autocomplete(a: Args) {
    const q = String(a.query ?? '').trim();
    if (!q) return { items: [] };
    const limit = Math.min(30, Math.max(1, Number(a.limit || 20)));
    const data = await getJson(a, '/api/v1/tags/', { search: q, limit });
    const rows = Array.isArray(data?.tags) ? data.tags : (Array.isArray(data) ? data : []);
    return {
      items: rows
        .map((t: Row) => ({
          name: String(t?.title || t?.name || '').trim(),
          label: String(t?.title || t?.name || '').trim(),
          category: 'general',
          postCount: Number(t?.usage_count || 0),
        }))
        .filter((x: Row) => x.name)
        .slice(0, limit),
    };
  },
  buildWebLinks(a: Args) {
    const base = origin(a.baseUrl);
    return {
      homeUrl: base,
      postUrl: a.postId ? `${base}/image/${booruPostId(a.postId)}/` : null,
      tagUrl: a.tag ? `${base}/tags/?search=${encodeURIComponent(a.tag)}` : null,
      artistUrl: a.artist ? `${base}/tags/?search=${encodeURIComponent(a.artist)}` : null,
    };
  },
};

export = {
  getInfo(): SiteInfo & { functions: string[]; archetype: string } {
    const capabilities = Object.keys(methods);
    return {
      uuid: 'ptilo.site.eshuushuu',
      name: 'E-Shuushuu',
      version: '1.0.0',
      iconUrl: '',
      describe: 'E-Shuushuu JSON API v1 site adapter',
      function: [],
      functions: capabilities,
      archetype: 'booru',
      ptilo: {
        apiVersion: 1,
        archetype: 'booru',
        contentTypes: ['illustration'],
        capabilities,
        navigation,
        sorts: ['date_desc'],
      },
    };
  },
  ...methods,
};
