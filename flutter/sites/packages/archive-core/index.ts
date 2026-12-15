import type { PageResult, SiteInfo, SiteNavigation } from '../ptilo-plugin-kit/index';

export interface ArchiveArgs {
  baseUrl: string;
  page?: number;
  cookie?: string;
  query?: string;
  creatorService?: string;
  range?: string;
  date?: string;
  tag?: string;
  artist?: string;
  artistId?: string;
  service?: string;
  creatorId?: string;
  postId?: string;
  limit?: number;
  hash?: string;
  favorite?: boolean;
  following?: boolean;
  type?: 'artist' | 'post';
}

export interface ArchiveConfig {
  uuid: string;
  name: string;
  sourceId: string;
  version: string;
  describe: string;
}

interface FileInfo {
  path?: string;
  url?: string;
  name?: string;
  size?: number;
  server?: string;
  preview_only?: boolean;
  previewOnly?: boolean;
}

interface Post {
  service: string;
  user?: string;
  user_id?: string;
  id: string;
  user_name?: string;
  creator_name?: string;
  title?: string;
  file?: FileInfo;
  attachments?: FileInfo[];
  content?: string;
  substring?: string;
  tags?: Array<string | { name: string }>;
  score?: number;
  fav_count?: number;
  rating?: string;
  isR18?: boolean;
  published?: string;
  added?: string;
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

const enc = encodeURIComponent;

function origin(a: ArchiveArgs) {
  const base = String(a.baseUrl || '').trim().replace(/\/+$/, '');
  if (!/^https?:\/\/[^/?#@\s]+(?:\/[^?#]*)?$/i.test(base)) throw Error('Invalid baseUrl');
  return base;
}

function segment(value: unknown) {
  const raw = String(value ?? '').trim();
  if (!raw || raw === '.' || raw === '..' || /[/\\]/.test(raw)) throw Error('Invalid handle');
  return enc(raw);
}

function identity(a: Partial<ArchiveArgs>, post = false) {
  const parts = String(a.postId || '').split(':');
  if (a.postId && parts.length < 3) throw Error('Expected service:user:id');
  const artist = String(a.artist || a.artistId || '').replace(/^booru:[^:]+:/, '').split(':');
  const service = parts.length >= 3 ? parts[0] : a.service || artist[0];
  const user = parts.length >= 3 ? parts[1] : a.creatorId || artist[artist.length - 1];
  if (!a.postId && !a.service && artist.length < 2) throw Error('Missing creator service');
  const id = parts.slice(2).join(':');
  const creatorPath = '/' + segment(service) + '/user/' + segment(user);
  const path = post ? creatorPath + '/post/' + segment(id) : creatorPath;
  return { service, user, id, path, creatorPath };
}

function paging(a: ArchiveArgs) {
  const page = Number(a.page ?? 1);
  if (!Number.isSafeInteger(page) || page < 1) throw Error('Invalid page');
  return { page, o: (page - 1) * 50 };
}

function query(params: Record<string, unknown>) {
  const pairs: string[] = [];
  for (const [k, v] of Object.entries(params)) {
    if (v === null || v === undefined || v === '') continue;
    if (Array.isArray(v)) {
      for (const item of v) {
        if (item !== null && item !== undefined && item !== '') pairs.push(enc(k) + '=' + enc(String(item)));
      }
    } else {
      pairs.push(enc(k) + '=' + enc(String(v)));
    }
  }
  return pairs.length ? '?' + pairs.join('&') : '';
}

function parseSearchQuery(raw?: string, explicitTag?: string, explicitService?: string) {
  const textParts: string[] = [];
  const tags: string[] = [];
  let service = explicitService && explicitService !== 'all' ? explicitService : '';
  if (explicitTag?.trim()) tags.push(explicitTag.trim());
  for (const token of String(raw || '').trim().split(/\s+/).filter(Boolean)) {
    const tagMatch = token.match(/^tag:(.+)$/i);
    if (tagMatch) {
      const t = tagMatch[1].trim();
      if (t && !tags.includes(t)) tags.push(t);
      continue;
    }
    const svcMatch = token.match(/^service:([a-z0-9_-]+)$/i);
    if (svcMatch) {
      if (!service) service = svcMatch[1].toLowerCase();
      continue;
    }
    textParts.push(token);
  }
  return { q: textParts.join(' '), tags, creatorService: service || explicitService };
}

function stripHtml(html: unknown) {
  return String(html || '').replace(/<br\s*\/?>|<\/p>/gi, '\n').replace(/<[^>]*>/g, '')
    .replace(/&(#\d+|#x[\da-f]+|amp|quot|lt|gt|apos|nbsp);/gi, (_, k) => {
      if (k[0] !== '#') return ({ amp: '&', quot: '"', lt: '<', gt: '>', apos: "'", nbsp: ' ' } as Record<string, string>)[k.toLowerCase()];
      const code = Number('0' + k.slice(1));
      return code <= 0x10ffff ? String.fromCodePoint(code) : '';
    }).trim();
}

function imgHost(base: string): string {
  const m = base.match(/^(https?:\/\/)(?:www\.)?([^/]+)$/i);
  if (!m) return base;
  return m[2].startsWith('img.') ? base : m[1] + 'img.' + m[2];
}

function mapAttachment(base: string, f?: FileInfo) {
  const path = String(f?.path || f?.url || '');
  if (!path) return null;
  const absolute = /^https?:\/\//i.test(path);
  const file = path.split(/[?#]/)[0].split('/').pop() || '';
  const kind = /\.(png|jpe?g|webp|gif|avif|bmp|heic|tiff)$/i.test(file) ? 'image'
    : /\.(mp4|m4v|mov|webm|mkv|avi|m3u8|mpd)$/i.test(file) ? 'video'
    : /\.(mp3|wav|flac|ogg|m4a)$/i.test(file) ? 'audio' : 'file';
  const server = f?.server && /^https?:\/\//i.test(f.server) ? f.server.replace(/\/+$/, '') : base;
  const cleanPath = path.replace(/^\/?(?:data\/)?/, '');
  const url = absolute ? path : server + '/data/' + cleanPath;
  const thumbHost = imgHost(base);
  const previewUrl = kind !== 'image' ? '' : absolute ? url
    : thumbHost + '/thumbnail/data/' + (file.length >= 4 ? file.slice(0, 2) + '/' + file.slice(2, 4) + '/' + file : cleanPath);
  return {
    name: f?.name || file,
    kind,
    url,
    previewUrl,
    sizeBytes: Number(f?.size || 0),
    previewOnly: f?.preview_only === true || f?.previewOnly === true,
  };
}

export function createCreatorArchiveSite(cfg: ArchiveConfig) {
  class SiteHttpError extends Error {
    constructor(readonly status: number) { super(`${cfg.name} HTTP ${status}`); }
  }

  async function request(a: ArchiveArgs, path: string, method = 'GET', html = false) {
    const headers: Record<string, string> = { Accept: html ? 'text/html' : 'text/css, application/json' };
    if (a.cookie) headers.Cookie = String(a.cookie).trim();
    const resp = await fetch(origin(a) + path, { method, headers });
    if (!resp.ok) throw new SiteHttpError(resp.status);
    const raw = await resp.text();
    if (html) return raw;
    if (!raw && method !== 'GET') return {};
    const data = JSON.parse(raw);
    if (data?.error || data?.success === false) throw Error(`${cfg.name} rejected request`);
    return data;
  }

  const api = (a: ArchiveArgs, path: string, method?: string) => request(a, '/api/v1' + path, method);

  function list(data: Row, key: string): Row[] {
    const items = Array.isArray(data) ? data : data?.[key] ?? data?.items ?? data?.results;
    if (!Array.isArray(items)) throw Error('Invalid ' + key + ' response');
    return items;
  }

  function mapPost(a: ArchiveArgs, p: Post) {
    const base = origin(a);
    const service = String(p.service ?? '');
    const user = String(p.user ?? p.user_id ?? '');
    const id = [service, user, p.id].join(':');
    const { path } = identity({ postId: id }, true);
    const attachments: NonNullable<ReturnType<typeof mapAttachment>>[] = [];
    const seen = new Set<string>();
    for (const f of [p.file, ...(p.attachments || [])]) {
      const item = mapAttachment(base, f);
      if (item && !seen.has(item.url)) {
        attachments.push(item);
        seen.add(item.url);
      }
    }
    const originals = attachments.filter(f => !f.previewOnly);
    const images = originals.filter(f => f.kind === 'image');
    const thumbnail = images[0] || attachments.find(f => f.kind === 'image');
    const main = images[0] || originals.find(f => f.kind === 'video');
    const authorName = String(p.user_name || p.creator_name || service + '/' + user);
    const caption = stripHtml(p.content || p.substring);
    return {
      id,
      nativeId: id,
      sourceId: cfg.sourceId,
      sourceDisplayName: cfg.name,
      title: String(p.title || '#' + p.id),
      caption,
      description: caption,
      authorId: user,
      authorNativeId: user,
      authorName,
      creatorService: service,
      artistId: `booru:${cfg.sourceId}:${service}:${user}`,
      artistName: authorName,
      authorAvatarUrl: base + '/icons/' + enc(service) + '/' + enc(user),
      attachments,
      primaryFileType: main?.kind || '',
      previewUrl: thumbnail?.previewUrl || '',
      sampleUrl: main?.url || '',
      originalUrl: main?.url || '',
      pageUrls: images.map(f => f.url),
      pageCount: images.length || 1,
      mediaHeaders: { Referer: base + '/' },
      totalBookmarks: Number(p.fav_count || 0),
      score: Number(p.score || p.fav_count || 0),
      rating: p.rating || (p.isR18 ? 'explicit' : 'general'),
      isR18: p.isR18 === true || p.rating === 'explicit',
      tags: Array.isArray(p.tags) ? p.tags.map(t => typeof t === 'string' ? t : t.name) : [service],
      publishedAt: String(p.published || p.added || ''),
      sourceUrl: base + path,
    };
  }

  function postPage(a: ArchiveArgs, raw: Row[], hasNextPage = raw.length >= 50) {
    const service = String(a.creatorService || 'all').toLowerCase();
    const rows = raw.filter(p => service === 'all' || String(p.service).toLowerCase() === service);
    const { page, o } = paging(a);
    const result: PageResult<ReturnType<typeof mapPost>> = {
      items: rows.map(p => mapPost(a, p as Post)),
      hasNext: hasNextPage,
      ...(hasNextPage ? { nextPage: page + 1, nextOffset: o + 50 } : {}),
    };
    return { ...result, page, hasNextPage };
  }

  async function popular(a: ArchiveArgs) {
    const { o } = paging(a);
    const period = a.range || 'day';
    if (!['day', 'week', 'month'].includes(period)) throw Error('Unsupported period');
    const data = await api(a, '/posts/popular' + query({ period, date: a.date, o }));
    return postPage(a, list(data, 'posts'));
  }

  async function creatorPosts(a: ArchiveArgs) {
    const path = identity(a).creatorPath;
    const data = await api(a, path + '/posts' + query({ q: a.query, tag: a.tag, o: paging(a).o }));
    return postPage(a, list(data, 'posts'));
  }

  async function creatorSection(a: ArchiveArgs, section: string) {
    const data = await api(a, identity(a).creatorPath + '/' + section);
    if (section === 'profile') return { profile: data };
    const rows = list(data, section);
    return { items: section === 'tags' ? rows.map(t => typeof t === 'string' ? { name: t } : t) : rows };
  }

  function requireLogin(a: ArchiveArgs) {
    if (!a.cookie?.trim()) throw Error(`${cfg.name} login required`);
  }

  async function setFavorite(a: ArchiveArgs, post: boolean) {
    requireLogin(a);
    const enabled = post ? a.favorite : a.following;
    if (typeof enabled !== 'boolean') throw Error('Missing target state');
    const { service, user, id } = identity(a, post);
    const path = '/account/favorites/' + (post ? 'post/' : 'creator/') + segment(service) + '/' + segment(user)
      + (post ? '/' + segment(id) : '');
    await api(a, path, enabled ? 'POST' : 'DELETE');
    return post ? { favorite: enabled } : { following: enabled };
  }

  async function postSection(a: ArchiveArgs, section: 'comments' | 'revisions') {
    const path = identity(a, true).path;
    try {
      return list(await api(a, path + '/' + section), section);
    } catch (error) {
      if (error instanceof SiteHttpError && error.status === 404) return [];
      throw error;
    }
  }

  const methods = {
    getNavigation: () => ({ items: navigation }),
    async search(a: ArchiveArgs) {
      const parsed = parseSearchQuery(a.query, a.tag, a.creatorService);
      const path = '/posts' + query({ o: paging(a).o, q: parsed.q || undefined, tag: parsed.tags.length ? parsed.tags : undefined });
      return postPage({ ...a, creatorService: parsed.creatorService }, list(await api(a, path), 'posts'));
    },
    popular,
    async getDetail(a: ArchiveArgs) {
      const data = await api(a, identity(a, true).path);
      const post = data.post ?? data;
      const item = mapPost(a, { ...post, attachments: post.attachments ?? data.attachments });
      if (item.nativeId !== a.postId) throw Error(`${cfg.name} post mismatch`);
      return item;
    },
    async getComments(a: ArchiveArgs) {
      const data = await postSection(a, 'comments');
      return {
        items: data.map(c => ({
          id: String(c.id ?? ''),
          authorName: String(c.commenter_name || c.author || c.commenter || ''),
          body: stripHtml(c.content || c.body),
          publishedAt: String(c.published || c.added || ''),
          parentId: c.parent_id ?? null,
        })),
      };
    },
    async getRelated(a: ArchiveArgs) {
      const res = await creatorPosts({ ...a, query: undefined, tag: undefined, page: 1 });
      return { items: res.items.filter(p => p.id !== a.postId).slice(0, a.limit ?? 12) };
    },
    async getRevisions(a: ArchiveArgs) {
      return { items: await postSection(a, 'revisions') };
    },
    async getCreators(a: ArchiveArgs) {
      const data = await api(a, '/creators');
      const filter = a.query?.trim().toLowerCase();
      const rows = list(data, 'creators').filter(c =>
        (!filter || String(c.name || '').toLowerCase().includes(filter) || String(c.id) === filter)
        && (!a.creatorService || a.creatorService === 'all' || c.service === a.creatorService));
      const { o, page } = paging(a);
      return { items: rows.slice(o, o + 50), page, hasNextPage: rows.length > o + 50 };
    },
    creatorPosts,
    creatorProfile: (a: ArchiveArgs) => creatorSection(a, 'profile'),
    creatorTags: (a: ArchiveArgs) => creatorSection(a, 'tags'),
    creatorLinks: (a: ArchiveArgs) => creatorSection(a, 'links'),
    creatorAnnouncements: (a: ArchiveArgs) => creatorSection(a, 'announcements'),
    creatorFancards: (a: ArchiveArgs) => creatorSection(a, 'fancards'),
    async searchHash(a: ArchiveArgs) {
      if (!a.hash || !/^[\da-f]{64}$/i.test(a.hash)) throw Error('Expected SHA-256');
      return { result: await api(a, '/search_hash/' + a.hash) };
    },
    async getFavorites(a: ArchiveArgs) {
      requireLogin(a);
      if (a.type !== 'artist' && a.type !== 'post') throw Error('Missing favorite type');
      const rows = list(await api(a, '/account/favorites?type=' + a.type), 'favorites');
      return a.type === 'post' ? postPage(a, rows, false) : { items: rows, hasNextPage: false };
    },
    toggleFavorite: (a: ArchiveArgs) => setFavorite(a, true),
    toggleFollow: (a: ArchiveArgs) => setFavorite(a, false),
    buildWebLinks(a: ArchiveArgs) {
      const base = origin(a);
      const ref = a.postId || a.artist || a.artistId || a.creatorId ? identity(a, !!a.postId) : null;
      return {
        homeUrl: base,
        postUrl: ref && a.postId ? base + ref.path : null,
        tagUrl: a.tag ? base + '/posts' + query({ q: a.tag }) : null,
        artistUrl: ref ? base + ref.creatorPath : null,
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
        archetype: 'creator_archive',
        functions: capabilities,
        ptilo: {
          apiVersion: 1,
          archetype: 'creator_archive',
          capabilities,
          contentTypes: ['article', 'gallery', 'video', 'attachment'],
          navigation,
        },
      };
    },
    ...methods,
  };
}
