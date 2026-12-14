import {createHash} from 'crypto';

export const DAILY_FREE_LIMITS = {calls:1, discovery:5, quickVideo:1, messages:5, stories:1, posts:3} as const;
export type DailyFeature = keyof typeof DAILY_FREE_LIMITS;
export type DailyClaim = {feature:DailyFeature; resources:string[]; cost:number; owner?:string};
export type DailyQuota = {day:string; used:Partial<Record<DailyFeature,number>>; claims:Record<string,DailyClaim>; storyOwner:string; revision:number};
export class DailyLimitError extends Error {
  readonly statusCode = 402;
  readonly code = 'daily_limit';
  constructor(readonly feature:DailyFeature) { super('Daily limit reached'); }
}
export function dailyKey(now:number) {
  const parts=new Intl.DateTimeFormat('en-CA',{timeZone:'Europe/Istanbul',year:'numeric',month:'2-digit',day:'2-digit'}).formatToParts(new Date(now));
  const fields=Object.fromEntries(parts.map(part=>[part.type,part.value]));
  return `${fields.year}-${fields.month}-${fields.day}`;
}
export function normalizedDailyQuota(raw:any,now:number):DailyQuota {
  const day=dailyKey(now);
  const used:DailyQuota['used']={};
  for(const feature of Object.keys(DAILY_FREE_LIMITS) as DailyFeature[]) used[feature]=raw?.day===day?Math.max(0,Math.min(DAILY_FREE_LIMITS[feature],Number(raw.used?.[feature])||0)):0;
  if(raw?.day!==day)return {day,used,claims:{},storyOwner:'',revision:0};
  return {day,used,claims:raw.claims&&typeof raw.claims==='object'?{...raw.claims}:{},storyOwner:String(raw.storyOwner||''),revision:Number(raw.revision)||0};
}
export function claimKey(feature:DailyFeature,operationId:string) {return createHash('sha256').update(`${feature}:${operationId}`).digest('hex');}
export function claimDailyQuota(raw:any,now:number,feature:DailyFeature,operationId:string,resources:string[],owner=''):DailyQuota {
  const state=normalizedDailyQuota(raw,now),key=claimKey(feature,operationId);
  const cost=resources.length;
  if(feature==='quickVideo')throw Error('Quick-video quota belongs to the matching transaction');
  if(!Number.isInteger(cost)||cost<1||cost>DAILY_FREE_LIMITS[feature])throw new DailyLimitError(feature);
  if(state.claims[key]) {
    if(JSON.stringify(state.claims[key].resources)!==JSON.stringify(resources)||state.claims[key].owner!== (owner||undefined))throw Error('Operation changed');
    return state;
  }
  // One other story author per day; replay and that author's next story are free.
  if(feature==='stories'&&owner&&state.storyOwner===owner)return state;
  if((state.used[feature]||0)+cost>DAILY_FREE_LIMITS[feature])throw new DailyLimitError(feature);
  state.used[feature]=(state.used[feature]||0)+cost;
  state.revision++;
  state.claims[key]={feature,resources,cost,...(owner?{owner}:{})};
  if(feature==='stories')state.storyOwner=owner;
  return state;
}
export function releaseDailyQuota(raw:any,now:number,feature:DailyFeature,operationId:string):DailyQuota {
  const state=normalizedDailyQuota(raw,now),key=claimKey(feature,operationId),claim=state.claims[key];
  if(!claim)return state;
  state.used[feature]=Math.max(0,(state.used[feature]||0)-claim.cost);
  delete state.claims[key];
  state.revision++;
  if(feature==='stories')state.storyOwner='';
  return state;
}
export function dailySnapshot(raw:any,now:number,premium:boolean,quickVideoUsed=0) {
  const state=normalizedDailyQuota(raw,now);
  state.used.quickVideo=Math.max(0,Math.min(1,quickVideoUsed));
  return {day:state.day,revision:state.revision,serverNow:now,resetsAt:new Date(`${state.day}T00:00:00+03:00`).getTime()+86_400_000,premium,
    storyOwner:state.storyOwner,limits:DAILY_FREE_LIMITS,
    remaining:Object.fromEntries(Object.keys(DAILY_FREE_LIMITS).map(feature=>[feature,premium?null:Math.max(0,DAILY_FREE_LIMITS[feature as DailyFeature]-(state.used[feature as DailyFeature]||0))]))};
}
