import {createHash,randomUUID} from 'crypto';
import {Firestore,Timestamp} from 'firebase-admin/firestore';
import {FeedError,FeedServices} from './feedApi';
import {canSeeProfile} from './feedSocial';
import {ownedStoryPath,StorySocialServices,storyActive} from './storySocial';
export function firebaseStorySocialServices(db:Firestore,bucket:any,services:FeedServices):StorySocialServices {
 const social=db.collection('story_social'),highlights=db.collection('story_highlights'),index=(uid:string)=>db.collection('story_highlights_by_owner').doc(uid);
 const highlightId=(uid:string,id:string)=>'h_'+createHash('sha256').update(uid+'|'+id).digest('hex').slice(0,44);
 async function record(uid:string,id:string,highlight:boolean){
   const row=highlight?(await highlights.doc(id).get()).data():await services.getStory(id);
   if(!row||row.deleted||row.recalled)throw new FeedError(410,highlight?'Highlight not found':'Story expired');
   if(!highlight&&!storyActive(row))throw new FeedError(410,'Story expired');
   if(!await canSeeProfile(services,uid,String(row.userId||'')))throw new FeedError(403,'This profile is private');
   return {...row,id,isHighlight:highlight};
 }
 function publicStory(row:any,extra:any={}) {const keys=['id','userId','userName','userPhoto','mediaUrl','mediaContentType','type','text','createdAt','viewCount','isHighlight','highlightTitle'];const result:any={};for(const k of keys)if(row[k]!==undefined)result[k]=row[k];return {...result,mediaPath:'',expiresAt:row.isHighlight?0:Number(row.expiresAt||Number(row.createdAt)+86400000),...extra};}
 const api:StorySocialServices={
   list:async uid=>{const doc=(await index(uid).get()).data()||{};return Object.values(doc.items||{}).filter((r:any)=>r.userId===uid).slice(0,20).sort((a:any,b:any)=>b.highlightedAt-a.highlightedAt).map((r:any)=>publicStory(r));},
   get:async(uid,id,highlight)=>{const row=await record(uid,id,highlight),ref=highlight?highlights.doc(id):social.doc(id);const [counts,liked,stored]=await Promise.all([ref.get(),ref.collection('likes').doc(uid).get(),uid===row.userId&&!highlight?highlights.doc(highlightId(uid,id)).get():Promise.resolve(null)]);return publicStory(row,{likeCount:Number(counts.data()?.likeCount||0),liked:liked.exists,highlighted:!!stored?.exists});},
   like:async(uid,id,wanted,highlight)=>{
     const row=await record(uid,id,highlight),ref=highlight?highlights.doc(id):social.doc(id);
     const count=await db.runTransaction(async tx=>{const [current,like]=await Promise.all([tx.get(ref),tx.get(ref.collection('likes').doc(uid))]);if(highlight&&!current.exists)throw new FeedError(410,'Highlight not found');if(!highlight&&!storyActive(row))throw new FeedError(410,'Story expired');const before=like.exists,total=Math.max(0,Number(current.data()?.likeCount||0)+(before===wanted?0:wanted?1:-1));if(before!==wanted){if(wanted)tx.set(ref.collection('likes').doc(uid),{uid,likedAt:Date.now()});else tx.delete(ref.collection('likes').doc(uid));if(highlight)tx.update(ref,{likeCount:total});else tx.set(ref,{userId:row.userId,likeCount:total,expiresAt:Number(row.expiresAt||Number(row.createdAt)+86400000),expireAt:Timestamp.fromMillis(Number(row.expiresAt||Number(row.createdAt)+86400000))},{merge:true});}return total;});
     return publicStory(row,{likeCount:count,liked:wanted});
   },
   highlight:async(uid,id,title)=>{
     const story=await services.getStory(id);if(story?.userId!==uid)throw new FeedError(403,'Not allowed');if(!storyActive(story))throw new FeedError(410,'Story expired');
     const hid=highlightId(uid,id),ref=highlights.doc(hid),known=await ref.get();if(known.exists)return publicStory(known.data());
     // Claim one of twenty slots before copying media; retries share the deterministic id.
     await db.runTransaction(async tx=>{const snap=await tx.get(index(uid)),items=snap.data()?.items||{},pending=snap.data()?.pending||{};const livePending=Object.fromEntries(Object.entries(pending).filter(([,at])=>Number(at)>Date.now()-120000));if(!items[hid]&&!livePending[hid]&&Object.keys(items).length+Object.keys(livePending).length>=20)throw new FeedError(409,'Too many highlights');tx.set(index(uid),{items,pending:{...livePending,[hid]:Date.now()}},{merge:false});});
     const token=randomUUID();let destination:any;
     try {
       if(!['image','video'].includes(String(story.type)))throw new FeedError(400,'Unsupported story media');
       const path=ownedStoryPath(uid,story,bucket.name),source=bucket.file(path);const [metadata]=await source.getMetadata();
       if(Number(metadata.size||0)>30*1024*1024||!String(metadata.contentType||'').startsWith(story.type+'/'))throw new FeedError(400,'Unsupported story media');
       const ext=story.type==='video'?'mp4':'img',target=`users/${uid}/highlights/${hid}-${token}.${ext}`;destination=bucket.file(target);
       await source.copy(destination);await destination.setMetadata({contentType:metadata.contentType,cacheControl:'private,max-age=31536000,immutable',metadata:{firebaseStorageDownloadTokens:token,ownerUid:uid,kind:'highlight'}});
       const row={id:hid,userId:uid,userName:String(story.userName||''),userPhoto:String(story.userPhoto||''),type:story.type,mediaUrl:`https://firebasestorage.googleapis.com/v0/b/${bucket.name}/o/${encodeURIComponent(target)}?alt=media&token=${token}`,mediaPath:target,mediaContentType:metadata.contentType,text:String(story.text||''),createdAt:Number(story.createdAt),expiresAt:0,viewCount:0,likeCount:0,isHighlight:true,highlightTitle:title,highlightedAt:Date.now(),sourceStoryId:id};
       const committed=await db.runTransaction(async tx=>{const [latest,owner]=await Promise.all([tx.get(ref),tx.get(index(uid))]);const data=owner.data()||{},items=data.items||{},pending=data.pending||{};delete pending[hid];if(latest.exists){tx.set(index(uid),{items,pending});return latest.data();}if(Object.keys(items).length>=20)throw new FeedError(409,'Too many highlights');tx.set(ref,row);tx.set(index(uid),{items:{...items,[hid]:row},pending});return row;});
       if(committed.mediaPath!==row.mediaPath)await destination.delete({ignoreNotFound:true});return publicStory(committed);
     } catch(error){if(destination)await destination.delete({ignoreNotFound:true}).catch(()=>{});await db.runTransaction(async tx=>{const snap=await tx.get(index(uid)),data=snap.data()||{};const pending=data.pending||{};delete pending[hid];tx.set(index(uid),{...data,pending});}).catch(()=>{});throw error;}
   },
   remove:async(uid,id)=>{const row=await db.runTransaction(async tx=>{const [story,owner]=await Promise.all([tx.get(highlights.doc(id)),tx.get(index(uid))]);if(!story.exists)return null;const data=story.data()!;if(data.userId!==uid)throw new FeedError(403,'Not allowed');const ownerData=owner.data()||{},items=ownerData.items||{};delete items[id];tx.delete(highlights.doc(id));tx.set(index(uid),{...ownerData,items});return data;});if(row){await db.recursiveDelete(highlights.doc(id).collection('likes'));if(String(row.mediaPath).startsWith(`users/${uid}/highlights/`))await bucket.file(row.mediaPath).delete({ignoreNotFound:true});}},
 };return api;
}
export async function cleanupStorySocial(db:Firestore){const stale=await db.collection('story_social').where('expiresAt','<=',Date.now()).limit(40).get();for(const doc of stale.docs)await db.recursiveDelete(doc.ref);}
export async function deleteStorySocialAccount(db:Firestore,bucket:any,uid:string){const own=await db.collection('story_highlights_by_owner').doc(uid).get();for(const row of Object.values(own.data()?.items||{}) as any[]){if(row.userId!==uid)continue;await db.recursiveDelete(db.collection('story_highlights').doc(row.id));}await own.ref.delete();await bucket.deleteFiles({prefix:`users/${uid}/highlights/`});}
