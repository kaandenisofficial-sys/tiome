import type {Firestore} from 'firebase-admin/firestore';
import type {Database} from 'firebase-admin/database';
import type {Auth} from 'firebase-admin/auth';
import {TranslationError,TranslationServices} from './translationApi';
import {groqTranslate} from './translationGroq';

export function advanceTranslationQuota(current:any,uid:string,tokens:number,now=Date.now()){
  const day=Math.floor(now/86400000),minute=Math.floor(now/60000);
  const value=current?.day===day?{...current,users:{...current.users}}:{day,requests:0,tokens:0,users:{}};
  if(value.minute!==minute){value.minute=minute;value.minuteRequests=0;value.minuteTokens=0;}
  const user=value.users[uid]||{requests:0,minute,minuteRequests:0};
  if(user.minute!==minute){user.minute=minute;user.minuteRequests=0;}
  // Below Groq's shared Free plan caps; never auto-upgrade or switch to paid providers.
  if(value.requests>=900||value.tokens+tokens>180000||value.minuteRequests>=24||value.minuteTokens+tokens>7000||user.requests>=250||user.minuteRequests>=12)return null;
  value.requests++;value.tokens+=tokens;value.minuteRequests++;value.minuteTokens+=tokens;
  value.users[uid]={...user,requests:user.requests+1,minuteRequests:user.minuteRequests+1};return value;
}
export function firebaseTranslationServices(db:Firestore,rtdb:Database,auth:Auth):TranslationServices {
  return {
    authenticate:async token=>(await auth.verifyIdToken(token,true)).uid,
    profile:async uid=>(await db.collection('users').doc(uid).get()).data()||null,
    message:async id=>{
      const realtime=(await rtdb.ref(`store/messages/${id}`).get()).val();
      return realtime||(await db.collection('messages').doc(id).get()).data()||null;
    },
    reserve:async(uid,tokens)=>{
      const result=await rtdb.ref('server_translation_quota').transaction(value=>advanceTranslationQuota(value,uid,tokens)||undefined,undefined,false);
      if(!result.committed)throw new TranslationError(429,'translation_busy',60);
    },
    translate:groqTranslate,
  };
}
