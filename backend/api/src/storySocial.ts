import express from 'express';
import {FeedError,FeedServices} from './feedApi';
import {canSeeProfile,socialId} from './feedSocial';
export interface StorySocialServices {
  get(uid:string,id:string,highlight:boolean):Promise<any>;
  like(uid:string,id:string,wanted:boolean,highlight:boolean):Promise<any>;
  highlight(uid:string,id:string,title:string):Promise<any>;
  remove(uid:string,id:string):Promise<void>;
  list(owner:string):Promise<any[]>;
}
export function storyActive(story:any,now=Date.now()):boolean {
  const created=Number(story?.createdAt||0),expiry=Number(story?.expiresAt||created+86400000);
  return !!story&&!story.deleted&&!story.recalled&&Number.isFinite(expiry)&&created>0&&expiry>now;
}
export function ownedStoryPath(uid:string,story:any,bucket:string):string {
  let path=String(story.mediaPath||'').replace(/^firebase-storage:/,'');
  if(!path){try{const u=new URL(story.mediaUrl);if(u.origin!=='https://firebasestorage.googleapis.com'||!u.pathname.startsWith('/v0/b/'+bucket+'/o/'))throw Error();path=decodeURIComponent(u.pathname.slice(('/v0/b/'+bucket+'/o/').length));}catch{throw new FeedError(400,'Unsupported story media');}}
  if(!path.startsWith(`users/${uid}/stories/`)||path.split('/').length!==4||path.includes('..')||path.includes('\\')||!path.split('/')[3])throw new FeedError(403,'Not allowed');return path;
}
export function registerStorySocialRoutes(app:express.Express,services:FeedServices){
 const route=(fn:(req:express.Request,res:express.Response)=>Promise<void>)=>(req:express.Request,res:express.Response,next:express.NextFunction)=>{fn(req,res).catch(next);};
 const api=()=>{if(!services.stories)throw new FeedError(503,'Story could not be loaded');return services.stories;};
 app.get('/api/feed/stories/:id/social',route(async(req,res)=>{res.json(await api().get(res.locals.uid,socialId(req.params.id),false));}));
 app.put('/api/feed/stories/:id/like',route(async(req,res)=>{if(typeof req.body?.liked!=='boolean')throw new FeedError(400,'Invalid content');res.json(await api().like(res.locals.uid,socialId(req.params.id),req.body.liked,false));}));
 app.post('/api/feed/stories/:id/highlight',route(async(req,res)=>{const title=String(req.body?.title||'').trim().slice(0,40);res.json(await api().highlight(res.locals.uid,socialId(req.params.id),title));}));
 app.get('/api/feed/highlights/:id',route(async(req,res)=>{res.json(await api().get(res.locals.uid,socialId(req.params.id),true));}));
 app.put('/api/feed/highlights/:id/like',route(async(req,res)=>{if(typeof req.body?.liked!=='boolean')throw new FeedError(400,'Invalid content');res.json(await api().like(res.locals.uid,socialId(req.params.id),req.body.liked,true));}));
 app.delete('/api/feed/highlights/:id',route(async(req,res)=>{await api().remove(res.locals.uid,socialId(req.params.id));res.json({ok:true});}));
 app.get('/api/feed/profiles/:owner/highlights',route(async(req,res)=>{const owner=socialId(req.params.owner);if(!await canSeeProfile(services,res.locals.uid,owner))throw new FeedError(403,'This profile is private');res.json({highlights:await api().list(owner)});}));
}
