import type {SiteInfo, SiteNavigation} from 'ptilo-plugin-kit';
import {booruPage, booruPostId, booruArtist, booruSemanticTitle} from '../packages/booru-core/index';

type Args = {baseUrl: string; login?: string; apiKey?: string; cookie?: string;
  page?: number; query?: string; limit?: number; ratings?: string[]; sort?: string;
  range?: string; date?: string; postId?: string; artist?: string; tag?: string};
type Row = Record<string, any>;
const navigation = [{id:'home',views:[
  {id:'latest',method:'search'}, {id:'day',method:'popular'},
  {id:'week',method:'popular'}, {id:'month',method:'popular'},
]}] as const satisfies readonly SiteNavigation[];
const sorts: Record<string,string> = {date_desc:'',date_asc:'id_asc',score_desc:'score',
  popular_desc:'score',updated_desc:'updated',fav_desc:'favcount',random:'random'};
const ratings: Record<string,string> = {safe:'g',general:'g',sensitive:'s',questionable:'q',explicit:'e'};
const free = new Set(('status rating limit is id date age filesize filetype parent child md5 width height '+
  'duration mpixels ratio score upvote downvotes favcount embedded tagcount pixiv_id pixiv').split(' '));
const words = (value:unknown) => String(value ?? '').trim().split(/\s+/).filter(Boolean);
function tags(a:Args) {
  const parts = words(a.query);
  const order = sorts[a.sort || 'date_desc'];
  if (order && !parts.some(t=>/^(order|ordfav|ordvote|ordfavgroup|ordpool):/i.test(t))) parts.push('order:'+order);
  const mappedRatings = [...new Set((a.ratings || []).map(v=>ratings[v]).filter(Boolean))];
  if (mappedRatings.length > 0 && mappedRatings.length < 4 && !parts.some(t=>/^-?rating:/i.test(t))) {
    parts.push('rating:'+mappedRatings.join(','));
  }
  // Danbooru PostQuery.term_count excludes unlimited metatags. Account limits
  // vary, so the server decides for authenticated or complex expressions.
  if (!a.cookie && !(a.login && a.apiKey) && !/["()]/.test(parts.join(' '))) {
    const count = new Set(parts.map(t=>t.toLowerCase().replace(/^[-~]/,''))
      .filter(t=>!['and','or','not'].includes(t) && !(t.includes(':') && free.has(t.split(':')[0])))).size;
    if (count>2) return null;
  }
  return parts.join(' ');
}
function origin(a:Args) {
  const base = a.baseUrl.trim().replace(/\/+$/,'');
  if (!/^https?:\/\/[^/?#@\s]+(?:\/[^?#]*)?$/i.test(base)) throw Error('Invalid baseUrl');
  return base;
}
async function get(a:Args, path:string, params:Record<string,string|number>) {
  const headers:Record<string,string> = {
    Accept:'application/json',
    'User-Agent':'Ptilo/2.0.1 (+https://github.com/HibernalGlow/Ptilo)',
  };
  if(a.cookie) headers.Cookie = a.cookie;
  if(a.login && a.apiKey) { params.login = a.login; params.api_key = a.apiKey; }
  const q = Object.entries(params).map(([k,v])=>encodeURIComponent(k)+'='+encodeURIComponent(v)).join('&');
  const response = await fetch(origin(a)+path+(q?'?'+q:''), {method:'GET',headers});
  const data = await response.text();
  if (!response.ok) {
    if (response.status === 422 && /tag limit|too many tags|more than \d+ tags/i.test(data)) return null;
    throw Error('Danbooru HTTP '+response.status);
  }
  return JSON.parse(data);
}
function variantUrl(p:Row, preferred:string[]) {
  const variants = p?.media_asset?.variants;
  if (!Array.isArray(variants)) return '';
  for (const target of preferred) {
    const hit = variants.find((v:Row) => typeof v?.type === 'string' && v.type.toLowerCase() === target && typeof v?.url === 'string' && v.url.trim());
    if (hit) return String(hit.url).trim();
  }
  return '';
}
function mapPost(p:Row, a:Args) {
  const nativeId = booruPostId(p.id);
  const tagGroups:Record<string,string[]>={};
  for (const k of ['artist','copyright','character','general','meta']) {
    const values = words(p['tag_string_'+k]);
    if(values.length) tagGroups[k]=values;
  }
  const artist = booruArtist(tagGroups.artist ?? []);
  const originalUrl = p.file_url || '';
  const sampleUrl = p.large_file_url || variantUrl(p, ['sample', '720x720']) || '';
  const previewUrl = variantUrl(p, ['720x720', '360x360']) || p.preview_file_url || sampleUrl || originalUrl;
  const rating = ({g:'general',s:'sensitive',q:'questionable',e:'explicit'} as Row)[p.rating] || 'general';
  return {nativeId,sourceId:'danbooru',title:booruSemanticTitle(tagGroups.character ?? [], tagGroups.copyright ?? []),
    tags:words(p.tag_string),tagGroups,authorName:artist,authorNativeId:artist,
    uploaderName:p.uploader?.name || p.uploader_name || '',sourceUrl:origin(a)+'/posts/'+nativeId,originUrl:p.source || '',
    originalUrl,previewUrl,sampleUrl,pageUrls:originalUrl?[originalUrl]:[],
    primaryFileType:/^(mp4|webm|mov)$/i.test(p.file_ext)?'video':'image',
    rating,isR18:rating==='explicit',publishedAt:p.created_at,width:p.image_width,height:p.image_height,
    score:p.score,totalBookmarks:p.fav_count,md5:p.md5,fileSize:p.file_size,mediaHeaders:{Referer:origin(a)+'/'}};
}
const limitError = {errorCode:'tag_limit'};
async function list(a:Args, popular:boolean) {
  const page = booruPage(a.page);
  const limit = popular ? 20 : Math.min(100,Math.max(1,a.limit || 24));
  const query = popular ? '' : tags(a);
  if (query===null) return limitError;
  const rows = popular
    ? await get(a,'/explore/posts/popular.json',{page,scale:a.range || 'day',...(a.date?{date:a.date}:{})})
    : await get(a,'/posts.json',{page,limit,tags:query});
  if(rows===null) return limitError;
  if(!Array.isArray(rows)) throw Error('Invalid posts');
  return {items:rows.filter(p=>p?.id && (p.preview_file_url||p.large_file_url||p.file_url))
    .map(p=>mapPost(p,a)),page,hasNext:rows.length>=limit};
}
const methods={
  getNavigation:()=>({items:navigation}),
  search:(a:Args)=>list(a,false),
  popular:(a:Args)=>list(a,true),
  async getDetail(a:Args){
    const id=booruPostId(a.postId);
    const row=await get(a,'/posts/'+id+'.json',{
      only:[
        'id','file_url','large_file_url','preview_file_url','media_asset','file_ext','file_size','md5',
        'image_width','image_height','rating','score','fav_count','created_at','source',
        'tag_string','tag_string_artist','tag_string_character','tag_string_copyright',
        'tag_string_general','tag_string_meta','uploader[name]','uploader_name',
      ].join(','),
    });
    if(String(row?.id)!==id) throw Error('Unexpected post');
    return mapPost(row,a);
  },
  async autocomplete(a:Args){
    const q=a.query?.trim();
    if(!q) return {items:[]};
    const rows=await get(a,'/autocomplete.json',{'search[query]':q,'search[type]':'tag_query',limit:Math.min(30,a.limit||20)});
    return {items:rows.map((e:Row)=>({name:e.value||e.label,label:e.label||e.value,category:e.category,postCount:e.post_count}))};
  },
  buildWebLinks(a:Args){
    const base=origin(a);
    const tag=(s:string)=>base+'/posts?tags='+encodeURIComponent(s);
    return {homeUrl:base,postUrl:a.postId?base+'/posts/'+booruPostId(a.postId):null,
      tagUrl:a.tag?tag(a.tag):null,artistUrl:a.artist?tag(a.artist.replace(/^booru:[^:]+:/,'')):null};
  }
};
export = {
  getInfo():SiteInfo & {functions:string[]} {
    const capabilities=Object.keys(methods);
      return {uuid:'ptilo.site.danbooru',name:'Danbooru',version:'2.0.1',iconUrl:'',describe:'Danbooru',function:[],
      functions:capabilities,ptilo:{apiVersion:1,archetype:'booru',contentTypes:['illustration','video'],capabilities,navigation,
        sorts:['date_desc','date_asc','score_desc','updated_desc','fav_desc','random']}};
  }, ...methods
};
