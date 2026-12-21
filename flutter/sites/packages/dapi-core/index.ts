import type { SiteInfo, SiteNavigation } from '../ptilo-plugin-kit/index';
import { booruArtist, booruPage, booruPostId } from '../booru-core/index';

export interface DapiArgs {
  baseUrl: string;
  sourceId?: string;
  userId?: string;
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
}

export interface DapiConfig {
  uuid: string;
  name: string;
  sourceId: string;
  version: string;
  describe: string;
  safeRatingToken?: 'safe' | 'general';
  supportsAutocomplete?: boolean;
  autocompletePath?: string;
}

type Row = Record<string, any>;

const navigation = [{
  id: 'home',
  views: [{ id: 'latest', method: 'search' }],
}] as const satisfies readonly SiteNavigation[];

const words = (value: unknown) => String(value ?? '').trim().split(/\s+/).filter(Boolean);

function origin(a: DapiArgs) {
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

function reconstructPaths(p: Row): { file: string; preview: string } | null {
  const dir = String(p.directory ?? '').trim();
  const image = String(p.image ?? '').trim();
  if (!dir || !/^\d+$/.test(dir) || !image || /[/\\?#]/.test(image)) return null;
  const dot = image.lastIndexOf('.');
  if (dot <= 0) return null;
  const stem = image.slice(0, dot);
  return {
    file: `images/${dir}/${image}`,
    preview: `thumbnails/${dir}/thumbnail_${stem}.jpg`,
  };
}

function extractRows(data: unknown): { rows: Row[]; total?: number } {
  if (Array.isArray(data)) return { rows: data };
  if (!data || typeof data !== 'object') return { rows: [] };
  const obj = data as Row;
  if (obj.success === false || (obj.error && obj.error !== false)) {
    throw Error('DAPI rejected request');
  }
  const attrCount = Number(obj['@attributes']?.count ?? obj.posts?.['@attributes']?.count);
  const total = Number.isSafeInteger(attrCount) && attrCount >= 0 ? attrCount : undefined;
  const raw = obj.post ?? obj.posts?.post;
  if (Array.isArray(raw)) return { rows: raw, total };
  if (raw && typeof raw === 'object') return { rows: [raw], total };
  return { rows: [], total };
}

function normalizeRating(raw: unknown): string {
  const r = String(raw ?? '').trim().toLowerCase();
  if (r === 'g' || r === 's' || r === 'safe' || r === 'general') return 'general';
  if (r === 'sensitive') return 'sensitive';
  if (r === 'q' || r === 'questionable') return 'questionable';
  if (r === 'e' || r === 'explicit') return 'explicit';
  return 'general';
}

function decodeHtml(value: string): string {
  return value
    .replace(/&amp;/g, '&')
    .replace(/&quot;/g, '"')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&#(\d+);/g, (_, d) => String.fromCodePoint(Number(d)));
}

function extractHtmlTagGroups(html: string): Record<string, string[]> {
  const groups: Record<string, string[]> = Object.create(null);
  for (const row of html.matchAll(
    /<li\b[^>]*class=["'][^"']*\btag-type-([\w-]+)\b[^"']*["'][^>]*>([\s\S]*?)<\/li>/gi,
  )) {
    const kind = row[1].toLowerCase();
    const key = kind === 'metadata' ? 'meta' : kind;
    for (const anchor of row[2].matchAll(/<a\b([^>]*)>([\s\S]*?)<\/a>/gi)) {
      const href = decodeHtml(
        anchor[1].match(/\bhref=["']([^"']*)["']/i)?.[1] || '',
      );
      if (!/[?&]page=post&/i.test(href) || !/[?&]tags=/i.test(href)) continue;
      const tag = decodeHtml(anchor[2].replace(/<[^>]*>/g, ''))
        .trim()
        .replace(/\s+/g, '_');
      if (!tag || tag === '+' || tag === '-' || tag === '?') continue;
      const list = groups[key] ?? (groups[key] = []);
      if (!list.includes(tag)) list.push(tag);
    }
  }
  return groups;
}

export function createDapiSite(cfg: DapiConfig) {
  const safeToken = cfg.safeRatingToken ?? 'safe';

  function buildTags(a: DapiArgs): string {
    const parts = words(a.query);
    if (!parts.some(t => /^sort:/i.test(t))) {
      const s = a.sort || 'date_desc';
      if (['score', 'score_desc', 'popular', 'popular_desc'].includes(s)) parts.push('sort:score:desc');
      else if (s === 'date_asc') parts.push('sort:id:asc');
      else if (s === 'updated_desc') parts.push('sort:updated:desc');
    }
    if (a.ratings?.length === 1 && !parts.some(t => /^-?rating:/i.test(t))) {
      const r = a.ratings[0].toLowerCase();
      if (r === 'safe' || r === 'general') parts.push('rating:' + safeToken);
      else if (r === 'questionable' || r === 'explicit') parts.push('rating:' + r);
    }
    return parts.join(' ');
  }

  async function getJson(a: DapiArgs, path: string, params: Record<string, string | number>) {
    const headers: Record<string, string> = {
      Accept: 'application/json',
      'User-Agent': `Ptilo/${cfg.version} (+https://github.com/HibernalGlow/Ptilo)`,
    };
    if (a.cookie) headers.Cookie = String(a.cookie).trim();
    if (a.userId && a.apiKey) {
      params.user_id = a.userId;
      params.api_key = a.apiKey;
    }
    const q = Object.entries(params)
      .filter(([, v]) => v !== '' && v !== undefined && v !== null)
      .map(([k, v]) => encodeURIComponent(k) + '=' + encodeURIComponent(String(v)))
      .join('&');
    const response = await fetch(origin(a) + path + (q ? '?' + q : ''), { method: 'GET', headers });
    if (!response.ok) throw Error(`${cfg.name} HTTP ${response.status}`);
    const raw = (await response.text()).trim();
    if (!raw) return [];
    try {
      return JSON.parse(raw);
    } catch {
      throw Error(`Invalid ${cfg.name} JSON`);
    }
  }

  function mapPost(p: Row, a: DapiArgs) {
    const base = origin(a);
    const nativeId = booruPostId(p.id);
    const fallback = !p.file_url ? reconstructPaths(p) : null;
    const originalUrl = resolveMedia(base, p.file_url || fallback?.file || '');
    const sampleUrl = resolveMedia(base, p.sample_url || '');
    const previewUrl = resolveMedia(base, p.preview_url || fallback?.preview || '') || sampleUrl || originalUrl;
    const isVideo = /\.(mp4|webm|mov)(\?|$)/i.test(originalUrl);
    const rating = normalizeRating(p.rating);
    const sourceId = (a.sourceId || cfg.sourceId).replace(/^booru\./i, '') || cfg.sourceId;
    return {
      id: nativeId,
      nativeId,
      sourceId,
      sourceDisplayName: cfg.name,
      title: '#' + nativeId,
      tags: Array.isArray(p.tags) ? p.tags.map(String).filter(Boolean) : words(p.tags),
      authorName: '',
      authorNativeId: '',
      uploaderName: String(p.owner || ''),
      sourceUrl: base + '/index.php?page=post&s=view&id=' + nativeId,
      originUrl: typeof p.source === 'string' && /^https?:\/\//i.test(p.source.trim()) ? p.source.trim() : '',
      originalUrl,
      previewUrl: isVideo && previewUrl === originalUrl ? '' : previewUrl,
      sampleUrl,
      pageUrls: originalUrl && !isVideo ? [originalUrl] : [],
      primaryFileType: isVideo ? 'video' : 'image',
      rating,
      isR18: rating === 'explicit' || rating === 'questionable',
      publishedAt: String(p.created_at || p.change || ''),
      width: Number(p.width || 0),
      height: Number(p.height || 0),
      score: p.score == null ? undefined : Number(p.score),
      md5: typeof p.md5 === 'string' ? p.md5 : (typeof p.hash === 'string' ? p.hash : ''),
      mediaHeaders: { Referer: base + '/' },
    };
  }

  const baseMethods: Record<string, any> = {
    getNavigation: () => ({ items: navigation }),
    async search(a: DapiArgs) {
      const page = booruPage(a.page);
      const limit = Math.min(100, Math.max(1, Number(a.limit || 40)));
      const data = await getJson(a, '/index.php', {
        page: 'dapi',
        s: 'post',
        q: 'index',
        json: 1,
        limit,
        pid: page - 1,
        tags: buildTags(a),
      });
      const { rows, total } = extractRows(data);
      const items = rows.filter(p => p?.id).map(p => mapPost(p, a));
      const hasNext = total != null ? page * limit < total : rows.length >= limit;
      return { items, page, hasNext, hasNextPage: hasNext, ...(hasNext ? { nextPage: page + 1 } : {}) };
    },
    async getDetail(a: DapiArgs) {
      const id = booruPostId(a.postId);
      const data = await getJson(a, '/index.php', {
        page: 'dapi',
        s: 'post',
        q: 'index',
        json: 1,
        id,
      });
      const { rows } = extractRows(data);
      const match = rows.find(p => String(p?.id) === id);
      if (!match) throw Error(`${cfg.name} post not found`);
      const item = mapPost(match, a);
      try {
        const headers: Record<string, string> = {
          Accept: 'text/html',
          'User-Agent': `Ptilo/${cfg.version} (+https://github.com/HibernalGlow/Ptilo)`,
        };
        if (a.cookie) headers.Cookie = String(a.cookie).trim();
        const htmlResp = await fetch(
          origin(a) + '/index.php?page=post&s=view&id=' + id,
          { method: 'GET', headers },
        );
        if (htmlResp.ok) {
          const html = await htmlResp.text();
          const tagGroups = extractHtmlTagGroups(html);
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
    buildWebLinks(a: DapiArgs) {
      const base = origin(a);
      const listUrl = (s: string) => base + '/index.php?page=post&s=list&tags=' + encodeURIComponent(s);
      return {
        homeUrl: base,
        postUrl: a.postId ? base + '/index.php?page=post&s=view&id=' + booruPostId(a.postId) : null,
        tagUrl: a.tag ? listUrl(a.tag) : null,
        artistUrl: a.artist ? listUrl(a.artist.replace(/^booru:[^:]+:/, '')) : null,
      };
    },
  };

  if (cfg.supportsAutocomplete) {
    const acPath = cfg.autocompletePath ?? '/autocomplete.php';
    baseMethods.autocomplete = async function autocomplete(a: DapiArgs) {
      const q = String(a.query ?? '').trim();
      if (!q) return { items: [] };
      const limit = Math.min(30, Math.max(1, Number(a.limit || 20)));
      const data = await getJson(a, acPath, { q });
      if (!Array.isArray(data)) throw Error(`Invalid ${cfg.name} suggestions`);
      return {
        items: data
          .filter((e: Row) => typeof (e?.value || e?.label) === 'string' && (e.value || e.label))
          .slice(0, limit)
          .map((e: Row) => ({ name: String(e.value || e.label), label: String(e.label || e.value) })),
      };
    };
  }

  return {
    getInfo(): SiteInfo & { functions: string[]; archetype: string } {
      const capabilities = Object.keys(baseMethods);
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
          contentTypes: ['illustration', 'video'],
          capabilities,
          navigation,
          sorts: ['date_desc', 'date_asc', 'score_desc', 'updated_desc'],
        },
      };
    },
    ...baseMethods,
  };
}
