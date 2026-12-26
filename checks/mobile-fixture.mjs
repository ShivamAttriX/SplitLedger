// Isolated test server. Email is captured only in memory; no messages leave this process.
import { createApp } from '../server/src/index.mjs';
import { mkdtemp, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
const dir=await mkdtemp(join(tmpdir(),'splitledger-mobile-'));
const inbox=[];
const server=await createApp({file:join(dir,'ledger.json'),mail:async(to,subject,message)=>inbox.push({to,subject,message})});
await new Promise(r=>server.listen(8099,'127.0.0.1',r));
async function post(path,body,token=''){
  const res=await fetch('http://127.0.0.1:8099'+path,{method:'POST',headers:{'Content-Type':'application/json',Authorization:'Bearer '+token},body:JSON.stringify(body)});
  const data=await res.json();if(!res.ok)throw new Error(JSON.stringify(data));return data;
}
async function signup(email,name){await post('/auth/request',{email,name});return post('/auth/verify',{email,code:inbox.at(-1).message.match(/code is (\d{6})/)[1]});}
const alice=await signup('alice@fixture.test','Alice'),bob=await signup('bob@fixture.test','Bob');
const apartment=await post('/groups',{name:'Apartment test',currency:'INR'},alice.token);
await post(`/groups/${apartment.id}/invites`,{email:'bob@fixture.test'},alice.token);
const bobState=await (await fetch('http://127.0.0.1:8099/state',{headers:{Authorization:'Bearer '+bob.token}})).json();
await post(`/invites/${bobState.invites[0].id}/accept`,{},bob.token);
await post(`/groups/${apartment.id}/expenses`,{description:'Groceries test',amount:'12.01',date:'2026-12-03',payerId:alice.user.id,participants:[alice.user.id,bob.user.id],mode:'equal'},alice.token);
const trip=await post('/groups',{name:'Mountain weekend',currency:'INR'},bob.token);
await post(`/groups/${trip.id}/invites`,{email:'alice@fixture.test'},bob.token);
await writeFile('.tools/mobile-fixture.json',JSON.stringify({token:alice.token}));
console.log('Isolated mobile fixture ready on 8099.');
