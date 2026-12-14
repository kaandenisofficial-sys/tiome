import {randomUUID} from 'crypto';
import {FieldPath,FieldValue,Firestore} from 'firebase-admin/firestore';
import type {Auth} from 'firebase-admin/auth';
import type {Database} from 'firebase-admin/database';
import {FeedError,FeedPost,FeedServices,FeedUpload} from './feedApi';
import {firebaseSocialServices} from './feedSocialFirebase';
import {firebaseStorySocialServices,cleanupStorySocial,deleteStorySocialAccount} from './storySocialFirebase';
import {firebaseDailyQuota} from './dailyQuotaFirebase';

export function firebaseFeedServices(db:Firestore,rtdb:Database,bucket:any,auth:Auth,mirror:(record:any)=>Promise<void>):FeedServices {
  const posts=db.collection('feed_posts'),uploads=db.collection('feed_uploads');
  const mine=(uid:string)=>db.collection('feed_posts_by_owner').doc(uid).collection('posts');
  const service:FeedServices = {
    quota:firebaseDailyQuota(db,rtdb),
    getStory:async id=>(await rtdb.ref(`store/stories/${id}`).get()).val()||(await db.collection('stories').doc(id).get()).data()||null,
    areMatched:async(uid,to)=>{
      if(uid===to)return false;
      const read=async(collection:string,id:string)=>(await rtdb.ref(`store/${collection}/${id}`).get()).val()||(await db.collection(collection).doc(id).get()).data();
      const [outgoing,incoming,blockOut,blockIn]=await Promise.all([read('swipes',`${uid}_${to}`),read('swipes',`${to}_${uid}`),
        db.collection('blocks').where('from','==',uid).where('to','==',to).limit(1).get(),
        db.collection('blocks').where('from','==',to).where('to','==',uid).limit(1).get()]);
      const liked=(s:any,from:string,target:string)=>s&&String(s.from||s.senderId||'')===from&&String(s.to||s.receiverId||'')===target&&
        (['like','liked','superlike','super_like','premium_like'].includes(String(s.action||'').toLowerCase())||['liked','matched'].includes(String(s.status||'').toLowerCase()));
      return liked(outgoing,uid,to)&&liked(incoming,to,uid)&&blockOut.empty&&blockIn.empty;
    },
    sendShares:async messages=>{
      const saved=[];
      for(const message of messages){
        const result=await rtdb.ref(`store/messages/${message.id}`).transaction(previous=>previous||message,undefined,false);
        const record=result.snapshot.val();
        if(record.senderId!==message.senderId||record.receiverId!==message.receiverId||record.sharedContentId!==message.sharedContentId||record.sharedContentKind!==message.sharedContentKind)throw new FeedError(409,'Post changed. Refresh and try again.');
        await mirror(record);saved.push(record);
      }
      return saved;
    },
    authenticate:async token=>(await auth.verifyIdToken(token)).uid,
    profile:async uid=>{
      const doc=await db.collection('users').doc(uid).get();
      if(doc.exists)return doc.data();
      return (await rtdb.ref(`store/users/${uid}`).get()).val();
    },
    list:async(uid,own,cursor,limit)=>{
      let query=(own?mine(uid):posts).orderBy('createdAt','desc').orderBy(FieldPath.documentId(),'desc');
      if(cursor)query=query.startAfter(cursor.time,cursor.id);
      return (await query.limit(limit).get()).docs.map(doc=>doc.data() as FeedPost);
    },
    getPost:async id=>(await posts.doc(id).get()).data() as FeedPost||null,
    getUpload:async id=>(await uploads.doc(id).get()).data() as FeedUpload||null,
    putPost:async(post,expectedVersion)=>{
      await db.runTransaction(async tx=>{
        const ref=posts.doc(post.id),existing=(await tx.get(ref)).data() as FeedPost|undefined;
        if((existing?.version||0)!==expectedVersion)throw new FeedError(409,'Post changed. Refresh and try again.');
        if(existing&&existing.ownerUid!==post.ownerUid)throw new FeedError(403,'Not allowed');
        const uploadRef=post.uploadId?uploads.doc(post.uploadId):null;
        const upload=uploadRef?(await tx.get(uploadRef)).data() as FeedUpload|undefined:null;
        if(uploadRef&&(!upload||upload.deleting||upload.ownerUid!==post.ownerUid||(upload.postId&&upload.postId!==post.id)))throw new FeedError(403,'Not allowed');
        // Publish both indexes and bind the attachment in the same transaction.
        const saved={...post,likeCount:Math.max(0,Number(existing?.likeCount||post.likeCount||0))};
        tx.set(ref,saved);tx.set(mine(post.ownerUid).doc(post.id),saved);
        if(uploadRef)tx.update(uploadRef,{postId:post.id,expiresAt:FieldValue.delete()});
      });
      service.social?.invalidate(post.ownerUid);
    },
    deletePost:async post=>{
      await db.runTransaction(async tx=>{
        const ref=posts.doc(post.id),current=(await tx.get(ref)).data() as FeedPost|undefined;
        if(!current)return;
        if(current.ownerUid!==post.ownerUid)throw new FeedError(403,'Not allowed');
        if(current.version!==post.version)throw new FeedError(409,'Post changed. Refresh and try again.');
        tx.delete(ref);tx.delete(mine(post.ownerUid).doc(post.id));
        if(current.uploadId)tx.update(uploads.doc(current.uploadId),{postId:'',expiresAt:Date.now()});
      });
      service.social?.invalidate(post.ownerUid);
      await db.recursiveDelete(posts.doc(post.id).collection('likes'));
    },
    saveUpload:async(uid,bytes,media)=>{
      const id=randomUUID(),token=randomUUID(),extension=media.type==='image'?({ 'image/jpeg':'jpg','image/png':'png','image/webp':'webp'}[media.contentType]):media.type==='video'?'mp4':'m4a';
      const path=`users/${uid}/posts/${id}.${extension}`;
      const file=bucket.file(path);
      await file.save(bytes,{resumable:false,metadata:{contentType:media.contentType,cacheControl:'private,max-age=31536000,immutable',metadata:{firebaseStorageDownloadTokens:token}}});
      const upload:FeedUpload={id,ownerUid:uid,type:media.type,url:`https://firebasestorage.googleapis.com/v0/b/${bucket.name}/o/${encodeURIComponent(path)}?alt=media&token=${token}`,path,contentType:media.contentType,durationMs:media.durationMs,createdAt:Date.now()};
      try{await uploads.doc(id).set({...upload,expiresAt:Date.now()+24*60*60*1000});}
      catch(error){await file.delete({ignoreNotFound:true}).catch(()=>{});throw error;}
      return upload;
    },
    deleteUpload:async upload=>{
      // Never delete a media object still referenced by a committed post.
      const allowed=await db.runTransaction(async tx=>{
        const ref=uploads.doc(upload.id),current=(await tx.get(ref)).data() as FeedUpload|undefined;
        if(!current)return false;
        if(current.ownerUid!==upload.ownerUid)throw new FeedError(403,'Not allowed');
        if(current.postId){const post=(await tx.get(posts.doc(current.postId))).data() as FeedPost|undefined;if(post?.uploadId===upload.id)return false;}
        tx.update(ref,{postId:'',expiresAt:Date.now(),deleting:true});return true;
      });
      if(allowed){await bucket.file(upload.path).delete({ignoreNotFound:true});await uploads.doc(upload.id).delete();}
    },
  };
  service.social=firebaseSocialServices(db,service.profile,service.areMatched);
  service.stories=firebaseStorySocialServices(db,bucket,service);
  return service;
}

export async function deleteFeedAccount(db:Firestore,bucket:any,uid:string) {
  const owned=db.collection('feed_posts_by_owner').doc(uid).collection('posts');
  while(true){const page=await owned.limit(40).get();if(page.empty)break;const batch=db.batch();for(const doc of page.docs){const post=doc.data() as FeedPost;if(post.mediaPath)await bucket.file(post.mediaPath).delete({ignoreNotFound:true});await db.recursiveDelete(db.collection('feed_posts').doc(post.id).collection('likes'));if(post.uploadId)batch.delete(db.collection('feed_uploads').doc(post.uploadId));batch.delete(db.collection('feed_posts').doc(post.id));batch.delete(doc.ref);}await batch.commit();}
  await bucket.deleteFiles({prefix:`users/${uid}/posts/`});
  await deleteStorySocialAccount(db,bucket,uid);
}

export async function cleanupFeedUploads(db:Firestore,bucket:any) {
  await cleanupStorySocial(db);
  const stale=await db.collection('feed_uploads').where('expiresAt','<=',Date.now()).limit(40).get();
  for(const doc of stale.docs){
    const upload=await db.runTransaction(async tx=>{
      const current=(await tx.get(doc.ref)).data();
      if(!current||Number(current.expiresAt||Infinity)>Date.now())return null;
      if(current.postId){const post=(await tx.get(db.collection('feed_posts').doc(current.postId))).data();if(post?.uploadId===current.id){tx.update(doc.ref,{expiresAt:FieldValue.delete()});return null;}}
      tx.update(doc.ref,{deleting:true});return current as FeedUpload;
    });
    if(upload){await bucket.file(upload.path).delete({ignoreNotFound:true});await doc.ref.delete();}
  }
}
