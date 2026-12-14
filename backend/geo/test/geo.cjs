const test=require('node:test'),assert=require('node:assert/strict');
const geo=require('../lib/geo'),{distanceBetween}=require('geofire-common');
const base={id:'viewer',gender:'Erkek',interestedIn:'Kadın',location:{lat:41.01234567891,lng:29.01234567891},globalDiscoveryEnabled:true,images:['fixture.jpg'],age:25};
const user=(id,lat,lng,gender='Kadın',preference='Erkek')=>({...base,id,gender,interestedIn:preference,location:{lat,lng}});
function source(records){
 const nodes=records.map(r=>geo.projection(r.id,r)).filter(Boolean);const calls=[];
 return {calls,read:async cell=>{calls.push(cell);return nodes.filter(r=>r.gender===cell.gender&&r.key.startsWith(cell.prefix)&&(!cell.after||r.key>cell.after))
   .sort((a,b)=>a.key.localeCompare(b.key)).slice(0,33).map(r=>({key:r.key,value:r.value}));}};
}
async function all(records,viewer=base,excluded=new Set()){
 const s=source(records),state=geo.newSearch(viewer,'fixture'),result=[];let loops=0;
 while(true){const page=await geo.searchPage(state,viewer,10,excluded,s.read);assert(page.queries<=16);result.push(...page.entries);if(page.endReached)break;if(++loops>500)throw Error('Cursor loop');}
 return {result,calls:s.calls};
}
test('GPS precision, aliases, absent/null coordinates never invented',()=>{
 assert.equal(geo.pointOf({location:base.location}).lat,41.01234567891);
 assert.deepEqual(geo.pointOf({latitude:'41.5',longitude:'29.5'}),{lat:41.5,lng:29.5});
 for(const record of [{},{lat:null,lng:null},{lat:' ',lng:' '},{lat:NaN,lng:29},{lat:true,lng:29},{lat:91,lng:29}])assert.equal(geo.pointOf(record),null);
 assert.equal(geo.genderOf('Kadın'),'female');assert.equal(geo.genderOf('Erkek'),'male');
 assert.equal(geo.projection('missing',{...base,location:null}),null);
 assert.equal(geo.projection('unknown',{...base,gender:''}),null);
});
test('video matching accepts saved adult identity without a discovery photo and uses canonical GPS',()=>{
 const saved={id:'waiting-user',age:25,gender:'Kadın',interestedIn:'Erkek',location:{lat:41.01,lng:29.01}};
 assert.equal(geo.projection(saved.id,saved),null);
 assert.equal(geo.quickVideoEligible(saved),true);
 assert.deepEqual(geo.quickVideoLocation(saved),{lat:41.01,lng:29.01});
 assert.equal(geo.quickVideoEligible({...saved,gender:''}),false);
 assert.equal(geo.quickVideoEligible({...saved,age:17}),false);
 assert.equal(geo.quickVideoLocation({...saved,location:null}),null);
 assert(geo.accepts(saved.interestedIn,'Erkek'));
 assert(!geo.accepts(saved.interestedIn,'Kadın'));
});
test('500 mixed records globally ordered nearest first, mutual preference, no duplicate or wrong gender',async()=>{
 const records=Array.from({length:500},(_,i)=>user('p'+String(i).padStart(4,'0'),40.5+(i%25)*.045,28.3+Math.floor(i/25)*.07,i%3===0?'Erkek':'Kadın',i%7===0?'Kadın':'Erkek'));
 const {result}=await all(records,base,new Set(['p0001','p0002']));
 const expected=records.filter(r=>r.gender==='Kadın'&&r.interestedIn==='Erkek'&&!['p0001','p0002'].includes(r.id))
  .map(r=>({uid:r.id,distanceKm:distanceBetween([base.location.lat,base.location.lng],[r.location.lat,r.location.lng])}))
  .sort((a,b)=>a.distanceKm-b.distanceKm||a.uid.localeCompare(b.uid));
 assert.deepEqual(result.map(r=>r.uid),expected.map(r=>r.uid));assert.equal(new Set(result.map(r=>r.uid)).size,result.length);
});
test('first ten then one, persisted search state, finite radius, hidden/unfinished users excluded',async()=>{
 const records=Array.from({length:25},(_,i)=>user('p'+i,41.013+i*.001,29.013));
 records.push({...user('hidden',41.0124,29.0124),isDiscoveryHidden:true},{...user('unfinished',41.0124,29.0124),onboardingCompleted:false});
 const s=source(records),v={...base,globalDiscoveryEnabled:false,maxDistance:50};let state=geo.newSearch(v,'fixture');
 const first=await geo.searchPage(state,v,10,new Set(),s.read);assert.equal(first.entries.length,10);
 state=JSON.parse(JSON.stringify(state));const second=await geo.searchPage(state,v,1,new Set(first.entries.map(r=>r.uid)),s.read);
 assert.equal(second.entries.length,1);assert(second.entries[0].distanceKm>=first.entries[9].distanceKm);
 const far=await all([user('far',45,30)],{...v,maxDistance:1});assert.equal(far.result.length,0);
});
test('antimeridian, cell borders and polar lower bound never skip a nearer neighbour',async()=>{
 for(const [lat,lng] of [[0,179.99],[0,-179.99],[89.999,179],[0,0],[41.0001,29.0001]]){
  const viewer={...base,location:{lat,lng}};const records=[];
  for(let i=0;i<75;i++)records.push(user('p'+String(i).padStart(3,'0'),Math.max(-90,Math.min(90,lat+(i%7-3)*.005)),((lng+(Math.floor(i/7)-5)*.007+540)%360)-180));
  const {result}=await all(records,viewer);const sorted=records.map(r=>({uid:r.id,d:distanceBetween([lat,lng],[r.location.lat,r.location.lng])})).sort((a,b)=>a.d-b.d||a.uid.localeCompare(b.uid));
  assert.deepEqual(new Set(result.map(r=>r.uid)),new Set(sorted.map(r=>r.uid)));
  for(let i=1;i<result.length;i++)assert(result[i-1].distanceKm<=result[i].distanceKm+1e-8,
    JSON.stringify({lat,lng,previous:result[i-1],next:result[i]}));
 }
});
test('same-cell dense cursor advances and public cards omit exact GPS/email/chat levels',async()=>{
 const records=Array.from({length:70},(_,i)=>user('p'+String(i).padStart(3,'0'),41.01234567891,29.01234567891));
 const {result}=await all(records);assert.equal(result.length,70);assert.equal(new Set(result.map(r=>r.uid)).size,70);
 const card=geo.publicCard({...base,email:'private@example.invalid',chatProgress:{peer:30}},1);
 assert(!('location' in card));assert(!('email' in card));assert(!('chatProgress' in card));
});
