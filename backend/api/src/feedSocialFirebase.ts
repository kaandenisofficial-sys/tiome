import {AggregateField,FieldPath,Firestore} from 'firebase-admin/firestore';
import {FeedError,FeedPost} from './feedApi';
import {FeedSocialServices,SocialStats} from './feedSocial';

const liked=(p:any)=>['like','liked','superlike','super_like','premium_like'].includes(String(p?.action||'').toLowerCase())||['liked','matched'].includes(String(p?.status||'').toLowerCase());
export function firebaseSocialServices(db:Firestore,profile:(uid:string)=>Promise<any>,matched:(a:string,b:string)=>Promise<boolean>):FeedSocialServices {
  const owned=(uid:string)=>db.collection('feed_posts_by_owner').doc(uid).collection('posts');
  const cache=new Map<string,{at:number;value:SocialStats}>();
  const service:FeedSocialServices={
    invalidate:uid=>{cache.delete(uid);},
    stats:async uid=>{
      const cached=cache.get(uid);if(cached&&Date.now()-cached.at<15_000)return cached.value;
      // Aggregate post counters on the server; never download every post to count them.
      const [posts,likes,outgoing,incoming,blockOut,blockIn]=await Promise.all([
        owned(uid).count().get(),owned(uid).aggregate({total:AggregateField.sum('likeCount')}).get(),
        db.collection('swipes').where('from','==',uid).select('from','to','action','status').get(),
        db.collection('swipes').where('to','==',uid).select('from','to','action','status').get(),
        db.collection('blocks').where('from','==',uid).select('to').get(),db.collection('blocks').where('to','==',uid).select('from').get(),
      ]);
      const blocked=new Set([...blockOut.docs.map(d=>String(d.data().to)),...blockIn.docs.map(d=>String(d.data().from))]);
      const sent=new Set(outgoing.docs.map(d=>d.data()).filter(p=>p.from===uid&&liked(p)).map(p=>String(p.to)));
      const received=new Set(incoming.docs.map(d=>d.data()).filter(p=>p.to===uid&&liked(p)).map(p=>String(p.from)));
      const value={postCount:Number(posts.data().count||0),likeCount:Math.max(0,Number(likes.data().total||0)),matchCount:[...sent].filter(id=>received.has(id)&&!blocked.has(id)&&id!==uid).length};
      if(cache.size>=128)cache.delete(cache.keys().next().value!);cache.set(uid,{at:Date.now(),value});return value;
    },
    profileLiked:async(viewer,owner)=>liked((await db.collection('swipes').doc(`${viewer}_${owner}`).get()).data()),
    listOwner:async(owner,type,cursor,limit)=>{
      let query=owned(owner).where('type','==',type).orderBy('createdAt','desc').orderBy(FieldPath.documentId(),'desc');
      if(cursor)query=query.startAfter(cursor.time,cursor.id);return (await query.limit(limit).get()).docs.map(d=>d.data() as FeedPost);
    },
    postLiked:async(viewer,id)=>(await db.collection('feed_posts').doc(id).collection('likes').doc(viewer).get()).exists,
    setPostLike:async(viewer,id,wanted)=>{
      const post=await db.runTransaction(async tx=>{
        const ref=db.collection('feed_posts').doc(id),current=(await tx.get(ref)).data() as FeedPost|undefined;
        if(!current)throw new FeedError(410,'Content deleted');
        const p=await profile(current.ownerUid);if(p?.isDiscoveryHidden===true&&viewer!==current.ownerUid&&!await matched(viewer,current.ownerUid))throw new FeedError(403,'This profile is private');
        const like=ref.collection('likes').doc(viewer),existing=await tx.get(like),before=existing.exists;
        const count=Math.max(0,Number(current.likeCount||0)+(before===wanted?0:wanted?1:-1));
        if(before!==wanted){if(wanted)tx.set(like,{uid:viewer,createdAt:Date.now()});else tx.delete(like);tx.update(ref,{likeCount:count});tx.update(owned(current.ownerUid).doc(id),{likeCount:count});}
        return {...current,likeCount:count,liked:wanted};
      });cache.delete(post.ownerUid);return post;
    },
  };return service;
}
