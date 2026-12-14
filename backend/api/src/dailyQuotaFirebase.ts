import type {Database} from 'firebase-admin/database';
import type {Firestore} from 'firebase-admin/firestore';
import type express from 'express';
import {DAILY_FREE_LIMITS,DailyFeature,DailyLimitError,claimDailyQuota,claimKey,dailyKey,dailySnapshot,normalizedDailyQuota,releaseDailyQuota} from './dailyQuota';

const validId=/^[a-zA-Z0-9_-]{1,180}$/;
export function firebaseDailyQuota(db:Firestore,rtdb:Database) {
  async function profile(uid:string) {
    const mirror=(await rtdb.ref(`store/users/${uid}`).get()).val();
    const user=mirror||(await db.collection('users').doc(uid).get()).data();
    if(!user)throw Object.assign(Error('Complete your profile first'),{statusCode:403});
    return user;
  }
  function premium(user:any,now:number) {
    const value=user.premiumExpiresAt;
    if(value===undefined||value===null||value==='')return user.isPremium===true;
    const expiry=typeof value==='number'?value:typeof value?.toMillis==='function'?Number(value.toMillis()):
      value?._seconds!==undefined||value?.seconds!==undefined?Number(value._seconds??value.seconds)*1000:Date.parse(String(value));
    return user.isPremium===true&&Number.isFinite(expiry)&&expiry>now;
  }
  const ref=(uid:string)=>rtdb.ref(`premiumDailyUsage/${uid}`);
  async function snapshot(uid:string,state?:any,knownUser?:any) {
    const now=Date.now(),user=knownUser||await profile(uid);
    if(premium(user,now))return dailySnapshot(null,now,true);
    const [usage,quick]=await Promise.all([state?Promise.resolve(state):ref(uid).get().then(value=>value.val()),rtdb.ref(`quickVideoMatch/dailyUsage/${dailyKey(now)}/${uid}/count`).get().then(value=>Number(value.val()||0))]);
    return dailySnapshot(usage,now,premium(user,now),quick);
  }
  async function claim(uid:string,feature:DailyFeature,operationId:string,resources:string[],owner='') {
    if(!validId.test(uid)||!validId.test(operationId)||!resources.length||resources.length>10||new Set(resources).size!==resources.length||resources.some(id=>typeof id!=='string'||!validId.test(id))||!Object.hasOwn(DAILY_FREE_LIMITS,feature))throw Object.assign(Error('Invalid quota operation'),{statusCode:400});
    if(feature==='stories'&&(!validId.test(owner)||owner===uid))throw Object.assign(Error('Invalid story author'),{statusCode:400});
    const now=Date.now(),user=await profile(uid);if(premium(user,now))return dailySnapshot(null,now,true);
    let denied:Error|null=null;
    const result=await ref(uid).transaction(current=>{
      denied=null;
      try{return claimDailyQuota(current,now,feature,operationId,resources,owner);}
      catch(error){denied=error as Error;return undefined;}
    },undefined,false);
    if(!result.committed)throw denied||Error('Quota could not be reserved');
    return snapshot(uid,result.snapshot.val(),user);
  }
  async function committed(uid:string,feature:DailyFeature,id:string) {
    if(feature==='calls')return (await rtdb.ref(`liveCalls/${id}`).get()).exists()||(await db.collection('calls').doc(id).get()).exists;
    if(feature==='posts')return (await db.collection('feed_posts').doc(id).get()).exists;
    if(feature==='messages')return (await rtdb.ref(`store/messages/${id}`).get()).exists()||(await db.collection('messages').doc(id).get()).exists;
    if(feature==='discovery')return (await rtdb.ref(`store/swipes/${id}`).get()).exists()||(await db.collection('swipes').doc(id).get()).exists;
    return true; // A played story is never refunded through an arbitrary client request.
  }
  async function release(uid:string,feature:DailyFeature,operationId:string) {
    if(!validId.test(uid)||!validId.test(operationId)||!Object.hasOwn(DAILY_FREE_LIMITS,feature))throw Object.assign(Error('Invalid quota operation'),{statusCode:400});
    const now=Date.now(),current=normalizedDailyQuota((await ref(uid).get()).val(),now),claim=current.claims[claimKey(feature,operationId)];
    if(claim&&!(await Promise.all(claim.resources.map(id=>committed(uid,feature,id)))).some(Boolean)) {
      await ref(uid).transaction(value=>releaseDailyQuota(value,now,feature,operationId),undefined,false);
    }
    return snapshot(uid);
  }
  return {snapshot,claim,release};
}
export function registerDailyQuotaRoutes(app:express.Express,service:ReturnType<typeof firebaseDailyQuota>,authenticate:(req:express.Request)=>Promise<string>) {
  const route=(handler:(req:express.Request,uid:string)=>Promise<any>)=>async(req:express.Request,res:express.Response)=>{
    res.setHeader('Cache-Control','private,no-store');
    try {const uid=await authenticate(req);if(!validId.test(uid))throw Error('AUTH_REQUIRED');res.json(await handler(req,uid));}
    catch(error:any){res.status(error instanceof DailyLimitError?402:error.message==='AUTH_REQUIRED'?401:Number(error.statusCode||503)).json({error:error.message,code:error.code,feature:error.feature});}
  };
  app.get('/api/premium/usage',route((_req,uid)=>service.snapshot(uid)));
  app.post('/api/premium/claim',route((req,uid)=>service.claim(uid,req.body?.feature,String(req.body?.operationId||''),Array.isArray(req.body?.resources)?req.body.resources:[],String(req.body?.owner||''))));
  app.post('/api/premium/release',route((req,uid)=>service.release(uid,req.body?.feature,String(req.body?.operationId||''))));
}
