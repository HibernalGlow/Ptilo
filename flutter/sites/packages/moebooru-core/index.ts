import type { SiteInfo, SiteNavigation } from '../ptilo-plugin-kit/index';
import { booruArtist, booruPage, booruPostId } from '../booru-core/index';

export interface MoebooruArgs {
  baseUrl: string;
  sourceId?: string;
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
}

export interface MoebooruConfig {
  uuid: string;
  name: string;
  sourceId: string;
  version: string;
  describe: string;
}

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
  date_asc: 'id',
  score_desc: 'score',
  popular_desc: 'score',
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

function origin(a: MoebooruArgs) {
  const base = String(a.baseUrl || '').trim().replace(/\/+$/, '');
  if (!/^https?:\/\/[^/?#@\s]+(?:\/[^?#]*)?$/i.test(base)) throw Error('Invalid baseUrl');
  return base;
}

function resolveMedia(base: string, raw: unknown): string {
  const url = String(raw ?? '').trim();
  if (!url) return '';
  if (/^https?:\/\//i.test(url)) return url;
  const root = base.split('/').slice(0, 3).join('/');
  if (url.startsWith('//')) return root.split(':')[0] + ':' + url;
  if (url.startsWith('/')) return root + url;
  return base + '/' + url;
}

function buildTags(a: MoebooruArgs): string {
  const parts = words(a.query);
  const order = sorts[a.sort || 'date_desc'];
  if (order && !parts.some(t => /^order:/i.test(t))) parts.push('order:' + order);
  const r = a.ratings?.length === 1 && ratingTokens[a.ratings[0]];
  if (r && !parts.some(t => /^-?rating:/i.test(t))) parts.push('rating:' + r);
  return parts.join(' ');
}

function formatPublished(raw: unknown): string {
  if (typeof raw === 'number' && Number.isFinite(raw) && raw > 0) {
    return new Date(raw * 1000).toISOString();
  }
  return String(raw ?? '');
}

export function createMoebooruSite(cfg: MoebooruConfig) {
  async function get(a: MoebooruArgs, path: string, params: Record<string, string | number>) {
    const headers: Record<string, string> = {
      Accept: 'application/json',
      'User-Agent': `Ptilo/${cfg.version} (+https://github.com/HibernalGlow/Ptilo)`,
    };
    if (a.cookie) headers.Cookie = String(a.cookie).trim();
    if (a.login && a.apiKey) {
      params.login = a.login;
      params.password_hash = a.apiKey;
    }
    const q = Object.entries(params)
      .filter(([, v]) => v !== '' && v !== undefined && v !== null)
      .map(([k, v]) => encodeURIComponent(k) + '=' + encodeURIComponent(String(v)))
      .join('&');
    const response = await fetch(origin(a) + path + (q ? '?' + q : ''), { method: 'GET', headers });
    const raw = await response.text();
    if (!response.ok) throw Error(`${cfg.name} HTTP ${response.status}`);
    let data: unknown;
    try {
      data = JSON.parse(raw);
    } catch {
      throw Error(`Invalid ${cfg.name} JSON`);
    }
    if (data && typeof data === 'object' && !Array.isArray(data) && (data as Row).success === false) {
      throw Error(`${cfg.name} rejected request`);
    }
    return data;
  }

  function mapPost(p: Row, a: MoebooruArgs) {
    const base = origin(a);
    const nativeId = booruPostId(p.id);
    const originalUrl = resolveMedia(base, p.file_url);
    const sampleUrl = resolveMedia(base, p.sample_url || p.jpeg_url);
    const previewUrl = resolveMedia(base, p.preview_url) || sampleUrl || originalUrl;
    const rating = ({ s: 'general', q: 'questionable', e: 'explicit' } as Row)[String(p.rating || '').toLowerCase()] || 'general';
    const ext = String(p.file_ext || '').toLowerCase();
    const isVideo = /^(mp4|webm|mov)$/i.test(ext) || /\.(mp4|webm|mov)(\?|$)/i.test(originalUrl);
    const tags = words(p.tags);
    const sourceId = (a.sourceId || cfg.sourceId).replace(/^booru\./i, '') || cfg.sourceId;
    return {
      id: nativeId,
      nativeId,
      sourceId,
      sourceDisplayName: cfg.name,
      title: '#' + nativeId,
      tags,
      authorName: '',
      authorNativeId: '',
      uploaderName: String(p.author || ''),
      sourceUrl: base + '/post/show/' + nativeId,
      originUrl: typeof p.source === 'string' && /^https?:\/\//i.test(p.source.trim()) ? p.source.trim() : '',
      originalUrl,
      previewUrl,
      sampleUrl,
      pageUrls: originalUrl && !isVideo ? [originalUrl] : [],
      primaryFileType: isVideo ? 'video' : 'image',
      rating,
      isR18: rating === 'explicit' || rating === 'questionable',
      publishedAt: formatPublished(p.created_at),
      width: Number(p.width || 0),
      height: Number(p.height || 0),
      score: p.score == null ? undefined : Number(p.score),
      md5: typeof p.md5 === 'string' ? p.md5 : '',
      fileSize: typeof p.file_size === 'number' && p.file_size >= 0 ? p.file_size : undefined,
      mediaHeaders: { Referer: base + '/' },
    };
  }

  const methods = {
    getNavigation: () => ({ items: navigation }),
    async search(a: MoebooruArgs) {
      const page = booruPage(a.page);
      const limit = Math.min(100, Math.max(1, Number(a.limit || 40)));
      const rows = await get(a, '/post.json', { page, limit, tags: buildTags(a) });
      if (!Array.isArray(rows)) throw Error(`Invalid ${cfg.name} posts`);
      const items = rows
        .filter((p: Row) => p?.id && (p.preview_url || p.sample_url || p.file_url))
        .map((p: Row) => mapPost(p, a));
      const hasNext = rows.length >= limit;
      return { items, page, hasNext, hasNextPage: hasNext, ...(hasNext ? { nextPage: page + 1 } : {}) };
    },
    async popular(a: MoebooruArgs) {
      const page = booruPage(a.page);
      if (page > 1) return { items: [], page, hasNext: false, hasNextPage: false };
      const range = a.range || 'day';
      if (!['day', 'week', 'month'].includes(range)) throw Error('Unsupported period');
      let rows: unknown;
      if (a.date && /^\d{4}-\d{2}-\d{2}$/.test(a.date.trim())) {
        const [year, month, day] = a.date.trim().split('-').map(Number);
        rows = await get(a, `/post/popular_by_${range}.json`, { year, month, day });
      } else {
        const period = range === 'day' ? '1d' : range === 'week' ? '1w' : '1m';
        rows = await get(a, '/post/popular_recent.json', { period });
      }
      if (!Array.isArray(rows)) throw Error(`Invalid ${cfg.name} popular posts`);
      const items = rows
        .filter((p: Row) => p?.id && (p.preview_url || p.sample_url || p.file_url))
        .map((p: Row) => mapPost(p, a));
      return { items, page, hasNext: false, hasNextPage: false };
    },
    async getDetail(a: MoebooruArgs) {
      const id = booruPostId(a.postId);
      const rows = await get(a, '/post.json', { tags: 'id:' + id, limit: 1 });
      if (!Array.isArray(rows)) throw Error(`Invalid ${cfg.name} detail`);
      const match = rows.find((p: Row) => String(p?.id) === id);
      if (!match) throw Error(`${cfg.name} post not found`);
      const item = mapPost(match, a);
      try {
        const v2 = await get(a, '/post.json', {
          tags: 'id:' + id,
          limit: 1,
          api_version: 2,
          include_tags: 1,
        });
        const tagMap =
          v2 && typeof v2 === 'object' && !Array.isArray(v2) ? (v2 as Row).tags : null;
        if (tagMap && typeof tagMap === 'object' && !Array.isArray(tagMap)) {
          const tagGroups: Record<string, string[]> = {};
          for (const [tag, rawKind] of Object.entries(tagMap)) {
            const cleanTag = String(tag).trim();
            if (!cleanTag) continue;
            const kind = String(rawKind ?? '').trim().toLowerCase();
            const key = kind === 'faults' || kind === 'style' ? 'meta' : (kind || 'general');
            const list = tagGroups[key] ?? (tagGroups[key] = []);
            if (!list.includes(cleanTag)) list.push(cleanTag);
          }
          const artist = booruArtist(
            (tagGroups.artist || []).filter(
              name => !/^(?:unknown_artist|artist_unknown)$/i.test(name),
            ),
          );
          if (Object.keys(tagGroups).length) {
            return {
              ...item,
              tagGroups,
              ...(artist ? { authorName: artist, authorNativeId: artist } : {}),
            };
          }
        }
      } catch {}
      return item;
    },
    async autocomplete(a: MoebooruArgs) {
      const q = String(a.query ?? '').trim();
      if (!q) return { items: [] };
      const limit = Math.min(30, Math.max(1, Number(a.limit || 20)));
      const rows = await get(a, '/tag.json', { name: q + '*', order: 'count', limit });
      if (!Array.isArray(rows)) throw Error(`Invalid ${cfg.name} tags`);
      return {
        items: rows
          .filter((t: Row) => typeof t?.name === 'string' && t.name)
          .slice(0, limit)
          .map((t: Row) => ({ name: t.name, label: t.name, category: t.type, postCount: t.count })),
      };
    },
    buildWebLinks(a: MoebooruArgs) {
      const base = origin(a);
      const tagUrl = (s: string) => base + '/post?tags=' + encodeURIComponent(s);
      return {
        homeUrl: base,
        postUrl: a.postId ? base + '/post/show/' + booruPostId(a.postId) : null,
        tagUrl: a.tag ? tagUrl(a.tag) : null,
        artistUrl: a.artist ? tagUrl(a.artist.replace(/^booru:[^:]+:/, '')) : null,
      };
    },
  };

  return {
    getInfo(): SiteInfo & { functions: string[]; archetype: string } {
      const capabilities = Object.keys(methods);
      return {
        uuid: cfg.uuid,
        name: cfg.name,
        version: cfg.version,
        iconUrl: '',
        describe: cfg.describe,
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
}
