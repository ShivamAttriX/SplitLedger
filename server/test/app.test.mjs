import { test } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtemp, rm, readFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { createApp } from '../src/index.mjs';
import { amount, split, balances, debts } from '../src/ledger.mjs';

test('money and all split modes conserve every cent', () => {
  assert.equal(amount('10.01'), 1001);
  assert.throws(() => amount('1.001'));
  assert.deepEqual(split(1001, ['a','b','c']), [334,334,333]);
  assert.deepEqual(split(1001, ['a','b'], 'exact', ['4.00','6.01']), [400,601]);
  assert.deepEqual(split(1001, ['a','b'], 'percent', ['60','40']), [601,400]);
  assert.deepEqual(split(1001, ['a','b'], 'shares', ['2','1']), [667,334]);
  assert.throws(() => split(1001, ['a','a']));
  assert.throws(() => split(1001, ['a','b'], 'percent', ['30','30']));
  assert.throws(() => split(1001, ['a','b'], 'shares', ['0','0']));
  for (let total=1;total<300;total++) for(let size=1;size<10;size++) {
    const people=Array.from({length:size},(_,i)=>String(i));
    assert.equal(split(total,people,'shares',people.map((_,i)=>String(i+1))).reduce((a,b)=>a+b,0),total);
  }
});

test('verified sign-up → invitation → shared expense → settlement → restart', async t => {
  const dir=await mkdtemp(join(tmpdir(),'splitledger-')); const file=join(dir,'ledger.json');
  const inbox=[]; let brokenMail=false;
  const mail=async (to,subject,message)=>{if(brokenMail)throw Object.assign(new Error('Delivery unavailable'),{status:502});inbox.push({to,subject,message});};
  let server=await createApp({file,mail}); await new Promise(r=>server.listen(0,'127.0.0.1',r));
  t.after(async()=>{await new Promise(r=>server.close(r));await rm(dir,{recursive:true,force:true});});
  let base=`http://127.0.0.1:${server.address().port}`;
  async function request(path,body,token='',method=body?'POST':'GET',expected=200){
    const response=await fetch(base+path,{method,headers:{'Content-Type':'application/json',Authorization:`Bearer ${token}`},body:body?JSON.stringify(body):undefined});
    const data=await response.json();assert.equal(response.status,expected,JSON.stringify(data));return data;
  }
  async function signup(address,name){
    await request('/auth/request',{email:address,name});const code=inbox.at(-1).message.match(/code is (\d{6})/)[1];
    await request('/auth/verify',{email:address,code:'wrong'},'', 'POST',400);
    const result=await request('/auth/verify',{email:address,code});
    await request('/auth/verify',{email:address,code},'','POST',400);return result;
  }
  const alice=await signup('Alice@example.com','Alice'), bob=await signup('bob@example.com','Bob'), eve=await signup('eve@example.com','Eve');
  await request('/state',undefined,'','GET',401);
  const group=await request('/groups',{name:'Apartment',currency:'INR'},alice.token);
  brokenMail=true;await request(`/groups/${group.id}/invites`,{email:'bob@example.com'},alice.token,'POST',502);
  assert.equal((await request('/state',undefined,alice.token)).sentInvites.length,0);brokenMail=false;
  await request(`/groups/${group.id}/invites`,{email:'BOB@example.com'},alice.token);
  await request(`/groups/${group.id}/invites`,{email:'bob@example.com'},alice.token,'POST',429);
  const invite=(await request('/state',undefined,bob.token)).invites[0];
  assert.equal((await request('/state',undefined,bob.token)).groups.length,0);
  await request(`/invites/${invite.id}/accept`,{},eve.token,'POST',403);
  await request(`/invites/${invite.id}/accept`,{},bob.token);
  await request(`/invites/${invite.id}/accept`,{},bob.token,'POST',404);
  const payload={description:'Groceries',amount:'10.01',date:'2026-12-03',payerId:alice.user.id,participants:[alice.user.id,bob.user.id],mode:'equal'};
  await request(`/groups/${group.id}/expenses`,payload,eve.token,'POST',404);
  await request(`/groups/${group.id}/expenses`,{...payload,date:'2026-02-30'},alice.token,'POST',400);
  await request(`/groups/${group.id}/expenses`,{...payload,participants:[eve.user.id]},alice.token,'POST',400);
  const expense=await request(`/groups/${group.id}/expenses`,payload,alice.token);
  const state=await request('/state',undefined,bob.token);assert.equal(state.groups[0].balances[bob.user.id],-500);
  assert.deepEqual(state.groups[0].debts,[{from:bob.user.id,to:alice.user.id,cents:500}]);
  assert.equal((await request('/state',undefined,eve.token)).expenses.length,0);
  await request(`/expenses/${expense.id}`,undefined,bob.token,'DELETE',403);
  await request(`/groups/${group.id}/settle`,{amount:'5.01',to:alice.user.id},bob.token,'POST',400);
  await request(`/groups/${group.id}/settle`,{amount:'2.00',to:alice.user.id},bob.token);
  await request(`/groups/${group.id}/settle`,{amount:'3.00',to:alice.user.id},bob.token);
  assert.equal((await request('/state',undefined,bob.token)).groups[0].balances[bob.user.id],0);
  await request(`/groups/${group.id}/invites`,{email:'eve@example.com'},alice.token);
  const eveInvite=(await request('/state',undefined,eve.token)).invites[0];
  await request(`/invites/${eveInvite.id}/decline`,{},eve.token);
  assert.equal((await request('/state',undefined,eve.token)).groups.length,0);
  await new Promise(r=>server.close(r));server=await createApp({file,mail});await new Promise(r=>server.listen(0,'127.0.0.1',r));base=`http://127.0.0.1:${server.address().port}`;
  assert.equal((await request('/state',undefined,alice.token)).groups.length,1);
  const stored=await readFile(file,'utf8');assert.ok(!stored.includes(alice.token));
  await request('/auth/logout',{},alice.token);await request('/state',undefined,alice.token,'GET',401);
});

test('simplified debts preserve net balances',()=>{
  const group={id:'g',memberIds:['a','b','c']};
  const net=balances(group,[{groupId:'g',splits:[{userId:'a',paid:900,owed:300},{userId:'b',paid:0,owed:300},{userId:'c',paid:0,owed:300}]}]);
  assert.deepEqual(net,{a:600,b:-300,c:-300});
  for(const d of debts(net)){net[d.from]+=d.cents;net[d.to]-=d.cents;}assert.deepEqual(net,{a:0,b:0,c:0});
});
