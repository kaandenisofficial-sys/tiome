import {distanceBetween, geohashForLocation} from 'geofire-common';
import {accepts, genderOf, pointOf, preferenceOf} from './geo';

export const QUEUE_TTL=35_000, MATCH_DURATION=120_000, FREE_DAILY_LIMIT=1;
const object=(value:any):any=>value&&typeof value==='object'&&!Array.isArray(value)?{...value}:{};
const strings=(value:any):string[]=>Array.isArray(value)?value.filter(v=>typeof v==='string'&&v):[];
function millis(value:any):number {
  if(typeof value==='number')return value;
  if(typeof value?.toMillis==='function')return Number(value.toMillis());
  if(value?._seconds!==undefined||value?.seconds!==undefined)return Number(value._seconds??value.seconds)*1000;
  return Date.parse(String(value||''))||0;
}
export const activePremium=(record:any,now:number)=>!!record?.isPremium&&(!millis(record.premiumExpiresAt)||millis(record.premiumExpiresAt)>now);
export function dayKey(now:number):string {
  const parts=new Intl.DateTimeFormat('en-CA',{timeZone:'Europe/Istanbul',year:'numeric',month:'2-digit',day:'2-digit'}).formatToParts(now);
  const values=Object.fromEntries(parts.map(part=>[part.type,part.value]));
  return `${values.year}-${values.month}-${values.day}`;
}
export function videoProfile(uid:string,record:any,now:number):any {
  const photos=[...(Array.isArray(record.images)?record.images:[]),...(Array.isArray(record.photos)?record.photos:[]),record.photoURL]
    .filter(v=>typeof v==='string'&&v.trim()).filter((v,i,a)=>a.indexOf(v)===i).slice(0,4);
  return {id:uid,uid,name:String(record.displayName||record.name||'Tiome').slice(0,60),
    displayName:String(record.displayName||record.name||'Tiome').slice(0,60),username:String(record.username||'').slice(0,10),
    age:Number(record.age||18),bio:String(record.bio||'').slice(0,240),images:photos,photos,
    interests:strings(record.interests).slice(0,8),gender:record.gender,interestedIn:record.interestedIn||'Her İkisi',
    maxDistance:Number(record.maxDistance||100),isPremium:activePremium(record,now)};
}
export function waitingEntry(uid:string,record:any,blockedUserIds:string[],searchId:string,now:number,sessionExcludedUserIds:string[]=[]):any {
  const point=pointOf(record);if(!point||!genderOf(record.gender)||Number(record.age||18)<18)throw Error('Valid identity and GPS required');
  const entry:any={uid,status:'waiting',active:true,activeUntil:now+QUEUE_TTL,heartbeatAt:now,enqueuedAt:now,
    gender:genderOf(record.gender),preferredGender:preferenceOf(record.interestedIn),
    location:{...point,geohash:geohashForLocation([point.lat,point.lng],8)},profile:videoProfile(uid,record,now),
    blockedUserIds:[...new Set(blockedUserIds)],sessionExcludedUserIds:[...new Set(sessionExcludedUserIds)],isPremium:activePremium(record,now),searchId};
  if(record.premiumExpiresAt)entry.premiumExpiresAt=millis(record.premiumExpiresAt);
  return entry;
}
export function isWaiting(entry:any,now:number):boolean {
  const beat=Number(entry?.heartbeatAt||entry?.enqueuedAt||0);
  return entry?.status==='waiting'&&entry.active!==false&&Number.isFinite(beat)&&beat>0&&beat<=now+30_000&&
    now-beat<QUEUE_TTL&&!!pointOf(entry.location)&&!!genderOf(entry.profile?.gender)&&Number(entry.profile?.age||18)>=18;
}
export function compatible(first:any,second:any,now:number):boolean {
  return !!first?.uid&&!!second?.uid&&first.uid!==second.uid&&isWaiting(first,now)&&isWaiting(second,now)&&
    !strings(first.blockedUserIds).includes(second.uid)&&!strings(second.blockedUserIds).includes(first.uid)&&
    !strings(first.sessionExcludedUserIds).includes(second.uid)&&!strings(second.sessionExcludedUserIds).includes(first.uid)&&
    accepts(first.profile?.interestedIn,second.profile?.gender)&&accepts(second.profile?.interestedIn,first.profile?.gender);
  // Only this foreground matching session excludes peers. Permanent history/likes are not bans.
}
function clean(value:any,now:number):any {
  const root=object(value),queue=object(root.queue),sessions=object(root.sessions),assignments=object(root.assignments);
  for(const uid of Object.keys(queue))if(!isWaiting(queue[uid],now))delete queue[uid];
  for(const id of Object.keys(sessions)){
    const s=sessions[id];
    if(!s||s.status==='ended'||(Number(s.expiresAt||0)>0&&Number(s.expiresAt)<=now)||now-Number(s.updatedAt||s.createdAt||0)>300_000)delete sessions[id];
  }
  for(const uid of Object.keys(assignments)){
    const a=assignments[uid],s=sessions[a?.sessionId];
    if(!s||![s.callerUid,s.calleeUid].includes(uid)||!assignments[a.peerUid]||assignments[a.peerUid]?.sessionId!==a.sessionId)delete assignments[uid];
  }
  const cancelled=object(root.cancelledSearches);
  for(const uid of Object.keys(cancelled)){
    const ids=object(cancelled[uid]);for(const id of Object.keys(ids))if(Number(ids[id])<=now)delete ids[id];
    if(Object.keys(ids).length)cancelled[uid]=ids;else delete cancelled[uid];
  }
  const day=dayKey(now),daily=object(root.dailyUsage),today=object(daily[day]);
  return {...root,queue,sessions,assignments,cancelledSearches:cancelled,dailyUsage:{[day]:today}};
}
export function joinTransition(value:any,entry:any,now:number,sessionId:string):any {
  const root=clean(value,now),{queue,assignments,sessions}=root,day=dayKey(now),today=root.dailyUsage[day],uid=entry.uid;
  if(entry.searchId&&root.cancelledSearches[uid]?.[entry.searchId])return root;
  if(assignments[uid]){delete queue[uid];return root;}
  if(!entry.isPremium&&Number(today[uid]?.count||0)>=FREE_DAILY_LIMIT){delete queue[uid];return root;}
  queue[uid]={...entry,enqueuedAt:Number(queue[uid]?.enqueuedAt||now)};
  const candidate:any=Object.values(queue).filter((v:any)=>!assignments[v.uid]&&compatible(entry,v,now)&&
    (activePremium(v,now)||Number(today[v.uid]?.count||0)<FREE_DAILY_LIMIT))
    .sort((a:any,b:any)=>distance(entry,a)-distance(entry,b)||a.uid.localeCompare(b.uid))[0];
  if(!candidate)return root;
  const distanceKm=distance(entry,candidate),expiresAt=now+MATCH_DURATION;
  sessions[sessionId]={id:sessionId,callerUid:uid,calleeUid:candidate.uid,status:'matched',distanceKm,
    likes:{},mutualMatch:false,expiresAt,createdAt:now,updatedAt:now};
  for(const [self,peer,role] of [[entry,candidate,'caller'],[candidate,entry,'callee']]){
    assignments[self.uid]={sessionId,searchId:self.searchId||'',role,peerUid:peer.uid,peerProfile:peer.profile,distanceKm,status:'matched',
      likedByMe:false,likedByPeer:false,mutualMatch:false,expiresAt,createdAt:now};
    today[self.uid]={count:Math.max(0,Number(today[self.uid]?.count||0))+1,updatedAt:now};
    delete queue[self.uid];
  }
  return root;
}
function distance(first:any,second:any):number {
  const a=pointOf(first.location)!,b=pointOf(second.location)!;return distanceBetween([a.lat,a.lng],[b.lat,b.lng]);
}
export function leaveTransition(value:any,uid:string,requestedSession:string,searchId:string,now:number):any {
  const root=clean(value,now),{queue,assignments,sessions}=root;
  if(searchId)root.cancelledSearches[uid]={...object(root.cancelledSearches[uid]),[searchId]:now+QUEUE_TTL};
  // A delayed Leave for an old search/session must not erase its replacement.
  if(requestedSession&&assignments[uid]?.sessionId!==requestedSession)return root;
  if(searchId&&queue[uid]?.searchId&&queue[uid].searchId!==searchId)return root;
  if(searchId&&assignments[uid]?.searchId&&assignments[uid].searchId!==searchId)return root;
  const assignment=assignments[uid],id=requestedSession||assignment?.sessionId;
  if(id&&sessions[id]){
    const session=sessions[id];if(![session.callerUid,session.calleeUid].includes(uid))return root;
    delete assignments[session.callerUid];delete assignments[session.calleeUid];
    sessions[id]={...session,status:'ended',endedBy:uid,endedAt:now,updatedAt:now};
  }
  delete queue[uid];delete assignments[uid];return root;
}
