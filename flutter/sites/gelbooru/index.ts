import type { PageResult, SiteInfo, SiteNavigation } from 'ptilo-plugin-kit';
import {booruPage,booruPostId,booruArtist} from '../packages/booru-core/index';

type Args = {
  baseUrl?: string; cookie?: string; userId?: string; apiKey?: string;
  postId?: string; tag?: string; artist?: string; query?: string;
  page?: number; limit?: number; ratings?: string[]; sort?: string;
};
const navigation: SiteNavigation[] = [
  {id:'home', views:[{id:'latest', method:'search'}]},
];
const pageSize = 42;
const encode = encodeURIComponent;

function base(args: Args) {
  const url = (args.baseUrl || 'https://gelbooru.com').trim().replace(/\/+$/, '');
  if (!/^https?:\/\/[\w.-]+(:\d+)?(\/[^?#\s\\]*)?$/i.test(url)) throw Error('Invalid Gelbooru URL');
  return url;
}

function postPath(id?: string) {
  return '/index.php?page=post&s=view&id=' + booruPostId(id);
}

function listing(tags: string) {
  return '/index.php?page=post&s=list&tags=' + encode(tags || 'all');
}

async function read(args: Args, path: string, json = false) {
  const headers: Record<string,string> = {Accept:json ? 'application/json' : 'text/html'};
  if (args.cookie) headers.Cookie = args.cookie.trim();
  const url = base(args) + path;
  const response = await fetch(url, {method:'GET',headers}).catch(() => {
    throw Error('Gelbooru network error');
  });
  if (!response.ok) throw Error('Gelbooru HTTP ' + response.status);
  const raw = await response.text();
  if (!json) return raw;
  try { return JSON.parse(raw); }
  catch { throw Error('Invalid Gelbooru JSON'); }
}

function decode(value: string) {
  return value.replace(/&amp;/g,'&').replace(/&quot;/g,'"').replace(/&lt;/g,'<')
    .replace(/&gt;/g,'>').replace(/&#(\d+);/g, (_,digits) => String.fromCodePoint(Number(digits)));
}
function attr(markup: string, key: string) {
  return decode(markup.match(new RegExp('\\s'+key+'=["\']([^"\']*)["\']','i'))?.[1] || '');
}
function media(args: Args, url: string) {
  if (!url) return '';
  const root = base(args).split('/').slice(0,3).join('/');
  if (url.startsWith('//')) url = root.split(':')[0] + ':' + url;
  if (url.startsWith('/')) url = root + url;
  if (!url.startsWith(root+'/') && !/^https:\/\/[\w.-]+\.gelbooru\.com\//i.test(url))
    throw Error('Unexpected Gelbooru media host');
  return url;
}

type TagGroups = Record<string,string[]>;

function groupedTags(html: string): TagGroups {
  const groups: TagGroups = Object.create(null);
  for (const row of html.matchAll(/<li\b[^>]*class=["']tag-type-([\w-]+)["'][^>]*>([\s\S]*?)<\/li>/gi)) {
    const kind = row[1].toLowerCase();
    const key = kind === 'metadata' ? 'meta' : kind;
    for (const anchor of row[2].matchAll(/<a\b[^>]*>([\s\S]*?)<\/a>/gi)) {
      const link = attr(anchor[0],'href');
      if (!/[?&]page=post&/.test(link) || !/[?&]tags=/.test(link)) continue;
      const tag = plain(anchor[1]).replace(/\s+/g,'_');
      if (!tag || tag === '+' || tag === '-') continue;
      const names = groups[key] ?? (groups[key] = []);
      if (!names.includes(tag)) names.push(tag);
    }
  }
  return groups;
}

function count(value: unknown) {
  if (value == null || value === '') return undefined;
  const number = Number(value);
  return Number.isSafeInteger(number) && number >= 0 ? number : undefined;
}

type Post = {
  id: string | number; tags: string; rating: string; score?: string | number;
  width?: string | number; height?: string | number; owner?: string;
  tagGroups?: TagGroups; source?: string; md5?: string;
  file_size?: string | number; fav_count?: string | number;
  preview_url?: string; preview_file_url?: string; sample_url?: string; file_url?: string; created_at?: string;
};
function work(args: Args, post: Post) {
  const id = String(post.id);
  const sourceUrl = base(args) + postPath(id);
  const candidate = media(args,post.file_url || '');
  const originalUrl = /\/(?:samples|thumbnails)\//i.test(candidate) ? '' : candidate;
  const sampleUrl = media(args,post.sample_url || originalUrl);
  const previewUrl = media(args,post.preview_url || post.preview_file_url || sampleUrl);
  if (!previewUrl || !post.rating) throw Error('Incomplete Gelbooru post');
  const tagGroups = post.tagGroups || {};
  const tags = [...new Set([...post.tags.trim().split(/\s+/).filter(Boolean), ...Object.values(tagGroups).flat()])];
  const artist = booruArtist((tagGroups.artist || []).filter(name => !/^(?:unknown_artist|artist_unknown)$/i.test(name)));
  const origin = post.source?.trim() || '';
  const width = Number(post.width || 0), height = Number(post.height || 0);
  const video = /\.(webm|mp4)(\?|$)/i.test(originalUrl) || (!originalUrl && tags.includes('video'));
  return {
    id, nativeId:id, sourceId:'gelbooru', sourceDisplayName:'Gelbooru', sourceUrl,
    title:'#'+id, tags, rating:post.rating, isR18:/^(explicit|questionable|e|q)$/i.test(post.rating),
    tagGroups,authorName:artist,authorNativeId:artist,uploaderName:post.owner || '',
    originUrl:/^https?:\/\/[^\s]+$/i.test(origin) ? origin : '',
    fileSize:count(post.file_size),totalBookmarks:count(post.fav_count),
    md5:/^[a-f0-9]{32}$/i.test(post.md5 || '') ? post.md5 : '',
    score:post.score == null ? undefined : Number(post.score),publishedAt:post.created_at || '',
    width,height, ...(width && height ? {aspectRatio:width/height} : {}),
    originalUrl,sampleUrl,previewUrl,pageCount:1,pageUrls:originalUrl && !video ? [originalUrl] : [],
    primaryFileType:video ? 'video' : 'image',mediaHeaders:{Referer:base(args)+'/'},
  };
}

function pageResult(items: ReturnType<typeof work>[], page: number, hasNext: boolean) {
  const result: PageResult<typeof items[number]> = {
    items,hasNext,...(hasNext ? {nextPage:page+1,nextOffset:page*pageSize} : {}),
  };
  return {...result,page,hasNextPage:hasNext};
}

function parseList(args: Args, html: string, page: number) {
  const items = [], seen = new Set<string>();
  for (const match of html.matchAll(/<a\b([^>]*)>\s*(<img\b[^>]*>)/gi)) {
    const href = attr(' '+match[1],'href');
    const id = href.match(/[?&]id=(\d+)(?:&|$)/)?.[1];
    const preview = attr(match[2],'src');
    if (!id || !href.includes('page=post&s=view') || !preview.includes('/thumbnails/') || seen.has(id)) continue;
    const title = attr(match[2],'title');
    items.push(work(args,{
      id,preview_url:preview,rating:title.match(/\brating:(\w+)/)?.[1] || '',
      score:title.match(/\bscore:(-?\d+)/)?.[1],
      owner:title.match(/(?:^|\s)user:(\S+)/)?.[1],
      tags:title.replace(/(?:^|\s)(?:rating|score|user):\S+/g,''),
    }));
    seen.add(id);
  }
  if (!items.length && !/<h1>Nobody here but us chickens!<\/h1>/i.test(html))
    throw Error('Unexpected Gelbooru listing');
  const next = decode(html).includes('&pid=' + page*pageSize + '"');
  return pageResult(items,page,next);
}

async function search(args: Args) {
  const page = booruPage(args.page);
  const query = (args.query || '').trim().replace(/(^|\s)(-?)rating:safe(?=\s|$)/gi,'$1$2rating:general');
  const terms = [query];
  const ratings = [...new Set((args.ratings || []).map(value => value === 'safe' ? 'general' : value))];
  if (ratings.length && !/(^|\s)-?rating:/i.test(query)) {
    const all = ['general','sensitive','questionable','explicit'];
    if (ratings.some(value => !all.includes(value))) throw Error('Unsupported Gelbooru rating');
    if (ratings.length === 1) terms.push('rating:'+ratings[0]);
    else if (ratings.length < all.length) {
      for (const rating of all) if (!ratings.includes(rating)) terms.push('-rating:'+rating);
    }
  }
  if (!/(^|\s)sort:/i.test(query) && args.sort && !['latest','newest','default','date','date_desc'].includes(args.sort)) {
    if (['score','score_desc','popular','popular_desc'].includes(args.sort)) terms.push('sort:score:desc');
    else if (args.sort === 'date_asc') terms.push('sort:id:asc');
    else if (args.sort === 'updated_desc') terms.push('sort:updated:desc');
    else if (args.sort === 'random') terms.push('sort:random');
    else throw Error('Unsupported Gelbooru sort');
  }
  const tokens = query.toLowerCase().split(/\s+/);
  const tags = terms.filter((term,index) => !index || !tokens.includes(term)).join(' ').trim();
  if (!args.userId && !args.apiKey)
    return parseList(args,await read(args,listing(tags)+'&pid='+(page-1)*pageSize),page);
  if (!args.userId || !args.apiKey) throw Error('Incomplete Gelbooru API credentials');
  const path = '/index.php?page=dapi&s=post&q=index&json=1&limit='+pageSize+
    '&pid='+(page-1)+'&tags='+encode(tags)+'&user_id='+encode(args.userId)+'&api_key='+encode(args.apiKey);
  const data = await read(args,path,true);
  const count = Number(data?.['@attributes']?.count);
  if (data?.success === false || data?.error || !Number.isSafeInteger(count) || count < 0)
    throw Error('Gelbooru API rejected search');
  const rows = data.post ?? (count <= (page-1)*pageSize ? [] : null);
  if (!Array.isArray(rows) || (!rows.length && count > (page-1)*pageSize))
    throw Error('Missing Gelbooru posts');
  return pageResult(rows.map(post => work(args,post)),page,count > page*pageSize);
}

async function detailPage(args: Args, commentPage = 1) {
  if (!Number.isSafeInteger(commentPage) || commentPage < 1) throw Error('Invalid comment page');
  const offset = commentPage === 1 ? '' : '&pid='+(commentPage-1)*10;
  const html: string = await read(args,postPath(args.postId)+offset);
  const section = html.match(/<section\b[^>]*\bdata-id="\d+"[^>]*>/i)?.[0] || '';
  const id = attr(section,'data-id') || html.match(/<li>\s*Id:\s*(\d+)<br/i)?.[1];
  if (!id || id !== args.postId) throw Error('Gelbooru post mismatch');
  return {html,section,id};
}
async function getDetail(args: Args) {
  const {html,section,id} = await detailPage(args);
  const original = html.match(/<a\b[^>]*>\s*Original image\s*<\/a>/i)?.[0]
    || html.match(/<meta\b[^>]*property="og:image"[^>]*>/i)?.[0] || '';
  const player = html.match(/<video\b[^>]*id="gelcomVideoPlayer"[^>]*>[\s\S]*?<\/video>/i)?.[0] || '';
  const poster = attr(player,'poster');
  const playerSource = attr(player,'src');
  const file = [attr(original,'href'),attr(original,'content'),playerSource]
    .find(url => url && (!player || /\.(webm|mp4)(\?|$)/i.test(url)));
  if (!file) throw Error('Missing Gelbooru original');
  const size = html.match(/<li\b[^>]*>\s*Size:\s*(\d+)\s*[x×]\s*(\d+)/i);
  const tags = attr(section,'data-tags');
  const source = html.match(/<li\b[^>]*>\s*Source:\s*(<a\b[^>]*>)/i)?.[1] || '';
  return work(args,{
    id,tags,rating:attr(section,'data-rating') || html.match(/<li>Rating:\s*(\w+)/i)?.[1].toLowerCase() || '',
    tagGroups:groupedTags(html),
    source:attr(section,'data-source') || attr(source,'href'),
    owner:plain(html.match(/Uploader:\s*<a\b[^>]*>(.*?)<\/a>/i)?.[1] || ''),
    created_at:html.match(/<li>Posted:\s*([\d-]+ [\d:]+)/i)?.[1],
    width:size?.[1] || attr(section,'data-width'),height:size?.[2] || attr(section,'data-height'),
    score:attr(section,'data-score') || html.match(/<span id="psc\d+">(-?\d+)/)?.[1],
    file_url:file,preview_url:poster,
    sample_url:poster || attr(html.match(/<img\b[^>]*id="image"[^>]*>/)?.[0] || '','src'),
  });
}
function plain(markup: string) {
  return decode(markup.replace(/<br\s*\/?>/gi,'\n').replace(/<[^>]*>/g,'')).trim();
}
async function getComments(args: Args) {
  const page = args.page ?? 1;
  const {html} = await detailPage(args,page);
  const area = html.match(/<h2>User Comments:<\/h2>([\s\S]*?)<div id="paginator">/i)?.[1];
  if (!area) throw Error('Missing Gelbooru comments');
  const blocks = area.split(/<div class="commentBody\s*">/i);
  if (blocks.length === 1 && plain(area)) throw Error('Unexpected Gelbooru comments');
  const paginator = decode(html.slice(html.indexOf(area)+area.length).split('</div>')[0]);
  const hasNext = new RegExp('[?&]pid='+page*10+'(?:[&#"\\x27]|$)').test(paginator);
  return {page,hasNext,hasNextPage:hasNext,items:blocks.slice(1).map(block => {
    const match = block.match(/<b>(.*?)<\/b><\/a>\s+commented at ([\d: -]+)\s+&raquo;\s+#(\d+)<br\s*\/?><br\s*\/?>([\s\S]*?)<br\s*\/?><br\s*\/?>\s*<span style=/i);
    if (!match) throw Error('Invalid Gelbooru comment');
    return {id:match[3],authorName:plain(match[1]),publishedAt:match[2],body:plain(match[4]),parentId:null};
  })};
}

const methods = {
  getNavigation:() => ({items:navigation}),
  search,getDetail,getComments,
  async autocomplete(args: Args) {
    const term = args.query?.trim().replace(/\s+/g, '_');
    if (!term) throw Error('Missing Gelbooru term');
    const data = await read(args,'/index.php?page=autocomplete2&type=tag_query&term='+encode(term),true);
    if (!Array.isArray(data)) throw Error('Unexpected Gelbooru suggestions');
    return {items:data.slice(0,args.limit ?? 20).map(row => {
      if (typeof row?.value !== 'string' || !row.value) throw Error('Invalid Gelbooru suggestion');
      return {name:row.value,label:row.label || row.value};
    })};
  },
  buildWebLinks(args: Args) {
    const homeUrl = base(args);
    return {homeUrl,postUrl:args.postId ? homeUrl+postPath(args.postId) : null,
      tagUrl:args.tag ? homeUrl+listing(args.tag) : null,
      artistUrl:args.artist ? homeUrl+listing(args.artist) : null};
  },
};
export = {
  getInfo(): SiteInfo & {functions:string[],archetype:string} {
    const capabilities = Object.keys(methods);
    return {
      uuid:'ptilo.site.gelbooru',name:'Gelbooru',version:'1.2.1',iconUrl:'',
      describe:'Gelbooru',function:[],functions:capabilities,archetype:'booru',
      ptilo:{apiVersion:1,archetype:'booru',capabilities,contentTypes:['illustration','video'],navigation,
        sorts:['date_desc','date_asc','score_desc','updated_desc','random']},
    };
  },
  ...methods,
};
