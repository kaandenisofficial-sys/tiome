const test=require('node:test'),assert=require('node:assert/strict'),q=require('../lib/quick-video');
const now=Date.parse('2026-09-30T10:00:00Z');
const record=(gender='Erkek',preference='Kadın',lat=41)=>({name:'Local fixture',age:25,gender,interestedIn:preference,isPremium:true,location:{lat,lng:29}});
const entry=(uid,gender='Erkek',preference='Kadın',lat=41,token=uid)=>q.waitingEntry(uid,record(gender,preference,lat),[],token,now);
const join=(root,e,id='session',time=now)=>q.joinTransition(root,e,time,id);
test('fresh waiting state stores canonical gender, preference and full GPS; history/exclusions are not bans',()=>{
  const a=entry('a'),b={...entry('b','Kadın','Erkek',41.001),excludedUserIds:['a']};
  assert.equal(a.active,true);assert.equal(a.activeUntil,now+35000);assert.equal(a.gender,'male');assert.equal(a.preferredGender,'female');
  const root=join({queue:{b}},a);assert.equal(root.assignments.a.peerUid,'b');assert.equal(root.assignments.b.peerUid,'a');
  assert(!root.queue.a&&!root.queue.b);assert(!('location' in root.assignments.a.peerProfile));
});
test('nearest mutual gender preference, not nearest incompatible person',()=>{
  const a=entry('a'),near=entry('near','Kadın','Erkek',41.001),far=entry('far','Kadın','Erkek',41.1);
  const wrong=entry('wrong','Erkek','Her İkisi',41.00001),reverse=entry('reverse','Kadın','Kadın',41.00002);
  const root=join({queue:{far,wrong,reverse,near}},a);assert.equal(root.assignments.a.peerUid,'near');
});
test('inactive, stale, invalid GPS and blocked entries never match',()=>{
  for(const candidate of [
    {...entry('b','Kadın','Erkek'),active:false},
    {...entry('b','Kadın','Erkek'),heartbeatAt:now-35000},
    {...entry('b','Kadın','Erkek'),location:{lat:100,lng:29}},
    {...entry('b','Kadın','Erkek'),blockedUserIds:['a']}
  ])assert(!join({queue:{b:candidate}},entry('a')).assignments.a);
  const own={...entry('a'),blockedUserIds:['b']};assert(!join({queue:{b:entry('b','Kadın','Erkek')}},own).assignments.a);
});
test('the same pair can match again after leaving; permanent history is not consulted',()=>{
  let root=join({queue:{b:entry('b','Kadın','Erkek')}},entry('a'),'first');
  root=q.leaveTransition(root,'a','first','a',now+100);root=join(root,{...entry('b','Kadın','Erkek'),heartbeatAt:now+200},'unused',now+200);
  root=join(root,{...entry('a','Erkek','Kadın',41,'a-second'),heartbeatAt:now+300},'second',now+300);
  assert.equal(root.assignments.a.sessionId,'second');assert.equal(root.assignments.a.peerUid,'b');
});
test('session history excludes the same peer on either side until Stop clears the snapshot',()=>{
  const a=entry('a'),b=entry('b','Kadın','Erkek'),far=entry('far','Kadın','Erkek',41.1);
  const seenA={...a,sessionExcludedUserIds:['b']};
  assert.equal(join({queue:{b,far}},seenA).assignments.a.peerUid,'far');
  assert(!join({queue:{b:{...b,sessionExcludedUserIds:['a']}}},a).assignments.a);
  assert(!join({queue:{b}},seenA).assignments.a);
  assert.equal(join({queue:{b}},a).assignments.a.peerUid,'b');
});
test('heartbeat preserves the session-only exclusion snapshot and cannot revive a seen peer',()=>{
  const a=q.waitingEntry('a',record(),[],'next',now,['b','b']);
  assert.deepEqual(a.sessionExcludedUserIds,['b']);
  let root=join({queue:{b:entry('b','Kadın','Erkek')}},a);
  root=join(root,{...a,heartbeatAt:now+9000},'unused',now+9000);
  assert(!root.assignments.a);assert.deepEqual(root.queue.a.sessionExcludedUserIds,['b']);
});
test('ended/expired mutual sessions cannot trap the next search in a cached assignment',()=>{
  const b=entry('b','Kadın','Erkek');let root=join({queue:{b}},entry('a'),'old');root.sessions.old.mutualMatch=true;
  const time=now+120001;root=join(root,{...b,heartbeatAt:time},'unused',time);
  root=join(root,{...entry('a'),heartbeatAt:time},'new',time);
  assert.equal(root.assignments.a.sessionId,'new');assert(!root.sessions.old);
});
test('daily free limits and authoritative premium expiry remain intact',()=>{
  const day=q.dayKey(now),free={...entry('a'),isPremium:false};
  assert.equal(q.FREE_DAILY_LIMIT,1);
  const root=join({queue:{b:entry('b','Kadın','Erkek')},dailyUsage:{[day]:{a:{count:1}}}},free);
  assert(!root.assignments.a&&!root.queue.a);assert.equal(root.dailyUsage[day].a.count,1);
  const expired={...entry('b','Kadın','Erkek'),premiumExpiresAt:now-1};
  assert(!join({queue:{b:expired},dailyUsage:{[day]:{b:{count:1}}}},entry('a')).assignments.a);
});
test('idempotent heartbeat never double-counts or replaces an existing paired session',()=>{
  const root=join({queue:{b:entry('b','Kadın','Erkek')}},entry('a'),'first');
  const again=join(root,entry('a'),'second');assert.equal(again.assignments.a.sessionId,'first');
  assert.equal(again.dailyUsage[q.dayKey(now)].a.count,1);assert.equal(again.dailyUsage[q.dayKey(now)].b.count,1);
});
test('a cancelled HTTP join cannot resurrect inactive waiting; a late leave cannot erase its replacement',()=>{
  let root=q.leaveTransition({},'a','','old',now);
  root=join(root,entry('a','Erkek','Kadın',41,'old'));assert(!root.queue.a);
  root=join(root,entry('a','Erkek','Kadın',41,'new'));assert.equal(root.queue.a.searchId,'new');
  root=q.leaveTransition(root,'a','','old',now+1);assert.equal(root.queue.a.searchId,'new');
  root=join(root,entry('b','Kadın','Erkek'),'paired');
  root=q.leaveTransition(root,'a','','old',now+2);assert.equal(root.assignments.a.sessionId,'paired');
  root=q.leaveTransition(root,'outsider','paired','outsider',now+3);assert.equal(root.assignments.a.sessionId,'paired');
});
test('heartbeat updates gender/GPS snapshot without downloading the whole user pool',()=>{
  let root=join({},entry('a'));const updated=q.waitingEntry('a',record('Erkek','Erkek',41.987654321012),[],'a',now+9000);
  root=join(root,updated,'unused',now+9000);assert.equal(root.queue.a.location.lat,41.987654321012);
  assert.equal(root.queue.a.preferredGender,'male');assert.equal(root.queue.a.enqueuedAt,now);
});
