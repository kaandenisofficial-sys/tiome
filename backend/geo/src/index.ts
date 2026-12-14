import express from 'express';
import * as admin from 'firebase-admin';
import {getFirestore} from 'firebase-admin/firestore';
import * as functions from 'firebase-functions/v1';
import {randomUUID} from 'crypto';
import {distanceBetween} from 'geofire-common';
import {INDEX,QUERY_SIZE,pointOf,projection,fingerprint,newSearch,searchPage,publicCard,accepts,genderOf,quickVideoEligible,quickVideoLocation} from './geo';
import {GeoLeaseBusyError,withGeoLease} from './geoLease';
import {waitingEntry,joinTransition,leaveTransition,dayKey,FREE_DAILY_LIMIT} from './quick-video';
const REGION='europe-west1',PROJECT=process.env.GCLOUD_PROJECT||process.env.GOOGLE_CLOUD_PROJECT||process.env.TIOME_FIREBASE_PROJECT_ID||process.env.FIREBASE_PROJECT_ID||'demo-tiome';
const URL=process.env.TIOME_FIREBASE_DATABASE_URL||process.env.FIREBASE_DATABASE_URL||`https://${PROJECT}-default-rtdb.firebaseio.com`;
if(!admin.apps.length)admin.initializeApp({databaseURL:URL});
const rtdb=admin.database(),firestore=getFirestore(process.env.FIRESTORE_DATABASE_ID||'(default)');
const app=express();app.use(express.json({limit:'256kb'}));
const safe=(uid:string)=>uid.replace(/[.#$/\[\]]/g,'_');
const userRef=(uid:string)=>rtdb.ref(`store/users/${safe(uid)}`);
export async function readUser(uid:string) {
  const cached=(await userRef(uid).get()).val();if(cached)return {...cached,id:uid};
  const doc=await firestore.collection('users').doc(uid).get();return doc.exists?{...doc.data(),id:uid}:null;
}
async function actor(req:any) {
  const token=String(req.headers.authorization||'').match(/^Bearer (.+)$/)?.[1];
  if(!token)throw Object.assign(Error('Google session required'),{status:401});
  const decoded=await admin.auth().verifyIdToken(token);return decoded.uid;
}
export async function syncGeoUser(uid:string,rtdbOnly=false) {
  return withGeoLease(rtdb.ref(`geoDiscoveryLocks/${safe(uid)}`),async()=>{
    // A deleted RTDB profile must disappear from the index, even during a delayed Firestore deletion.
    const current=rtdbOnly?(await userRef(uid).get()).val():await readUser(uid);
    const record=current?{...current,id:uid}:null,next=projection(uid,record),ref=rtdb.ref(`geoDiscoveryPointers/${safe(uid)}`),previous=(await ref.get()).val();
    if(!previous&&!next || previous?.key===next?.key&&previous?.gender===next?.gender&&
      previous?.value?.lat===next?.value?.lat&&previous?.value?.lng===next?.value?.lng&&
      previous?.value?.preference===next?.value?.preference)return false;
    const patch:any={};if(previous?.key)patch[`${INDEX}/${previous.gender}/${previous.key}`]=null;
    if(next)patch[`${INDEX}/${next.gender}/${next.key}`]=next.value;
    patch[`geoDiscoveryPointers/${safe(uid)}`]=next;
    await rtdb.ref().update(patch);
    const waiting=(await rtdb.ref(`quickVideoMatch/queue/${safe(uid)}`).get()).val();
    if(waiting?.status==='waiting'&&record&&pointOf(record))await rtdb.ref(`quickVideoMatch/queue/${safe(uid)}`).transaction((value:any)=>
      value?.status==='waiting'?{...value,location:pointOf(record),profile:{...value.profile,gender:record.gender,
        interestedIn:record.interestedIn,maxDistance:record.maxDistance||50}}:undefined);
    return true;
  });
}
const handler=(fn:(req:any,res:any)=>Promise<any>)=>async(req:any,res:any)=>{
  try{res.set('Cache-Control','no-store');await fn(req,res);}
  catch(e:any){
    const status=e.status|| (String(e.code||'').startsWith('auth/')?401:500);
    const error=status===401?'Google session required':status===503?'Retry this request':
      status===400||status===404?String(e.message||'Invalid request'):'Service temporarily unavailable';
    functions.logger.warn('Geo API request failed',{path:req.path,status,code:String(e.code||''),reason:String(e.message||'').slice(0,160)});
    res.status(status).json({error});
  }
};
app.get('/health',(_req,res)=>res.json({ok:true,version:'geo-v3'}));
app.post('/api/location/foreground',handler(async(req,res)=>{
  const uid=await actor(req),point=pointOf(req.body);if(!point)throw Object.assign(Error('Invalid GPS'),{status:400});
  const result=await withGeoLease(rtdb.ref(`geoLocationLocks/${safe(uid)}`),async()=>{
    const current:any=await readUser(uid);if(!current)throw Object.assign(Error('Profile missing'),{status:404});
    const previous=pointOf(current),measuredAt=Math.min(Number(req.body.measuredAt)||Date.now(),Date.now()+30_000);
    if(Number(current.location?.measuredAt||0)>measuredAt)return {changed:false,accepted:false};
    if(previous&&previous.lat===point.lat&&previous.lng===point.lng)return {changed:false,accepted:true};
    const location:any={...point,measuredAt,source:'foreground-device'};
    if(Number.isFinite(req.body.accuracyMeters)&&req.body.accuracyMeters>=0)location.accuracyMeters=req.body.accuracyMeters;
    const now=Date.now(),patch={location,lat:point.lat,lng:point.lng,latitude:point.lat,longitude:point.lng,locationUpdatedAt:now,serverUpdatedAt:now};
    // Partial writes only: never replay chat levels, subscription flags or an old full profile.
    await firestore.collection('users').doc(uid).set(patch,{merge:true});
    const mirror=await userRef(uid).get();
    if(mirror.exists())await userRef(uid).update(patch);
    else await userRef(uid).transaction((value:any)=>({...(value||current),...patch,id:uid,uid}),undefined,false);
    return {changed:true,accepted:true};
  });
  await syncGeoUser(uid);res.json(result);
}));
app.post('/api/discovery/page',handler(async(req,res)=>{
  const uid=await actor(req),viewer:any=await readUser(uid);
  if(!viewer||!pointOf(viewer))throw Object.assign(Error('Valid GPS required'),{status:400});
  // Repair the viewer's index entry on a fresh page. A concurrent update can finish independently of this read.
  if (!req.body.cursor) {
    try { await syncGeoUser(uid); }
    catch (error) { if (!(error instanceof GeoLeaseBusyError)) throw error; }
  }
  const limit=Math.max(1,Math.min(10,Math.floor(Number(req.body.limit)||10)));
  const excluded=new Set<string>((Array.isArray(req.body.excludedIds)?req.body.excludedIds:[]).filter((v:any)=>typeof v==='string').slice(0,2000));
  const result=await withGeoLease(rtdb.ref(`geoDiscoveryPageLocks/${safe(uid)}`),async()=>{
    if (res.destroyed) return;
    const ref=rtdb.ref(`geoDiscoverySessions/${safe(uid)}`);let state=(await ref.get()).val();
    const now=Date.now();
    if(!state||state.version!==1||state.expiresAt<now||state.fingerprint!==fingerprint(viewer)||String(req.body.cursor||'')!==state.cursor)
      state=newSearch(viewer,randomUUID(),now);
    state.pending=state.pending||[];state.heap=state.heap||[];state.emitted=state.emitted||{};
    const page=await searchPage(state,viewer,limit,excluded,async cell=>{
      let query=rtdb.ref(`${INDEX}/${cell.gender}`).orderByKey().endAt(cell.prefix+'\uf8ff');
      if(cell.after)query=query.startAfter(cell.after);else if(cell.prefix)query=query.startAt(cell.prefix);
      const values=(await query.limitToFirst(QUERY_SIZE+1).get()).val()||{};
      return Object.entries(values).map(([key,value])=>({key,value}));
    });
    const profiles=[];
    for(const entry of page.entries){
      // The small geo index locates candidates. Full profile downloads are restricted to the requested 10 or 1.
      const record:any=await readUser(entry.uid),target=pointOf(record);
      if(!record||!target||!projection(entry.uid,record)||!accepts(viewer.interestedIn,record.gender)||!accepts(record.interestedIn,viewer.gender))continue;
      const [swipe,forwardBlock,reverseBlock]=await Promise.all([
        rtdb.ref(`store/swipes/${safe(uid+'_'+entry.uid)}`).get(),rtdb.ref(`store/blocks/${safe(uid+'_'+entry.uid)}`).get(),rtdb.ref(`store/blocks/${safe(entry.uid+'_'+uid)}`).get()]);
      if(swipe.exists()||forwardBlock.exists()||reverseBlock.exists())continue;
      const distance=distanceBetween([pointOf(viewer)!.lat,pointOf(viewer)!.lng],[target.lat,target.lng]);
      if(!viewer.globalDiscoveryEnabled&&distance>Number(viewer.maxDistance||50))continue;
      profiles.push(publicCard(record,distance));
    }
    if (res.destroyed) return;
    state.expiresAt=now+15*60_000;await ref.set(state);
    return {profiles:profiles.sort((a,b)=>a.distanceKm-b.distanceKm),cursor:state.cursor,endReached:page.endReached,
      indexed:true,profileReads:page.entries.length,metadataReads:page.metadataRead};
  }, {waitMs:5_000,holdMs:65_000});
  if (result && !res.destroyed) res.json(result);
}));
for(const action of ['join','heartbeat'])app.post(`/api/quick-video/${action}`,handler(async(req,res)=>{
  const uid=await actor(req);let record:any=await readUser(uid);
  if(req.body.uid&&req.body.uid!==uid)return res.status(403).json({error:'Google session does not match the requested user'});
  if(!record)throw Object.assign(Error('Complete your Tiome profile first'),{status:404});
  // Discovery cards require a photo and a completed public profile. An active
  // video participant only needs a saved adult gender and valid foreground GPS.
  if(!genderOf(record.gender)){
    const doc=await firestore.collection('users').doc(uid).get();
    if(doc.exists)record={...record,...doc.data(),id:uid};
  }
  if(!quickVideoEligible(record))
    throw Object.assign(Error('Complete your gender and age settings first'),{status:400});
  const point=quickVideoLocation(record);
  if(!point)throw Object.assign(Error('Allow precise location to start nearby video matching'),{status:400});
  // Read only this participant's indexed block records, not the entire user pool.
  const blockSnapshots=await Promise.all(['from','to'].map(field=>rtdb.ref('store/blocks').orderByChild(field).equalTo(uid).get()));
  const blocked=new Set<string>((Array.isArray(req.body.blockedUserIds)?req.body.blockedUserIds:[]).filter((v:any)=>typeof v==='string').slice(0,200));
  for(const snapshot of blockSnapshots)for(const value of Object.values(snapshot.val()||{}) as any[]){
    if(value.from===uid&&value.to)blocked.add(value.to);if(value.to===uid&&value.from)blocked.add(value.from);
  }
  const searchId=/^[a-zA-Z0-9_-]{1,80}$/.test(req.body.searchId||'')?req.body.searchId:'';
  const sessionPeers=Array.isArray(req.body.sessionExcludedUserIds)?req.body.sessionExcludedUserIds:[];
  if(sessionPeers.length>4096)return res.status(400).json({error:'Stop and restart video matching to clear session history'});
  const excluded=sessionPeers.filter((v:any)=>typeof v==='string'&&/^[a-zA-Z0-9_-]{1,128}$/.test(v));
  const now=Date.now(),entry=waitingEntry(uid,{...record,location:point},[...blocked],searchId,now,excluded);
  // Atomic pairing remains on the existing RTDB contract. Like/Match and call
  // signaling stay compatible; no history downloads or second HTTP server hop.
  const transaction=await rtdb.ref('quickVideoMatch').transaction(value=>joinTransition(value,entry,now,randomUUID()),undefined,false);
  const root=transaction.snapshot.val()||{},assignment=root.assignments?.[uid]||null,usedToday=Number(root.dailyUsage?.[dayKey(now)]?.[uid]?.count||0);
  if(searchId&&root.cancelledSearches?.[uid]?.[searchId])return res.json({ok:true,waiting:false,stopped:true,assignment:null});
  if(!assignment&&!entry.isPremium&&usedToday>=FREE_DAILY_LIMIT)return res.status(429).json({
    error:'Daily video matching limit reached',code:'daily_limit',feature:'quickVideo',limitReached:true,dailyLimit:FREE_DAILY_LIMIT,usedToday});
  res.json({ok:true,waiting:!assignment,assignment,dailyLimit:entry.isPremium?null:FREE_DAILY_LIMIT,usedToday,
    remainingToday:entry.isPremium?null:Math.max(0,FREE_DAILY_LIMIT-usedToday)});
}));
app.post('/api/quick-video/leave',handler(async(req,res)=>{
  const uid=await actor(req),sessionId=String(req.body.sessionId||'');
  const searchId=/^[a-zA-Z0-9_-]{1,80}$/.test(req.body.searchId||'')?req.body.searchId:'';
  const now=Date.now();
  await rtdb.ref('quickVideoMatch').transaction(value=>leaveTransition(value,uid,sessionId,searchId,now),undefined,false);
  res.json({ok:true});
}));
export const tiomeGeoApi=functions.region(REGION).runWith({memory:'256MB',timeoutSeconds:60}).https.onRequest(app);
export const syncGeoDiscoveryProfile=functions.region(REGION).database
  .instance(process.env.GEO_RTDB_INSTANCE||`${PROJECT}-default-rtdb`).ref('/store/users/{uid}').onWrite(async(change,context)=>{
    const before=projection(context.params.uid,change.before.val()),after=projection(context.params.uid,change.after.val());
    // Presence/quotas/accuracy-only updates do not reread or rewrite the spatial index.
    if(JSON.stringify(before)===JSON.stringify(after))return null;
    for(let attempt=0;attempt<3;attempt++){
      try{await syncGeoUser(context.params.uid,true);return null;}
      catch(e:any){
        if(attempt===2){functions.logger.warn('Geo projection event could not be synchronized',{code:String(e.status||e.code||'unavailable')});return null;}
        await new Promise(resolve=>setTimeout(resolve,attempt===0?250:750));
      }
    }
    return null;
  });
