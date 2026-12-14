import express from 'express';
import {createHash} from 'crypto';
import {validateFeedMedia} from './feedMedia';
import {canSeeProfile,registerSocialRoutes,visibleFeedPage,visiblePost} from './feedSocial';
import type {FeedSocialServices} from './feedSocial';
import {registerStorySocialRoutes} from './storySocial';
import type {StorySocialServices} from './storySocial';
import {DailyLimitError} from './dailyQuota';
import type {firebaseDailyQuota} from './dailyQuotaFirebase';

export type FeedPost = {id:string;ownerUid:string;authorName:string;authorUsername:string;authorPhoto:string;
  text:string;type:string;mediaUrl:string;mediaPath:string;contentType:string;durationMs:number;uploadId:string;
  createdAt:number;updatedAt:number;version:number;likeCount?:number;liked?:boolean};
export type FeedUpload = {id:string;ownerUid:string;type:string;url:string;path:string;contentType:string;durationMs:number;createdAt:number;postId?:string;deleting?:boolean};
export interface FeedServices {
  quota?: ReturnType<typeof firebaseDailyQuota>;
  social?:FeedSocialServices;
  stories?:StorySocialServices;
  authenticate(token:string):Promise<string>;
  profile(uid:string):Promise<any>;
  list(uid:string,mine:boolean,cursor:{time:number;id:string}|null,limit:number):Promise<FeedPost[]>;
  getPost(id:string):Promise<FeedPost|null>;
  putPost(post:FeedPost,expectedVersion:number):Promise<void>;
  deletePost(post:FeedPost):Promise<void>;
  getUpload(id:string):Promise<FeedUpload|null>;
  saveUpload(uid:string,bytes:Buffer,media:ReturnType<typeof validateFeedMedia>):Promise<FeedUpload>;
  deleteUpload(upload:FeedUpload):Promise<void>;
  getStory(id:string):Promise<any>;
  areMatched(uid:string,to:string):Promise<boolean>;
  sendShares(messages:any[]):Promise<any[]>;
}
export class FeedError extends Error { constructor(public status:number,message:string) {super(message);} }
const idPattern=/^[a-zA-Z0-9_-]{1,180}$/;
function safeId(value:any) { const id=String(value||''); if (!idPattern.test(id)) throw new FeedError(400,'Invalid content'); return id; }
function cursorValue(value:any) {
  if (!value) return null;
  try {
    const text=String(value); if (text.length>512) throw Error();
    const parsed=JSON.parse(Buffer.from(text,'base64url').toString());
    if (!Number.isSafeInteger(parsed.time)||parsed.time<=0) throw Error();
    return {time:parsed.time,id:safeId(parsed.id)};
  } catch {throw new FeedError(400,'Invalid page');}
}
function encodeCursor(post:FeedPost) {return Buffer.from(JSON.stringify({time:post.createdAt,id:post.id})).toString('base64url');}

export function createFeedApp(services:FeedServices) {
  const app=express();
  app.use((req,res,next)=>{
    res.setHeader('Cache-Control','private,no-store');
    res.setHeader('Access-Control-Allow-Origin','*');
    res.setHeader('Access-Control-Allow-Headers','Authorization,Content-Type');
    res.setHeader('Access-Control-Allow-Methods','GET,POST,PUT,DELETE,OPTIONS');
    if(req.method==='OPTIONS') {res.sendStatus(204);return;} next();
  });
  app.use(async(req,res,next)=>{
    try {
      const token=String(req.header('Authorization')||'').match(/^Bearer\s+(.+)$/i)?.[1];
      if (!token) throw new FeedError(401,'Sign in again');
      const uid=await services.authenticate(token).catch(()=>{throw new FeedError(401,'Sign in again');});
      if (!idPattern.test(uid)) throw new FeedError(401,'Sign in again');
      res.locals.uid=uid;next();
    } catch(error) {next(error);}
  });
  app.use(express.json({limit:'16kb'}));
  const route=(handler:(req:express.Request,res:express.Response)=>Promise<any>)=>
    (req:express.Request,res:express.Response,next:express.NextFunction)=>{handler(req,res).catch(next);};
  registerSocialRoutes(app,services);
  registerStorySocialRoutes(app,services);
  app.get('/api/feed/posts',route(async(req,res)=>{
    const limit=Math.max(1,Math.min(20,Math.floor(Number(req.query.limit)||10)));
    res.json(await visibleFeedPage(services,res.locals.uid,req.query.mine==='true',cursorValue(req.query.cursor),limit));
  }));
  app.get('/api/feed/posts/:id',route(async(req,res)=>{
    const post=await services.getPost(safeId(req.params.id));
    if (!post) throw new FeedError(410,'Content deleted');
    res.json(await visiblePost(services,res.locals.uid,post));
  }));
  app.post('/api/feed/uploads',express.raw({type:()=>true,limit:'8mb'}),route(async(req,res)=>{
    const profile=await services.profile(res.locals.uid);
    if(!profile?.name&&!profile?.displayName) throw new FeedError(403,'Complete your profile first');
    const bytes=Buffer.isBuffer((req as any).rawBody)?(req as any).rawBody:req.body;
    let media:ReturnType<typeof validateFeedMedia>;
    try {media=validateFeedMedia(bytes,req.header('Content-Type')||'');}
    catch(error:any){throw new FeedError(400,error.message);}
    res.status(201).json(await services.saveUpload(res.locals.uid,bytes,media));
  }));
  app.delete('/api/feed/uploads/:id',route(async(req,res)=>{
    const upload=await services.getUpload(safeId(req.params.id));
    if(!upload){res.json({ok:true});return;}
    if(upload.ownerUid!==res.locals.uid||upload.postId) throw new FeedError(403,'Not allowed');
    await services.deleteUpload(upload);res.json({ok:true});
  }));
  async function buildPost(req:express.Request,uid:string,previous?:FeedPost):Promise<FeedPost> {
    const id=safeId(previous?.id||req.body?.id);
    if(!id.startsWith(`${uid}_`)) throw new FeedError(403,'Not allowed');
    const text=String(req.body?.text||'').trim();
    if(text.length>2000) throw new FeedError(400,'Text is too long');
    const uploadId=req.body?.uploadId===undefined?previous?.uploadId||'':String(req.body.uploadId||'');
    const upload=uploadId?await services.getUpload(safeId(uploadId)):null;
    if(uploadId&&(!upload||upload.deleting||upload.ownerUid!==uid||(upload.postId&&upload.postId!==id))) throw new FeedError(403,'Not allowed');
    if(!text&&!upload) throw new FeedError(400,'Add text or media');
    const profile=await services.profile(uid);
    if(!profile?.name&&!profile?.displayName) throw new FeedError(403,'Complete your profile first');
    const photos=Array.isArray(profile.photos)?profile.photos:(Array.isArray(profile.images)?profile.images:[]);
    const now=Date.now();
    return {id,ownerUid:uid,authorName:String(profile.displayName||profile.name).slice(0,80),
      authorUsername:String(profile.username||'').slice(0,80),authorPhoto:String(photos[0]||profile.photoURL||''),
      text,type:upload?.type||'text',mediaUrl:upload?.url||'',mediaPath:upload?.path||'',contentType:upload?.contentType||'',
      durationMs:upload?.durationMs||0,uploadId,createdAt:previous?.createdAt||now,updatedAt:now,version:(previous?.version||0)+1,likeCount:Math.max(0,Number(previous?.likeCount||0))};
  }
  app.post('/api/feed/posts',route(async(req,res)=>{
    const id=safeId(req.body?.id),uid=res.locals.uid;
    if(!id.startsWith(`${uid}_`)) throw new FeedError(403,'Not allowed');
    const existing=await services.getPost(id);
    if(existing){if(existing.ownerUid!==uid)throw new FeedError(403,'Not allowed');res.json(existing);return;}
    const post=await buildPost(req,uid);
    await services.quota?.claim(uid,'posts',id,[id]);
    try {await services.putPost(post,0);} catch(error) {await services.quota?.release(uid,'posts',id).catch(()=>{});throw error;}
    res.status(201).json(await visiblePost(services,uid,(await services.getPost(post.id))||post));
  }));
  app.put('/api/feed/posts/:id',route(async(req,res)=>{
    const previous=await services.getPost(safeId(req.params.id));
    if(!previous)throw new FeedError(410,'Content deleted');
    if(previous.ownerUid!==res.locals.uid)throw new FeedError(403,'Not allowed');
    if(Number(req.body?.version)!==previous.version)throw new FeedError(409,'Post changed. Refresh and try again.');
    const post=await buildPost(req,res.locals.uid,previous);
    await services.putPost(post,previous.version);
    if(previous.uploadId&&previous.uploadId!==post.uploadId){const old=await services.getUpload(previous.uploadId);if(old)await services.deleteUpload(old).catch(()=>{});}
    res.json(await visiblePost(services,res.locals.uid,(await services.getPost(post.id))||post));
  }));
  app.delete('/api/feed/posts/:id',route(async(req,res)=>{
    const post=await services.getPost(safeId(req.params.id));
    if(!post){res.json({ok:true});return;}
    if(post.ownerUid!==res.locals.uid)throw new FeedError(403,'Not allowed');
    await services.deletePost(post);
    if(post.uploadId){const upload=await services.getUpload(post.uploadId);if(upload)await services.deleteUpload(upload).catch(()=>{});}
    res.json({ok:true});
  }));
  async function sharedContent(kind:string,id:string,uid:string) {
    if(kind==='post'){const post=await services.getPost(id);if(!post)throw new FeedError(410,'Content deleted');return post;}
    if(kind==='highlight'){if(!services.stories)throw new FeedError(410,'Highlight not found');return services.stories.get(uid,id,true);}
    if(kind!=='story')throw new FeedError(400,'Invalid content');
    const story=await services.getStory(id);
    const expires=Number(story?.expiresAt||Number(story?.createdAt||0)+24*60*60*1000);
    if(!story||story.deleted||story.recalled||expires<=Date.now())throw new FeedError(410,'Story expired');
    return {...story,id,expiresAt:expires};
  }
  app.get('/api/feed/shared/:kind/:id',route(async(req,res)=>{
    const content=await sharedContent(req.params.kind,safeId(req.params.id),res.locals.uid);
    const owner=String(content.ownerUid||content.userId||'');if(owner&&!await canSeeProfile(services,res.locals.uid,owner))throw new FeedError(403,'This profile is private');
    res.json({kind:req.params.kind,content:req.params.kind==='post'?await visiblePost(services,res.locals.uid,content):content});
  }));
  app.post('/api/feed/share',route(async(req,res)=>{
    const uid=res.locals.uid,kind=String(req.body?.kind||''),id=safeId(req.body?.contentId),operationId=safeId(req.body?.operationId);
    if(!operationId.startsWith(`${uid}_`))throw new FeedError(403,'Not allowed');
    const recipients=[...new Set<string>((Array.isArray(req.body?.recipients)?req.body.recipients:[]).map(safeId))];
    if(!recipients.length||recipients.length>10||recipients.includes(uid))throw new FeedError(400,'Invalid recipients');
    // Validate ALL recipients before any chat write; never trust the client contact list.
    const checks=await Promise.all(recipients.map(to=>services.areMatched(uid,to)));
    if(checks.some(allowed=>!allowed))throw new FeedError(403,'Only matched users can receive shares');
    const content=await sharedContent(kind,id,uid),profile=await services.profile(uid);
    const owner=String(content.ownerUid||content.userId||'');
    if(owner&&(!await canSeeProfile(services,uid,owner)||(await Promise.all(recipients.map(to=>canSeeProfile(services,to,owner)))).some(v=>!v)))throw new FeedError(403,'This profile is private');
    if(!profile?.name&&!profile?.displayName)throw new FeedError(403,'Complete your profile first');
    const now=Date.now(),photos=profile.photos||profile.images||[];
    const messages=recipients.map(to=>({id:'share_'+createHash('sha256').update(`${operationId}|${to}`).digest('hex').slice(0,40),
      chatId:[uid,to].sort().join('_'),senderId:uid,receiverId:to,from:uid,to,
      senderName:String(profile.displayName||profile.name),senderPhoto:String(photos[0]||profile.photoURL||''),
      type:kind==='post'?'shared_post':'shared_story',text:'',sharedContentId:id,sharedContentKind:kind,
      sharedAuthorName:String(content.authorName||content.userName||''),sharedExpiresAt:kind==='story'?content.expiresAt:0,
      timestamp:now,serverUpdatedAt:now,read:false,delivered:false,deleted:false,recalled:false,
      mediaUrl:'',mediaPath:'',mediaContentType:'',mediaViewLimit:0,reactions:{}}));
    await services.quota?.claim(uid,'messages',operationId,messages.map(message=>message.id));
    try {res.json({ok:true,messages:await services.sendShares(messages)});} catch(error) {await services.quota?.release(uid,'messages',operationId).catch(()=>{});throw error;}
  }));
  app.use((error:any,_req:express.Request,res:express.Response,_next:express.NextFunction)=>{
    const status=error instanceof DailyLimitError?402:error instanceof FeedError?error.status:(error?.type==='entity.too.large'?413:error?.type==='entity.parse.failed'?400:503);
    res.status(status).json({error:status===503?'Feed could not be loaded. Please try again.':status===413?'Media size exceeds limit':error.message,code:error.code,feature:error.feature});
  });
  return app;
}
