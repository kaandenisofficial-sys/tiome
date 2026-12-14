import express from 'express';
import {FeedError,FeedPost,FeedServices} from './feedApi';

export type SocialCursor={time:number;id:string}|null;
export type SocialStats={postCount:number;matchCount:number;likeCount:number};
export interface FeedSocialServices {
  stats(owner:string):Promise<SocialStats>;
  invalidate(owner:string):void;
  profileLiked(viewer:string,owner:string):Promise<boolean>;
  listOwner(owner:string,type:string,cursor:SocialCursor,limit:number):Promise<FeedPost[]>;
  postLiked(viewer:string,id:string):Promise<boolean>;
  setPostLike(viewer:string,id:string,liked:boolean):Promise<FeedPost>;
}
const pattern=/^[a-zA-Z0-9_-]{1,180}$/;
export function socialId(value:any):string {const id=String(value||'');if(!pattern.test(id))throw new FeedError(400,'Invalid content');return id;}
export function socialCursor(value:any):SocialCursor {
  if(!value)return null;
  try{if(String(value).length>512)throw Error();const p=JSON.parse(Buffer.from(String(value),'base64url').toString());if(!Number.isSafeInteger(p.time)||p.time<=0)throw Error();return {time:p.time,id:socialId(p.id)};}
  catch{throw new FeedError(400,'Invalid page');}
}
export const socialNext=(post:FeedPost)=>Buffer.from(JSON.stringify({time:post.createdAt,id:post.id})).toString('base64url');
export async function canSeeProfile(services:FeedServices,viewer:string,owner:string,known?:any):Promise<boolean> {
  if(viewer===owner)return true;
  const profile=known||await services.profile(owner);
  return !!profile&&(profile.isDiscoveryHidden!==true||await services.areMatched(viewer,owner));
}
export async function visiblePost(services:FeedServices,viewer:string,post:FeedPost):Promise<FeedPost> {
  if(!await canSeeProfile(services,viewer,post.ownerUid))throw new FeedError(403,'This profile is private');
  const liked=services.social?await services.social.postLiked(viewer,post.id):false;
  return {...post,likeCount:Math.max(0,Number(post.likeCount||0)),liked};
}
export async function visibleFeedPage(services:FeedServices,uid:string,mine:boolean,cursor:SocialCursor,limit:number) {
  const posts:FeedPost[]=[];let next=cursor;
  const allowed=new Map<string,Promise<boolean>>();
  // Advance by scanned records, not visible records: private posts cannot trap pagination.
  for(let page=0;page<4;page++){
    const rows=await services.list(uid,mine,next,limit+1);
    for(let i=0;i<rows.length;i++){
      const p=rows[i];next={time:p.createdAt,id:p.id};
      if(!allowed.has(p.ownerUid))allowed.set(p.ownerUid,canSeeProfile(services,uid,p.ownerUid));
      if(await allowed.get(p.ownerUid))posts.push({...p,likeCount:Math.max(0,Number(p.likeCount||0)),liked:services.social?await services.social.postLiked(uid,p.id):false});
      if(posts.length===limit){const more=i<rows.length-1||rows.length===limit+1;return {posts,nextCursor:more?socialNext(p):'',hasMore:more};}
    }
    if(rows.length<limit+1)return {posts,nextCursor:'',hasMore:false};
  }
  return {posts,nextCursor:next?Buffer.from(JSON.stringify(next)).toString('base64url'):'',hasMore:!!next};
}
function safeProfile(owner:string,p:any,locked:boolean) {
  if(locked)return {id:owner,username:String(p.username||''),isDiscoveryHidden:true};
  const keys=['name','displayName','username','age','bio','photos','images','interests','gender','interestedIn','isPremium','isDiscoveryHidden','isFaceVerified','occupation','education','relationshipGoal'];
  const result:any={id:owner};for(const key of keys)if(p[key]!==undefined)result[key]=p[key];return result;
}
export function registerSocialRoutes(app:express.Express,services:FeedServices) {
  const route=(fn:(req:express.Request,res:express.Response)=>Promise<void>)=>(req:express.Request,res:express.Response,next:express.NextFunction)=>{fn(req,res).catch(next);};
  const social=()=>{if(!services.social)throw new FeedError(503,'Profile could not be loaded');return services.social;};
  app.get('/api/feed/profiles/:owner',route(async(req,res)=>{
    const uid=res.locals.uid,owner=socialId(req.params.owner),profile=await services.profile(owner);
    if(!profile)throw new FeedError(404,'Profile could not be loaded');
    const locked=!await canSeeProfile(services,uid,owner,profile);
    const stats=locked?{postCount:0,matchCount:0,likeCount:0}:await social().stats(owner);
    res.json({profile:safeProfile(owner,profile,locked),...stats,locked,privateProfile:profile.isDiscoveryHidden===true,
      matched:uid!==owner&&await services.areMatched(uid,owner),profileLiked:uid!==owner&&await social().profileLiked(uid,owner),
      highlights:locked?[]:await services.stories?.list(owner)||[]});
  }));
  app.get('/api/feed/profiles/:owner/posts',route(async(req,res)=>{
    const uid=res.locals.uid,owner=socialId(req.params.owner),type=String(req.query.type||'image');
    if(!['image','video','text','voice'].includes(type))throw new FeedError(400,'Invalid content');
    if(!await canSeeProfile(services,uid,owner))throw new FeedError(403,'This profile is private');
    const limit=Math.max(1,Math.min(10,Math.floor(Number(req.query.limit)||10))),rows=await social().listOwner(owner,type,socialCursor(req.query.cursor),limit+1);
    const posts=await Promise.all(rows.slice(0,limit).map(async p=>({...p,likeCount:Math.max(0,Number(p.likeCount||0)),liked:await social().postLiked(uid,p.id)})));
    res.json({posts,nextCursor:rows.length>limit?socialNext(posts[posts.length-1]):'',hasMore:rows.length>limit});
  }));
  app.put('/api/feed/posts/:id/like',route(async(req,res)=>{
    const id=socialId(req.params.id),uid=res.locals.uid;
    if(typeof req.body?.liked!=='boolean')throw new FeedError(400,'Invalid content');
    const post=await services.getPost(id);if(!post)throw new FeedError(410,'Content deleted');
    await visiblePost(services,uid,post);
    res.json(await social().setPostLike(uid,id,req.body.liked));
  }));
}
