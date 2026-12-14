import {distanceBetween, geohashForLocation} from 'geofire-common';
export const ALPHABET='0123456789bcdefghjkmnpqrstuvwxyz';
export const INDEX='geoDiscoveryV1';
export const QUERY_SIZE=32, QUERY_BUDGET=16;
export function pointOf(value:any) {
  if(value?.location){const nested=pointOf(value.location);if(nested)return nested;}
  const source=value||{};
  const lat=source.lat??source.latitude, lng=source.lng??source.longitude??source.lon;
  if (lat===null||lat===undefined||lng===null||lng===undefined||String(lat).trim()===''||String(lng).trim()===''||
    typeof lat==='boolean'||typeof lng==='boolean') return null;
  const a=Number(lat),b=Number(lng);
  return Number.isFinite(a)&&Number.isFinite(b)&&Math.abs(a)<=90&&Math.abs(b)<=180 ? {lat:a,lng:b} : null;
}
export function genderOf(value:any):string {
  const s=String(value||'').trim().toLocaleLowerCase('tr-TR').replace(/ı/g,'i');
  return ['kadın','kadin','female','woman','women'].includes(s)?'female':['erkek','male','man','men'].includes(s)?'male':'';
}
export function preferenceOf(value:any):string {return genderOf(value)||'all';}
export function accepts(preference:any,gender:any):boolean {return preferenceOf(preference)==='all'||preferenceOf(preference)===genderOf(gender);}
export function quickVideoEligible(record:any):boolean {
  return !!genderOf(record?.gender)&&Number(record?.age||18)>=18;
}
export function quickVideoLocation(record:any) {
  return pointOf(record);
}
export function projection(uid:string,record:any) {
  const point=pointOf(record),gender=genderOf(record?.gender);
  const photos=[...(Array.isArray(record?.images)?record.images:[]),...(Array.isArray(record?.photos)?record.photos:[])].filter((v:any)=>typeof v==='string'&&v.trim());
  if(!uid||!point||!gender||record?.isDiscoveryHidden||record?.onboardingCompleted===false||Number(record?.age||18)<18||
    (!photos.length&&!record?.photoURL))return null;
  const value={uid,...point,gender,preference:preferenceOf(record.interestedIn)};
  const key=`${geohashForLocation([point.lat,point.lng],9)}_${uid.replace(/[.#$/\[\]]/g,'_')}`;
  return {gender,key,value};
}
export function cellBounds(prefix:string) {
  let south=-90,north=90,west=-180,east=180,longitude=true;
  for(const character of prefix)for(let bit=4;bit>=0;bit--){
    const one=(ALPHABET.indexOf(character)&(1<<bit))!==0;
    if(longitude){const mid=(west+east)/2;if(one)west=mid;else east=mid;}
    else{const mid=(south+north)/2;if(one)south=mid;else north=mid;}
    longitude=!longitude;
  }
  return {south,north,west,east};
}
/** Exact spherical lower bound, including antimeridian/poles; never prune an adjacent geohash cell. */
export function cellDistance(point:any,prefix:string) {
  const {south,north,west,east}=cellBounds(prefix),rad=Math.PI/180,lat=point.lat*rad;
  let delta=Infinity,nearestLongitude=point.lng;
  for(const longitude of [point.lng-360,point.lng,point.lng+360]){
    const nearest=Math.max(west,Math.min(east,longitude)),candidate=Math.abs(nearest-longitude);
    if(candidate<delta){delta=candidate;nearestLongitude=nearest;}
  }
  delta=Math.min(delta,180)*rad;
  const a=Math.sin(lat),b=Math.cos(lat)*Math.cos(delta);
  const candidates=[south*rad,north*rad],peak=Math.atan2(a,b);
  if(peak>=south*rad&&peak<=north*rad)candidates.push(peak);
  // Haversine avoids acos(dot) cancellation near a pole or for centimetre-scale distances.
  const distance=Math.min(...candidates.map(x=>distanceBetween([point.lat,point.lng],[x/rad,nearestLongitude])));
  return Math.max(0,distance-1e-8);
}
export function fingerprint(viewer:any) {
  const point=pointOf(viewer);return JSON.stringify([point?.lat,point?.lng,genderOf(viewer.gender),preferenceOf(viewer.interestedIn),
    !!viewer.globalDiscoveryEnabled,Number(viewer.maxDistance||50),!!viewer.passportEnabled,viewer.passportCountryCode||'']);
}
export function newSearch(viewer:any,cursor:string,now=Date.now()):any {
  const genders=preferenceOf(viewer.interestedIn)==='all'?['female','male']:[preferenceOf(viewer.interestedIn)];
  return {version:1,cursor,fingerprint:fingerprint(viewer),expiresAt:now+15*60_000,
    heap:genders.map(gender=>({gender,prefix:'',min:0})),pending:[],emitted:{}};
}
export async function searchPage(state:any,viewer:any,limit:number,excluded:Set<string>,readCell:(cell:any)=>Promise<any[]>) {
  const point=pointOf(viewer);if(!point)throw Error('Valid GPS required');
  const radius=viewer.globalDiscoveryEnabled?20050:Math.max(1,Math.min(100,Number(viewer.maxDistance||50)));
  const output:any[]=[];let queries=0,metadataRead=0;
  state.pending=(state.pending||[]).filter((v:any)=>!excluded.has(v.uid)&&!state.emitted?.[v.uid]);
  while(output.length<limit){
    state.heap.sort((a:any,b:any)=>a.min-b.min||a.prefix.localeCompare(b.prefix));
    state.pending.sort((a:any,b:any)=>a.distanceKm-b.distanceKm||a.uid.localeCompare(b.uid));
    const first=state.pending[0],cell=state.heap[0];
    if(first&&(!cell||first.distanceKm<=cell.min+1e-9)){
      state.pending.shift();state.emitted[first.uid]=true;output.push(first);continue;
    }
    if(!cell||queries>=QUERY_BUDGET)break;
    state.heap.shift();if(cell.min>radius)continue;
    const records=await readCell(cell);queries++;metadataRead+=records.length;
    if(records.length>QUERY_SIZE&&cell.prefix.length<9){
      for(const ch of ALPHABET){const prefix=cell.prefix+ch,min=cellDistance(point,prefix);if(min<=radius)state.heap.push({gender:cell.gender,prefix,min});}
      continue;
    }
    for(const {value} of records.slice(0,QUERY_SIZE)){
      if(!value?.uid||value.uid===viewer.id||excluded.has(value.uid)||state.emitted[value.uid]||
        !accepts(viewer.interestedIn,value.gender)||!accepts(value.preference,viewer.gender))continue;
      const target=pointOf(value);if(!target)continue;
      const distanceKm=distanceBetween([point.lat,point.lng],[target.lat,target.lng]);
      if(distanceKm<=radius&&!state.pending.some((v:any)=>v.uid===value.uid))state.pending.push({...value,distanceKm});
    }
    if(records.length>QUERY_SIZE)state.heap.push({...cell,after:records[QUERY_SIZE-1].key});
  }
  return {entries:output,endReached:state.heap.length===0&&state.pending.length===0,queries,metadataRead};
}
export function publicCard(record:any,distanceKm:number) {
  const fields=['id','uid','name','displayName','username','age','bio','images','photos','interests','interestCategories','gender',
    'interestedIn','occupation','education','relationshipGoal','isPremium','isFaceVerified','mainPhotoLocked','updatedAt','serverUpdatedAt'];
  const card:any={...Object.fromEntries(fields.filter(k=>record[k]!==undefined).map(k=>[k,record[k]])),distanceKm};
  if(!card.images?.length&&!card.photos?.length&&record.photoURL)card.images=[record.photoURL];
  return card;
}
