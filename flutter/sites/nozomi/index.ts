import type { SiteInfo, SiteNavigation } from 'ptilo-plugin-kit';
import { booruArtist, booruPage, booruPostId } from '../packages/booru-core/index';
import { origin, words } from '../packages/longtail-core/index';

type Args = {
  baseUrl: string;
  indexBaseUrl?: string;
  contentBaseUrl?: string;
  cookie?: string;
  page?: number;
  query?: string;
  limit?: number;
  sort?: string;
  postId?: string;
  tag?: string;
  artist?: string;
};
type Row = Record<string, any>;

const navigation = [{
  id: 'home',
  views: [
    { id: 'latest', method: 'search' },
    { id: 'day', method: 'popular' },
  ],
}] as const satisfies readonly SiteNavigation[];

function dataPath(id: string): string {
  const s = id.trim();
  if (s.length < 3) return s;
  return `${s.slice(-1)}/${s.slice(-3, -1)}/${s}`;
}

function decodeU32Ids(buf: ArrayBuffer): number[] {
  const view = new DataView(buf);
  const count = Math.floor(buf.byteLength / 4);
  const out: number[] = [];
  for (let i = 0; i < count; i++) out.push(view.getUint32(i * 4, false));
  return out;
}

function sanitizeTag(tag: string): string {
  return tag.trim().toLowerCase().replace(/\s+/g, '_').replace(/[/#%]/g, '');
}

function deriveSubdomain(base: string, sub: string): string {
  return base.replace(/^(https?:\/\/)(?:[^./]+\.)?([^/]+)/i, `$1${sub}.$2`);
}

async function fetchIndexIds(url: string, base: string, range?: [number, number], cookie?: string): Promise<number[]> {
  const headers: Record<string, string> = {
    'User-Agent': 'Ptilo/1.0.0 (+https://github.com/HibernalGlow/Ptilo)',
    Referer: base + '/',
    Origin: base,
    'Accept-Encoding': 'identity',
  };
  if (cookie) headers.Cookie = cookie.trim();
  if (range) headers.Range = `bytes=${range[0]}-${range[1]}`;
  const res = await fetch(url, { method: 'GET', headers });
  if (res.status === 404 || res.status === 416) return [];
  if (res.status !== 200 && res.status !== 206) throw Error('Nozomi index HTTP ' + res.status);
  const buf = await res.arrayBuffer();
  return decodeU32Ids(buf);
}

function mediaUrl(contentBase: string, dataId: string, mediaType: string, isVideo: boolean): string {
  const ext = isVideo ? mediaType : (mediaType.toLowerCase() === 'gif' ? 'gif' : 'webp');
  return `${contentBase}/${dataPath(dataId)}.${ext}`;
}

function mapPost(raw: Row, base: string, contentBase: string) {
  const nativeId = booruPostId(raw.postid);
  const entries = Array.isArray(raw.imageurls) ? raw.imageurls : [];
  const primary = entries[0] ?? raw;
  const dataId = String(primary?.dataid || raw.dataid || '');
  const mediaType = String(primary?.type || raw.type || 'jpg');
  const isVideo = Boolean(primary?.is_video ?? raw.is_video);
  const originalUrl = dataId ? mediaUrl(contentBase, dataId, mediaType, isVideo) : '';
  const previewUrl = dataId ? `${contentBase}/${dataPath(dataId)}.${mediaType}.webp` : '';
  const pageUrls = entries
    .map((m: Row) => (m?.dataid ? mediaUrl(contentBase, String(m.dataid), String(m.type || 'jpg'), Boolean(m.is_video)) : ''))
    .filter(Boolean);
  if (!pageUrls.length && originalUrl && !isVideo) pageUrls.push(originalUrl);
  const tags: string[] = [];
  const artists: string[] = [];
  for (const field of ['artist', 'copyright', 'character', 'general']) {
    if (Array.isArray(raw[field])) {
      for (const entry of raw[field]) {
        const t = String(entry?.tag || '').trim();
        if (t) {
          tags.push(t);
          if (field === 'artist') artists.push(t);
        }
      }
    }
  }
  const artist = booruArtist(artists);
  const primaryFileType = isVideo ? 'video' : (mediaType.toLowerCase() === 'gif' ? 'gif' : 'image');
  return {
    id: nativeId,
    nativeId,
    sourceId: 'nozomi',
    sourceDisplayName: 'Nozomi',
    title: artist ? `${artist} #${nativeId}` : `Nozomi #${nativeId}`,
    tags,
    authorName: artist,
    authorNativeId: artist,
    sourceUrl: `${base}/post/${nativeId}.html`,
    originalUrl,
    previewUrl,
    sampleUrl: originalUrl,
    pageUrls: isVideo ? [] : pageUrls,
    primaryFileType,
    rating: 'questionable',
    isR18: true,
    publishedAt: String(raw.date || ''),
    width: Number(primary?.width || raw.width || 0),
    height: Number(primary?.height || raw.height || 0),
    md5: dataId,
    mediaHeaders: { Origin: base, Referer: base + '/' },
  };
}

const methods = {
  getNavigation: () => ({ items: navigation }),
  async search(a: Args) {
    const base = origin(a.baseUrl);
    const indexBase = a.indexBaseUrl ? origin(a.indexBaseUrl) : deriveSubdomain(base, 'n');
    const contentBase = a.contentBaseUrl ? origin(a.contentBaseUrl) : base;
    const page = booruPage(a.page);
    const limit = Math.min(64, Math.max(1, Number(a.limit || 32)));
    const popular = a.sort === 'popular_desc' || a.sort === 'popular';

    const positive: string[] = [];
    const negative: string[] = [];
    for (const tok of words(a.query)) {
      if (tok.startsWith('-')) {
        const s = sanitizeTag(tok.slice(1));
        if (s) negative.push(s);
      } else {
        const s = sanitizeTag(tok);
        if (s) positive.push(s);
      }
    }

    const tagUrl = (tag: string) =>
      popular
        ? `${contentBase}/nozomi/popular/${encodeURIComponent(tag)}-Popular.nozomi`
        : `${contentBase}/nozomi/${encodeURIComponent(tag)}.nozomi`;
    const baseIndex = popular ? `${contentBase}/index-Popular.nozomi` : `${indexBase}/index.nozomi`;
    const offsetBytes = (page - 1) * limit * 4;
    const endBytes = offsetBytes + limit * 4 - 1;

    let ids: number[];
    if (!positive.length && !negative.length) {
      ids = (await fetchIndexIds(baseIndex, base, [offsetBytes, endBytes], a.cookie)).slice(0, limit);
    } else if (positive.length === 1 && !negative.length) {
      ids = (await fetchIndexIds(tagUrl(positive[0]), base, [offsetBytes, endBytes], a.cookie)).slice(0, limit);
    } else {
      const negSet = new Set<number>();
      for (const ntag of negative) {
        const nids = await fetchIndexIds(tagUrl(ntag), base, undefined, a.cookie);
        for (const id of nids) negSet.add(id);
      }
      let acc = positive.length
        ? await fetchIndexIds(tagUrl(positive[0]), base, undefined, a.cookie)
        : await fetchIndexIds(baseIndex, base, [0, Math.max(3, page * limit * 8 - 1)], a.cookie);
      for (const ptag of positive.slice(1)) {
        const nextSet = new Set(await fetchIndexIds(tagUrl(ptag), base, undefined, a.cookie));
        acc = acc.filter(id => nextSet.has(id));
      }
      if (negSet.size) acc = acc.filter(id => !negSet.has(id));
      ids = acc.slice((page - 1) * limit, page * limit);
    }

    const items: Record<string, any>[] = [];
    for (const id of ids) {
      const postUrl = `${contentBase}/post/${dataPath(String(id))}.json`;
      const res = await fetch(postUrl, {
        method: 'GET',
        headers: {
          Accept: 'application/json',
          Referer: base + '/',
          Origin: base,
          ...(a.cookie ? { Cookie: String(a.cookie).trim() } : {}),
        },
      });
      if (!res.ok) continue;
      try {
        const raw = JSON.parse(await res.text());
        if (raw?.postid) items.push(mapPost(raw, base, contentBase));
      } catch {
        // Skip malformed post JSON
      }
    }
    const hasNext = ids.length >= limit;
    return { items, page, hasNext, hasNextPage: hasNext, ...(hasNext ? { nextPage: page + 1 } : {}) };
  },
  async popular(a: Args) {
    return methods.search({ ...a, sort: 'popular_desc' });
  },
  async getDetail(a: Args) {
    const base = origin(a.baseUrl);
    const contentBase = a.contentBaseUrl ? origin(a.contentBaseUrl) : base;
    const id = booruPostId(a.postId);
    const res = await fetch(`${contentBase}/post/${dataPath(id)}.json`, {
      method: 'GET',
      headers: {
        Accept: 'application/json',
        Referer: base + '/',
        Origin: base,
        ...(a.cookie ? { Cookie: String(a.cookie).trim() } : {}),
      },
    });
    if (!res.ok) throw Error('Nozomi detail HTTP ' + res.status);
    const raw = JSON.parse(await res.text());
    if (String(raw?.postid) !== id) throw Error('Nozomi post not found');
    return mapPost(raw, base, contentBase);
  },
  buildWebLinks(a: Args) {
    const base = origin(a.baseUrl);
    return {
      homeUrl: base,
      postUrl: a.postId ? `${base}/post/${booruPostId(a.postId)}.html` : null,
      tagUrl: a.tag ? `${base}/search.html?${encodeURIComponent(a.tag)}#1` : null,
      artistUrl: a.artist ? `${base}/search.html?${encodeURIComponent(a.artist)}#1` : null,
    };
  },
};

export = {
  getInfo(): SiteInfo & { functions: string[]; archetype: string } {
    const capabilities = Object.keys(methods);
    return {
      uuid: 'ptilo.site.nozomi',
      name: 'Nozomi',
      version: '1.0.0',
      iconUrl: '',
      describe: 'Nozomi binary index + post JSON site adapter',
      function: [],
      functions: capabilities,
      archetype: 'booru',
      ptilo: {
        apiVersion: 1,
        archetype: 'booru',
        contentTypes: ['illustration', 'video'],
        capabilities,
        navigation,
        sorts: ['date_desc', 'popular_desc'],
      },
    };
  },
  ...methods,
};
