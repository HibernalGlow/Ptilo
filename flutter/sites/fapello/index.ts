import type { SiteInfo, SiteNavigation } from 'ptilo-plugin-kit';
import { booruPage } from '../packages/booru-core/index';
import { decodeHtml, origin, resolveUrl, words } from '../packages/longtail-core/index';

type Args = {
  baseUrl: string;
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

const CHALLENGE = [
  'Just a moment...',
  'cf-mitigated',
  'challenges.cloudflare.com',
  'Enable JavaScript and cookies to continue',
];

function isChallenge(body: string): boolean {
  const head = body.slice(0, 4000);
  return CHALLENGE.some(m => head.includes(m));
}

function splitNativeId(id: string): { slug: string; mediaId: string } {
  const raw = String(id || '').trim();
  const idx = raw.lastIndexOf(':');
  const slug = idx >= 0 ? raw.slice(0, idx) : '';
  const mediaId = idx >= 0 ? raw.slice(idx + 1) : raw;
  if (!/^\d+$/.test(mediaId)) throw Error('Invalid Fapello post ID');
  return { slug, mediaId };
}

function fullFromThumb(url: string): string {
  return url.replace(/_300px(\.[a-z0-9]+)$/i, '$1');
}

function videoFromThumb(url: string): string {
  const full = fullFromThumb(url);
  const dot = full.lastIndexOf('.');
  return dot > 0 ? full.slice(0, dot) + '.mp4' : full;
}

function makeItem(base: string, slug: string, mediaId: string) {
  return {
    id: `${slug}:${mediaId}`,
    nativeId: `${slug}:${mediaId}`,
    sourceId: 'fapello',
    sourceDisplayName: 'Fapello',
    title: slug ? `${slug} #${mediaId}` : `Fapello #${mediaId}`,
    authorName: slug,
    authorNativeId: slug,
    creatorService: 'fapello',
    tags: [] as string[],
    sourceUrl: slug ? `${base}/${slug}/${mediaId}/` : `${base}/post/${mediaId}`,
    originalUrl: '',
    previewUrl: '',
    sampleUrl: '',
    pageUrls: [] as string[],
    primaryFileType: 'image',
    rating: 'explicit',
    isR18: true,
    width: 0,
    height: 0,
    score: 0,
    totalBookmarks: 0,
    publishedAt: '',
    mediaHeaders: { Referer: base + '/' },
  };
}

function parseApi(base: string, slug: string, raw: unknown, filter: string | null) {
  if (!Array.isArray(raw)) return [];
  const out: Record<string, any>[] = [];
  for (const v of raw as Row[]) {
    const id = v?.id != null ? String(v.id) : '';
    const file = String(v?.newUrl || '').trim();
    if (!id || !file) continue;
    const isVideo = String(v?.type ?? '') === '2';
    if (filter === 'video' && !isVideo) continue;
    if (filter === 'photo' && isVideo) continue;
    const it = makeItem(base, slug, id);
    const thumb = String(v?.newUrlThumb || '').trim();
    it.originalUrl = file;
    it.previewUrl = thumb || file;
    it.sampleUrl = file;
    it.pageUrls = isVideo ? [] : [file];
    it.primaryFileType = isVideo ? 'video' : 'image';
    it.score = Number(v?.likes || 0);
    it.totalBookmarks = Math.max(0, it.score);
    it.tags = [slug, isVideo ? 'video' : 'photo'].filter(Boolean);
    const ts = Number(v?.lastUpdate || 0);
    if (Number.isFinite(ts) && ts > 0) it.publishedAt = new Date(ts * 1000).toISOString();
    out.push(it);
  }
  return out;
}

function parseGrid(base: string, expectedSlug: string, html: string) {
  const out: Record<string, any>[] = [];
  const tileRe = /<a\s[^>]*href=["']([^"']*\/([a-z0-9][a-z0-9._-]*)\/(\d+)\/)["'][^>]*>([\s\S]*?)<\/a>/gi;
  let m: RegExpExecArray | null;
  while ((m = tileRe.exec(html)) !== null) {
    const [, , slug, mediaId, body] = m;
    if (expectedSlug && slug !== expectedSlug) continue;
    const imgMatch = /<img[^>]+src=["']([^"']+)["']/i.exec(body);
    if (!imgMatch) continue;
    const thumb = resolveUrl(base, imgMatch[1]);
    const isVideo = /assets\/images\/icon-play\.svg/i.test(body) || /\b\d{1,2}:\d{2}(?::\d{2})?\b/.test(body);
    const file = isVideo ? videoFromThumb(thumb) : fullFromThumb(thumb);
    const it = makeItem(base, slug, mediaId);
    it.originalUrl = file;
    it.previewUrl = thumb;
    it.sampleUrl = file;
    it.pageUrls = isVideo ? [] : [file];
    it.primaryFileType = isVideo ? 'video' : 'image';
    out.push(it);
  }
  return out;
}

function parseDetail(base: string, slug: string, mediaId: string, html: string) {
  const fullBtn =
    /<a\s[^>]*id=["']fullBtn["'][^>]*href=["']([^"']+)["']/i.exec(html) ||
    /<a\s[^>]*href=["']([^"']+)["'][^>]*id=["']fullBtn["']/i.exec(html);
  const fullImg = /<a\s[^>]*href=["']([^"']*\/content\/[^"']+\.(?:jpe?g|png|gif|webp))["'][^>]*target=["']_blank["']/i.exec(html);
  const videoSrc = /<source[^>]+src=["']([^"']+\.mp4)["']/i.exec(html);
  const ogImg = /<meta\s+property=["']og:image["']\s+content=["']([^"']+)["']/i.exec(html);
  const poster = /<video[^>]+poster=["']([^"']+)["']/i.exec(html);

  let file = '';
  let preview = '';
  let kind = 'image';
  if (fullBtn) {
    file = resolveUrl(base, fullBtn[1]);
    preview = ogImg ? resolveUrl(base, ogImg[1]) : file;
  } else if (fullImg) {
    file = resolveUrl(base, fullImg[1]);
    preview = file;
  } else if (videoSrc) {
    file = resolveUrl(base, videoSrc[1]);
    preview = poster ? resolveUrl(base, poster[1]) : file;
    kind = 'video';
  } else {
    return null;
  }
  const it = makeItem(base, slug, mediaId);
  const titleMatch = /<title>([\s\S]*?)<\/title>/i.exec(html);
  if (titleMatch) {
    const clean = decodeHtml(titleMatch[1].trim()).replace(/\s*[|-]\s*Fapello$/i, '').trim();
    if (clean) it.title = clean;
  }
  const tagRe = /<a\s[^>]*href=["'][^"']*\/tags\/([a-z0-9][a-z0-9._-]*)\/["'][^>]*class=["'][^"']*tags-chip[^"']*["']/gi;
  let tm: RegExpExecArray | null;
  while ((tm = tagRe.exec(html)) !== null) it.tags.push(tm[1]);
  const likesMatch = /id=["']count_likes_\d+["'][^>]*>\s*(\d+)\s*Like/i.exec(html);
  if (likesMatch) {
    it.score = Number(likesMatch[1]);
    it.totalBookmarks = it.score;
  }
  it.originalUrl = file;
  it.previewUrl = preview;
  it.sampleUrl = file;
  it.pageUrls = kind === 'video' ? [] : [file];
  it.primaryFileType = kind;
  return it;
}

async function getText(a: Args, url: string, referer: string) {
  const headers: Record<string, string> = {
    Accept: 'application/json, text/html, */*',
    'User-Agent': 'Ptilo/1.0.0 (+https://github.com/HibernalGlow/Ptilo)',
    Referer: referer,
  };
  if (a.cookie) headers.Cookie = String(a.cookie).trim();
  const res = await fetch(url, { method: 'GET', headers });
  const body = await res.text();
  if ((res.status === 403 || res.status === 503) && isChallenge(body)) {
    throw Error('Fapello Cloudflare challenge active');
  }
  return { status: res.status, body };
}

const methods = {
  getNavigation: () => ({ items: navigation }),
  async search(a: Args) {
    const base = origin(a.baseUrl);
    const page = booruPage(a.page);
    const limit = Math.min(100, Math.max(1, Number(a.limit || 24)));
    const tokens = words(a.query).map(w => w.toLowerCase());
    let filter: string | null = null;
    for (const w of tokens) {
      if (w === 'video' || w === 'videos') filter = 'video';
      else if (w === 'photo' || w === 'photos') filter = 'photo';
    }
    const slug = tokens.find(w => !['video', 'videos', 'photo', 'photos', 'all'].includes(w)) || '';
    if (!slug) return { items: [], page, hasNext: false, hasNextPage: false };

    const order = filter === 'video' ? 2 : 1;
    const encSlug = encodeURIComponent(slug);
    let items: Record<string, any>[] = [];
    try {
      const apiRes = await getText(a, `${base}/api/media/${encSlug}/${page}/${order}`, `${base}/model/${encSlug}`);
      if (apiRes.status === 200) {
        items = parseApi(base, slug, JSON.parse(apiRes.body.trim()), filter);
      }
    } catch (e: any) {
      if (String(e?.message || '').includes('Cloudflare')) throw e;
    }
    if (!items.length) {
      const seg = filter === 'video' ? 'videos/' : (filter === 'photo' ? 'photos/' : '');
      const gridRes = await getText(a, `${base}/ajax/model/${encSlug}/${seg}page-${page}/`, base + '/');
      if (gridRes.status >= 200 && gridRes.status < 300) {
        items = parseGrid(base, slug, gridRes.body);
      }
    }
    items = items.slice(0, limit);
    const hasNext = items.length > 0;
    return { items, page, hasNext, hasNextPage: hasNext, ...(hasNext ? { nextPage: page + 1 } : {}) };
  },
  async getDetail(a: Args) {
    const base = origin(a.baseUrl);
    const { slug, mediaId } = splitNativeId(String(a.postId ?? ''));
    const url = slug ? `${base}/${slug}/${mediaId}/` : `${base}/post/${mediaId}`;
    const res = await getText(a, url, base + '/');
    if (res.status < 200 || res.status >= 300) throw Error('Fapello HTTP ' + res.status);
    const item = parseDetail(base, slug, mediaId, res.body);
    if (!item) throw Error('Fapello post not found');
    return item;
  },
  buildWebLinks(a: Args) {
    const base = origin(a.baseUrl);
    let postUrl: string | null = null;
    if (a.postId) {
      const { slug, mediaId } = splitNativeId(a.postId);
      postUrl = slug ? `${base}/${slug}/${mediaId}/` : `${base}/post/${mediaId}`;
    }
    return {
      homeUrl: base,
      postUrl,
      tagUrl: a.tag ? `${base}/tags/${encodeURIComponent(a.tag)}/` : null,
      artistUrl: null,
    };
  },
};

export = {
  getInfo(): SiteInfo & { functions: string[]; archetype: string } {
    const capabilities = Object.keys(methods);
    return {
      uuid: 'ptilo.site.fapello',
      name: 'Fapello',
      version: '1.0.0',
      iconUrl: '',
      describe: 'Fapello model media JSON + HTML site adapter',
      function: [],
      functions: capabilities,
      archetype: 'creator_archive',
      ptilo: {
        apiVersion: 1,
        archetype: 'creator_archive',
        contentTypes: ['illustration', 'video'],
        capabilities,
        navigation,
        sorts: ['date_desc', 'score'],
      },
    };
  },
  ...methods,
};
