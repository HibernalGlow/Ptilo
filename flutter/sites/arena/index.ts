import type { SiteInfo, SiteNavigation } from 'ptilo-plugin-kit';
import { booruPage } from '../packages/booru-core/index';
import { buildQuery, dedup, inferFileType, origin, words } from '../packages/longtail-core/index';

type Args = {
  baseUrl: string;
  apiKey?: string;
  cookie?: string;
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

function normTag(raw: string, dash: boolean): string {
  const s = raw.trim().toLowerCase().replace(/\s+/g, '_');
  return dash ? s.replace(/-/g, '_') : s;
}

function webOrigin(apiBase: string): string {
  return apiBase.replace(/\/v2$/i, '').replace(/^(https?:\/\/)api\./i, '$1www.');
}

async function getJson(a: Args, path: string, params: Record<string, string | number>) {
  const headers: Record<string, string> = {
    Accept: 'application/json',
    'User-Agent': 'Ptilo/1.0.0 (+https://github.com/HibernalGlow/Ptilo)',
  };
  if (a.apiKey) headers.Authorization = 'Bearer ' + String(a.apiKey).trim();
  if (a.cookie) headers.Cookie = String(a.cookie).trim();
  const qs = buildQuery(params);
  const res = await fetch(origin(a.baseUrl) + path + (qs ? '?' + qs : ''), { method: 'GET', headers });
  if (res.status === 404) return null;
  const raw = await res.text();
  if (!res.ok) throw Error('Are.na HTTP ' + res.status);
  try {
    return JSON.parse(raw);
  } catch {
    throw Error('Invalid Are.na JSON');
  }
}

function mapBlock(b: Row, webBase: string, channelTitle?: string, channelSlug?: string) {
  const nativeId = String(b?.id ?? '').trim();
  const img = b?.image;
  if (!nativeId || !img || typeof img !== 'object') return null;
  const originalUrl = String(img.original?.url || img.display?.url || img.thumb?.url || '').trim();
  const previewUrl = String(img.display?.url || img.thumb?.url || img.original?.url || '').trim();
  if (!originalUrl && !previewUrl) return null;
  const username = String(b.user?.username || '').trim();
  const tags = dedup([
    'are.na',
    ...(channelTitle ? [normTag(channelTitle, false)] : []),
    ...(channelSlug ? [normTag(channelSlug, true)] : []),
    ...(username ? [normTag(username, false)] : []),
  ]);
  const title = String(b.title || b.description || channelTitle || '').trim() || 'Are.na #' + nativeId;
  const primaryFileType = inferFileType(originalUrl);
  return {
    id: nativeId,
    nativeId,
    sourceId: 'arena',
    sourceDisplayName: 'Are.na',
    title,
    caption: String(b.description || ''),
    description: String(b.description || ''),
    tags,
    authorName: String(b.user?.full_name || username),
    authorNativeId: username,
    sourceUrl: `${webBase}/block/${nativeId}`,
    originUrl: typeof b.source?.url === 'string' && /^https?:\/\//i.test(b.source.url.trim()) ? b.source.url.trim() : '',
    originalUrl,
    previewUrl,
    sampleUrl: previewUrl,
    pageUrls: primaryFileType !== 'video' ? [originalUrl] : [],
    primaryFileType,
    rating: 'general',
    isR18: false,
    publishedAt: String(b.created_at || ''),
    width: Number(img.original?.width || img.display?.width || 0),
    height: Number(img.original?.height || img.display?.height || 0),
    score: Number(b.comment_count || 0),
    mediaHeaders: { Referer: webBase + '/' },
  };
}

const methods = {
  getNavigation: () => ({ items: navigation }),
  async search(a: Args) {
    const base = origin(a.baseUrl);
    const webBase = webOrigin(base);
    const page = booruPage(a.page);
    const per = Math.min(20, Math.max(1, Number(a.limit || 15)));
    const q = words(a.query).join(' ') || 'moodboard';
    const data = await getJson(a, '/search', { q, page, per });
    const channels = Array.isArray(data?.channels) ? data.channels.slice(0, 4) : [];
    const seen = new Set<string>();
    const items: Record<string, any>[] = [];
    for (const ch of channels) {
      const cid = String(ch?.id ?? '').trim();
      if (!cid) continue;
      let contents: any;
      try {
        contents = await getJson(a, `/channels/${encodeURIComponent(cid)}/contents`, { per: 15, page });
      } catch {
        continue;
      }
      const blocks = Array.isArray(contents?.contents) ? contents.contents : [];
      for (const b of blocks) {
        if (b?.class !== 'Image' && b?.class !== 'Link') continue;
        const mapped = mapBlock(b, webBase, ch.title, ch.slug);
        if (mapped && !seen.has(mapped.nativeId)) {
          seen.add(mapped.nativeId);
          items.push(mapped);
        }
      }
    }
    const hasNext = items.length > 0;
    return { items, page, hasNext, hasNextPage: hasNext, ...(hasNext ? { nextPage: page + 1 } : {}) };
  },
  async getDetail(a: Args) {
    const base = origin(a.baseUrl);
    const webBase = webOrigin(base);
    const id = String(a.postId ?? '').trim();
    if (!id) throw Error('Invalid post ID');
    const data = await getJson(a, '/blocks/' + encodeURIComponent(id), {});
    const item = data ? mapBlock(data, webBase) : null;
    if (!item) throw Error('Are.na block not found');
    return item;
  },
  buildWebLinks(a: Args) {
    const webBase = webOrigin(origin(a.baseUrl));
    return {
      homeUrl: webBase,
      postUrl: a.postId ? `${webBase}/block/${encodeURIComponent(String(a.postId).trim())}` : null,
      tagUrl: a.tag ? `${webBase}/search/${encodeURIComponent(a.tag)}` : null,
      artistUrl: null,
    };
  },
};

export = {
  getInfo(): SiteInfo & { functions: string[]; archetype: string } {
    const capabilities = Object.keys(methods);
    return {
      uuid: 'ptilo.site.arena',
      name: 'Are.na',
      version: '1.0.0',
      iconUrl: '',
      describe: 'Are.na REST v2 channel/block site adapter',
      function: [],
      functions: capabilities,
      archetype: 'booru',
      ptilo: {
        apiVersion: 1,
        archetype: 'booru',
        contentTypes: ['illustration', 'gallery'],
        capabilities,
        navigation,
        sorts: ['date_desc'],
      },
    };
  },
  ...methods,
};
