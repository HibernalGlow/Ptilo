import type { PageResult, SiteInfo, SiteNavigation } from 'ptilo-plugin-kit';

const navigation = [{
  id: 'home',
  views: [
    { id: 'latest', method: 'search' },
    { id: 'day', method: 'popular' },
    { id: 'week', method: 'popular' },
    { id: 'month', method: 'popular' },
  ],
}] as const satisfies readonly SiteNavigation[];

// All HTTP requests use windcore's fetch and the configured site origin.
interface Args {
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
  hide?: string;
  only?: string;
}
interface FileInfo { path?: string; url?: string; name?: string; size?: number; preview_only?: boolean; previewOnly?: boolean }
interface Post {
  service: string; user?: string; user_id?: string; id: string;
  user_name?: string; creator_name?: string; title?: string;
  file?: FileInfo; attachments?: FileInfo[];
  content?: string; substring?: string; tags?: Array<string | {name: string}>;
  score?: number; fav_count?: number; rating?: string; isR18?: boolean;
  published?: string; added?: string;
}
type Row = Record<string, any>;
const enc = encodeURIComponent;
function origin(a: Args) {
  const base = String(a.baseUrl || '').trim().replace(/\/+$/, '');
  if (!/^https?:\/\/[^/?#@\s]+(?:\/[^?#]*)?$/i.test(base)) throw Error('Invalid baseUrl');
  return base;
}
function segment(value: unknown) {
  const raw = String(value ?? '').trim();
  if (!raw || raw === '.' || raw === '..' || /[\/\\]/.test(raw)) throw Error('Invalid handle');
  return enc(raw);
}
function identity(a: Partial<Args>, post = false) {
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
function paging(a: Args) {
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
class SiteHttpError extends Error {
  constructor(readonly status: number) { super('Pawchive HTTP ' + status); }
}
async function request(a: Args, path: string, method = 'GET', html = false) {
  const headers: Record<string,string> = { Accept: html ? 'text/html' : 'text/css, application/json' };
  if (a.cookie) headers.Cookie = String(a.cookie).trim();
  const resp = await fetch(origin(a) + path, { method, headers });
  if (!resp.ok) throw new SiteHttpError(resp.status);
  const raw = await resp.text();
  if (html) return raw;
  if (!raw && method !== 'GET') return {};
  const data = JSON.parse(raw);
  if (data?.error || data?.success === false) throw Error('Pawchive rejected request');
  return data;
}
const api = (a: Args, path: string, method?: string) => request(a, '/api/v1' + path, method);
function list(data: Row, key: string): Row[] {
  const items = Array.isArray(data) ? data : data?.[key] ?? data?.items ?? data?.results;
  if (!Array.isArray(items)) throw Error('Invalid ' + key + ' response');
  return items;
}
function text(html: unknown) {
  return String(html || '').replace(/<br\s*\/?>|<\/p>/gi, '\n').replace(/<[^>]*>/g, '')
    .replace(/&(#\d+|#x[\da-f]+|amp|quot|lt|gt|apos|nbsp);/gi, (_, k) => {
      if (k[0] !== '#') return ({amp:'&', quot:'"',lt:'<',gt:'>',apos:"'",nbsp:' '} as Record<string,string>)[k.toLowerCase()];
      const code = Number('0' + k.slice(1));
      return code <= 0x10ffff ? String.fromCodePoint(code) : '';
    }).trim();
}
function attachment(base: string, f?: FileInfo) {
  const path = String(f?.path || f?.url || '');
  if (!path) return null;
  const absolute = /^https?:\/\//i.test(path);
  const file = path.split(/[?#]/)[0].split('/').pop() || '';
  const kind = /\.(png|jpe?g|webp|gif|avif|bmp|heic|tiff)$/i.test(file) ? 'image'
    : /\.(mp4|m4v|mov|webm|mkv|avi|m3u8|mpd)$/i.test(file) ? 'video'
    : /\.(mp3|wav|flac|ogg|m4a)$/i.test(file) ? 'audio' : 'file';
  const host = (sub: string) => base.replace(/^(https?:\/\/)(?:www\.)?pawchive\.pw$/i, '$1' + sub + '.pawchive.pw');
  const url = absolute ? path : host('file') + '/data/' + path.replace(/^\/?(?:data\/)?/, '');
  const previewUrl = kind !== 'image' ? '' : absolute || host('img') === base ? url
    : host('img') + '/thumbnail/data/' + file.slice(0,2) + '/' + file.slice(2,4) + '/' + file;
  return { name: f?.name || file, kind, url, previewUrl, sizeBytes: Number(f?.size || 0),
    previewOnly: f?.preview_only === true || f?.previewOnly === true };
}
function mapPost(a: Args, p: Post) {
  const base = origin(a);
  const service = String(p.service ?? ''), user = String(p.user ?? p.user_id ?? '');
  const id = [service, user, p.id].join(':');
  const { path } = identity({ postId: id }, true);
  const attachments = [], seen = new Set();
  for (const f of [p.file, ...(p.attachments || [])]) {
    const item = attachment(base, f);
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
  const caption = text(p.content || p.substring);
  return {
    id, nativeId: id, sourceId: 'pawchive', sourceDisplayName: 'Pawchive',
    title: String(p.title || '#' + p.id), caption, description: caption,
    authorId: user, authorNativeId: user, authorName, creatorService: service,
    artistId: 'booru:pawchive:' + service + ':' + user, artistName: authorName,
    authorAvatarUrl: base + '/icons/' + enc(service) + '/' + enc(user),
    attachments, primaryFileType: main?.kind || '', previewUrl: thumbnail?.previewUrl || '',
    sampleUrl: main?.url || '', originalUrl: main?.url || '',
    pageUrls: images.map(f => f.url), pageCount: images.length || 1,
    mediaHeaders: { Referer: base + '/' },
    totalBookmarks: Number(p.fav_count || 0), score: Number(p.score || p.fav_count || 0),
    rating: p.rating || (p.isR18 ? 'explicit' : 'general'), isR18: p.isR18 === true || p.rating === 'explicit',
    tags: Array.isArray(p.tags) ? p.tags.map(t => typeof t === 'string' ? t : t.name) : [service],
    publishedAt: String(p.published || p.added || ''), sourceUrl: base + path
  };
}
function postPage(a: Args, raw: Row[], hasNextPage = raw.length >= 50) {
  const service = String(a.creatorService || 'all').toLowerCase();
  const rows = raw.filter(p => service === 'all' || String(p.service).toLowerCase() === service);
  const {page,o} = paging(a);
  const result: PageResult<ReturnType<typeof mapPost>> = {
    items: rows.map(p => mapPost(a,p as Post)), hasNext: hasNextPage,
    ...(hasNextPage ? {nextPage:page+1, nextOffset:o+50} : {}),
  };
  return { ...result, page, hasNextPage };
}
async function popular(a: Args) {
  const { o } = paging(a);
  const period = a.range || 'day';
  if (!['day','week','month'].includes(period)) throw Error('Unsupported period');
  const html = await request(a, '/posts/popular' + query({period,date:a.date,o}), 'GET', true);
  const rows = [];
  for (const card of html.match(/<article\b[^>]*>[\s\S]*?<\/article>/gi) || []) {
    const match = card.match(/href=["']\/([^/]+)\/user\/([^/]+)\/post\/([^"'?#/]+)/i);
    if (!match) continue;
    const [, service, user, id] = match;
    const src = card.match(/(?:data-)?src=["']([^"']*\/thumbnail\/data\/[^"']+)/i)?.[1];
    const title = text(card.match(/<header\b[^>]*>([\s\S]*?)<\/header>/i)?.[1]);
    rows.push({ service, user, id, title, file: src ? {path:src.split('/thumbnail/data')[1]} : null });
  }
  if (!rows.length && !/no (?:posts|results)|nothing found/i.test(html)) throw Error('Unrecognized popular page');
  return postPage(a, rows, /class=["'][^"']*\bnext\b[^"']*["']/i.test(html));
}

async function creatorPosts(a: Args) {
  const path = identity(a).creatorPath;
  const data = await api(a, path + query({q:a.query, tag:a.tag, o:paging(a).o}));
  return postPage(a, list(data, 'posts'));
}
async function creatorSection(a: Args, section: string) {
  const data = await api(a, identity(a).creatorPath + '/' + section);
  if (section === 'profile') return { profile:data };
  const rows = list(data, section);
  return { items: section === 'tags' ? rows.map(t => typeof t === 'string' ? {name:t} : t) : rows };
}
function requireLogin(a: Args) {
  if (!a.cookie?.trim()) throw Error('Pawchive login required');
}
async function setFavorite(a: Args, post: boolean) {
  requireLogin(a);
  const enabled = post ? a.favorite : a.following;
  if (typeof enabled !== 'boolean') throw Error('Missing target state');
  const { service,user,id } = identity(a,post);
  const path = '/favorites/' + (post ? 'post/' : 'creator/') + segment(service) + '/' + segment(user)
    + (post ? '/' + segment(id) : '');
  await api(a, path, enabled ? 'POST' : 'DELETE');
  return post ? { favorite:enabled } : { following:enabled };
}
async function postSection(a: Args, section: 'comments' | 'revisions') {
  const path = identity(a,true).path;
  try {
    return list(await api(a,path + '/' + section), section);
  } catch (error) {
    if (!(error instanceof SiteHttpError) || error.status !== 404) throw error;
    const html: string = await request(a,path,'GET',true);
    if (section === 'comments' && /\bpost__comments--no-comments\b/.test(html)) return [];
    if (section === 'revisions' &&
        /<span class="post__revisions">\s*<span>Revisions<\/span>\s*<\/span>/.test(html)) return [];
    throw error;
  }
}
const methods = {
  getNavigation: () => ({items:navigation}),
  async search(a: Args) {
    const parsed = parseSearchQuery(a.query, a.tag, a.creatorService);
    const path = '/posts' + query({o:paging(a).o, q:parsed.q || undefined, tag:parsed.tags.length ? parsed.tags : undefined});
    return postPage({...a, creatorService: parsed.creatorService}, list(await api(a,path), 'posts'));
  },
  popular,
  async getDetail(a: Args) {
    const data = await api(a,identity(a,true).path);
    const post = data.post ?? data;
    const item = mapPost(a, {...post, attachments:post.attachments ?? data.attachments});
    if (item.nativeId !== a.postId) throw Error('Pawchive post mismatch');
    return item;
  },
  async getComments(a: Args) {
    const data = await postSection(a,'comments');
    return {items:data.map(c => ({
      id:String(c.id ?? ''), authorName:String(c.commenter_name || c.author || c.commenter || ''),
      body:text(c.content || c.body), publishedAt:String(c.published || c.added || ''),
      parentId:c.parent_id ?? null,
    }))};
  },
  async getRelated(a: Args) {
    const res = await creatorPosts({...a,query:undefined,tag:undefined,page:1});
    return {items:res.items.filter(p => p.id !== a.postId).slice(0,a.limit ?? 12)};
  },
  async getRevisions(a: Args) {
    return {items:await postSection(a,'revisions')};
  },
  async getCreators(a: Args) {
    const data = await api(a,'/creators');
    const filter = a.query?.trim().toLowerCase();
    const rows = list(data,'creators').filter(c =>
      (!filter || String(c.name || '').toLowerCase().includes(filter) || String(c.id) === filter)
      && (!a.creatorService || a.creatorService === 'all' || c.service === a.creatorService));
    const {o,page} = paging(a);
    return {items:rows.slice(o,o+50),page,hasNextPage:rows.length>o+50};
  },
  creatorPosts,
  creatorProfile:(a: Args) => creatorSection(a,'profile'),
  creatorTags:(a: Args) => creatorSection(a,'tags'),
  creatorLinks:(a: Args) => creatorSection(a,'links'),
  creatorAnnouncements:(a: Args) => creatorSection(a,'announcements'),
  creatorFancards:(a: Args) => creatorSection(a,'fancards'),
  async searchHash(a: Args) {
    if (!a.hash || !/^[\da-f]{64}$/i.test(a.hash)) throw Error('Expected SHA-256');
    return {result:await api(a,'/search_hash/' + a.hash)};
  },
  async getFavorites(a: Args) {
    requireLogin(a);
    if (a.type !== 'artist' && a.type !== 'post') throw Error('Missing favorite type');
    const rows = list(await api(a,'/account/favorites?type=' + a.type),'favorites');
    return a.type === 'post' ? postPage(a,rows,false) : { items:rows,hasNextPage:false };
  },
  toggleFavorite:(a: Args) => setFavorite(a,true),
  toggleFollow:(a: Args) => setFavorite(a,false),
  buildWebLinks(a: Args) {
    const base = origin(a);
    const ref = a.postId || a.artist || a.artistId || a.creatorId ? identity(a, !!a.postId) : null;
    return {
      homeUrl:base, postUrl:ref && a.postId ? base+ref.path : null,
      tagUrl:a.tag ? base+'/posts'+query({q:a.tag}) : null,
      artistUrl:ref ? base+ref.creatorPath : null,
    };
  }
};
export = {
  getInfo(): SiteInfo & {functions:string[],archetype:string} {
    const capabilities = Object.keys(methods);
    return {
      uuid:'ptilo.site.pawchive', name:'Pawchive', version:'2.2.0',
      iconUrl:'', describe:'Pawchive creator archive', function:[],
      archetype:'creator_archive', functions:capabilities,
      ptilo: {
        apiVersion:1, archetype:'creator_archive', capabilities,
        contentTypes:['article','gallery','video','attachment'], navigation,
      },
    };
  },
  ...methods,
};
