import { before,after,beforeEach,test } from 'node:test';
import { readFile } from 'node:fs/promises';
import assert from 'node:assert/strict';
import { initializeTestEnvironment,assertSucceeds,assertFails } from '@firebase/rules-unit-testing';
import { doc,setDoc,getDoc,getDocs,collection,query,where,writeBatch,serverTimestamp,Timestamp,arrayUnion,increment,updateDoc,deleteDoc } from 'firebase/firestore';
let env;
const profile=id=>({id,name:id.toUpperCase(),email:`${id}@example.com`});
const db=(id,verified=true)=>env.authenticatedContext(id,{email:`${id}@example.com`,email_verified:verified}).firestore();
const group=(owner='alice')=>({name:'Apartment',currency:'INR',ownerId:owner,memberIds:[owner],memberProfiles:{[owner]:profile(owner)},revision:0,lastInviteId:'',createdAt:serverTimestamp(),updatedAt:serverTimestamp()});
const invitation=(overrides={})=>({groupId:'home',groupName:'Apartment',email:'bob@example.com',createdBy:'alice',status:'pending',createdAt:serverTimestamp(),updatedAt:serverTimestamp(),expiresAt:Timestamp.fromMillis(Date.now()+86400000),acceptedBy:'',...overrides});
before(async()=>{env=await initializeTestEnvironment({projectId:'demo-splitledger',firestore:{host:'127.0.0.1',port:8180,rules:await readFile('firestore.rules','utf8')}});});
beforeEach(async()=>{await env.clearFirestore();});
after(async()=>{await env?.cleanup();});
async function seed(){await setDoc(doc(db('alice'),'groups/home'),group());}
async function inviteBob(){await seed();await setDoc(doc(db('alice'),'invites/i1'),invitation());}
function accept(database,id='i1',person='bob'){
 const b=writeBatch(database);b.update(doc(database,`invites/${id}`),{status:'accepted',acceptedBy:person,updatedAt:serverTimestamp()});
 b.update(doc(database,'groups/home'),{memberIds:arrayUnion(person),[`memberProfiles.${person}`]:profile(person),lastInviteId:id,revision:increment(1),updatedAt:serverTimestamp()});return b.commit();
}
async function members(){await inviteBob();await accept(db('bob'));}
function expense(overrides={}){return {groupId:'home',createdBy:'alice',description:'Groceries',cents:1001,currency:'INR',date:'2026-12-04',mode:'equal',personIds:['alice','bob'],splits:[{userId:'alice',paid:1001,owed:501},{userId:'bob',paid:0,owed:500}],createdAt:serverTimestamp(),...overrides};}
function add(database,data=expense(),id='e1'){
 const b=writeBatch(database);b.set(doc(database,`groups/home/expenses/${id}`),data);b.update(doc(database,'groups/home'),{revision:increment(1),updatedAt:serverTimestamp()});return b.commit();
}
test('only verified members can read their groups; no public group listing',async()=>{
 await seed();await assertSucceeds(getDoc(doc(db('alice'),'groups/home')));
 await assertSucceeds(getDocs(query(collection(db('alice'),'groups'),where('memberIds','array-contains','alice'))));
 await assertFails(getDoc(doc(env.unauthenticatedContext().firestore(),'groups/home')));
 await assertFails(getDoc(doc(db('alice',false),'groups/home')));
 await assertFails(getDoc(doc(db('eve'),'groups/home')));await assertFails(getDocs(collection(db('eve'),'groups')));
 await assertSucceeds(getDoc(doc(db('alice'),'groups/not-created-yet')));
});
test('group creator cannot pre-add someone else or forge their profile',async()=>{
 const a=db('alice');await assertFails(setDoc(doc(a,'groups/home'),{...group(),memberIds:['alice','bob'],memberProfiles:{alice:profile('alice'),bob:profile('bob')}}));
 await assertFails(setDoc(doc(a,'groups/home'),{...group(),memberProfiles:{alice:{...profile('alice'),email:'eve@example.com'}}}));
 await assertFails(setDoc(doc(db('alice',false),'groups/home'),group()));
});
test('addressed invitation acceptance grants access atomically and preserves profiles',async()=>{
 await inviteBob();const bob=db('bob');await assertSucceeds(getDoc(doc(bob,'invites/i1')));
 await assertFails(getDoc(doc(db('eve'),'invites/i1')));
 await assertSucceeds(getDocs(query(collection(bob,'invites'),where('email','==','bob@example.com'))));
 await assertFails(getDoc(doc(bob,'groups/home')));
 await assertFails(updateDoc(doc(bob,'invites/i1'),{status:'accepted',acceptedBy:'bob',updatedAt:serverTimestamp()}));
 await assertFails(accept(db('eve'),'i1','eve'));await assertSucceeds(accept(bob));
 const g=(await getDoc(doc(bob,'groups/home'))).data();assert.deepEqual(g.memberIds,['alice','bob']);assert.deepEqual(g.memberProfiles.alice,profile('alice'));
 await assertFails(accept(bob));
});
test('membership, currency and owner cannot be changed through ordinary updates',async()=>{
 await members();const a=db('alice');
 await assertFails(updateDoc(doc(a,'groups/home'),{memberIds:arrayUnion('eve'),revision:increment(1),updatedAt:serverTimestamp()}));
 await assertFails(updateDoc(doc(a,'groups/home'),{currency:'USD',revision:increment(1),updatedAt:serverTimestamp()}));
 await assertFails(updateDoc(doc(a,'groups/home'),{'memberProfiles.bob.name':'Forged',revision:increment(1),updatedAt:serverTimestamp()}));
 await assertFails(updateDoc(doc(db('bob'),'groups/home'),{ownerId:'bob',revision:increment(1),updatedAt:serverTimestamp()}));
});
test('decline, resend, cancel and expiry do not grant membership',async()=>{
 await inviteBob();const a=db('alice'),b=db('bob');
 await assertSucceeds(updateDoc(doc(a,'invites/i1'),{expiresAt:Timestamp.fromMillis(Date.now()+2*86400000),updatedAt:serverTimestamp()}));
 await assertFails(updateDoc(doc(a,'invites/i1'),{email:'eve@example.com',updatedAt:serverTimestamp()}));
 await assertSucceeds(updateDoc(doc(b,'invites/i1'),{status:'declined',acceptedBy:'',updatedAt:serverTimestamp()}));
 await assertFails(getDoc(doc(b,'groups/home')));
 await setDoc(doc(a,'invites/i2'),invitation());await assertSucceeds(updateDoc(doc(a,'invites/i2'),{status:'cancelled',updatedAt:serverTimestamp()}));await assertFails(accept(b,'i2'));
 await env.withSecurityRulesDisabled(async context=>{await setDoc(doc(context.firestore(),'invites/expired'),{...invitation(),createdAt:Timestamp.now(),updatedAt:Timestamp.now(),expiresAt:Timestamp.fromMillis(Date.now()-10000)});});
 await assertFails(accept(b,'expired'));await assertFails(setDoc(doc(a,'invites/long'),invitation({expiresAt:Timestamp.fromMillis(Date.now()+10*86400000)})));
});
test('member expenses conserve cents and require a group revision transaction',async()=>{
 await members();const a=db('alice');await assertSucceeds(add(a));
 await assertSucceeds(getDoc(doc(db('bob'),'groups/home/expenses/e1')));await assertFails(getDoc(doc(db('eve'),'groups/home/expenses/e1')));
 await assertFails(setDoc(doc(a,'groups/home/expenses/solo'),expense()));
 await assertFails(add(db('eve'),expense({createdBy:'eve'}),'outside'));
 await assertFails(add(a,expense({currency:'USD'}),'currency'));
 await assertFails(add(a,expense({splits:[{userId:'alice',paid:1001,owed:1001},{userId:'bob',paid:0,owed:500}]}),'unbalanced'));
 await assertFails(add(a,expense({personIds:['alice','alice']}),'duplicates'));
 await assertFails(add(a,expense({personIds:['alice','eve'],splits:[{userId:'alice',paid:1001,owed:501},{userId:'eve',paid:0,owed:500}]}),'nonmember'));
 await assertFails(updateDoc(doc(a,'groups/home/expenses/e1'),{cents:9999}));
});
test('settlements must be recorded by the person paying',async()=>{
 await members();const payment=expense({createdBy:'bob',description:'Settlement',cents:500,mode:'payment',personIds:['bob','alice'],splits:[{userId:'bob',paid:500,owed:0},{userId:'alice',paid:0,owed:500}]});
 await assertSucceeds(add(db('bob'),payment));await assertFails(add(db('alice'),{...payment,createdBy:'alice'},'forged-payment'));
});
async function removeEntry(who,id='e1'){
 const database=db(who),entry=(await getDoc(doc(database,'groups/home/expenses/'+id))).data(),batch=writeBatch(database);
 batch.set(doc(database,'groups/home/trash/'+id),{expense:entry,deletedAt:serverTimestamp(),deletedBy:who});batch.delete(doc(database,'groups/home/expenses/'+id));batch.update(doc(database,'groups/home'),{revision:increment(1),updatedAt:serverTimestamp()});return batch.commit();
}
async function restoreEntry(who,id='e1',transform=value=>value){
 const database=db(who),backup=(await getDoc(doc(database,'groups/home/trash/'+id))).data(),batch=writeBatch(database);
 batch.set(doc(database,'groups/home/expenses/'+id),transform(backup.expense));batch.delete(doc(database,'groups/home/trash/'+id));batch.update(doc(database,'groups/home'),{revision:increment(1),updatedAt:serverTimestamp()});return batch.commit();
}
test('deletion requires an exact atomic recovery copy, owner/creator access and revision bump',async()=>{
 await members();await add(db('alice'));await assertFails(removeEntry('bob'));await assertFails(deleteDoc(doc(db('alice'),'groups/home/expenses/e1')));
 const a=db('alice');let batch=writeBatch(a);batch.delete(doc(a,'groups/home/expenses/e1'));batch.update(doc(a,'groups/home'),{revision:increment(1),updatedAt:serverTimestamp()});await assertFails(batch.commit());
 const original=(await getDoc(doc(a,'groups/home/expenses/e1'))).data();
 batch=writeBatch(a);batch.set(doc(a,'groups/home/trash/e1'),{expense:{...original,cents:999},deletedAt:serverTimestamp(),deletedBy:'alice'});batch.delete(doc(a,'groups/home/expenses/e1'));batch.update(doc(a,'groups/home'),{revision:increment(1),updatedAt:serverTimestamp()});await assertFails(batch.commit());
 await assertSucceeds(removeEntry('alice'));assert.equal((await getDoc(doc(a,'groups/home/expenses/e1'))).exists(),false);assert.deepEqual((await getDoc(doc(a,'groups/home/trash/e1'))).data().expense,original);
 await assertFails(getDoc(doc(db('eve'),'groups/home/trash/e1')));
});
test('restore preserves exact original amounts, author and timestamp and removes archive atomically',async()=>{
 await members();await add(db('bob'),expense({createdBy:'bob'}));const original=(await getDoc(doc(db('alice'),'groups/home/expenses/e1'))).data();await removeEntry('alice');
 await assertFails(restoreEntry('alice','e1',value=>({...value,description:'Tampered'})));
 await assertSucceeds(restoreEntry('alice'));assert.deepEqual((await getDoc(doc(db('bob'),'groups/home/expenses/e1'))).data(),original);assert.equal((await getDoc(doc(db('alice'),'groups/home/trash/e1'))).exists(),false);
});
test('unrelated group members cannot restore; expired recovery records are not restorable',async()=>{
 await members();await add(db('alice'));await removeEntry('alice');await assertFails(restoreEntry('bob'));
 await env.withSecurityRulesDisabled(async context=>{await updateDoc(doc(context.firestore(),'groups/home/trash/e1'),{deletedAt:Timestamp.fromMillis(Date.now()-31*86400000)});});
 await assertFails(restoreEntry('alice'));assert.equal((await getDoc(doc(db('alice'),'groups/home/expenses/e1'))).exists(),false);
});
test('cannot forge a deletion, alter an archive, discard its backup or bypass restore authorization',async()=>{
 await members();await add(db('alice'));const a=db('alice'),original=(await getDoc(doc(a,'groups/home/expenses/e1'))).data();
 await assertFails(setDoc(doc(a,'groups/home/trash/e1'),{expense:original,deletedAt:serverTimestamp(),deletedBy:'alice'}));
 await removeEntry('alice');await assertFails(updateDoc(doc(a,'groups/home/trash/e1'),{'expense.cents':999}));await assertFails(deleteDoc(doc(a,'groups/home/trash/e1')));
 let batch=writeBatch(a);batch.set(doc(a,'groups/home/expenses/e1'),{...original,createdAt:serverTimestamp()});batch.update(doc(a,'groups/home'),{revision:increment(1),updatedAt:serverTimestamp()});await assertFails(batch.commit());
});
test('seven-member group and allocation limit is enforced',async()=>{
 const names=['alice','bob','c','d','e','f','g'];
 await env.withSecurityRulesDisabled(async context=>{await setDoc(doc(context.firestore(),'groups/home'),{...group(),memberIds:names,memberProfiles:Object.fromEntries(names.map(n=>[n,profile(n)])),createdAt:Timestamp.now(),updatedAt:Timestamp.now()});});
 const splits=names.map((n,i)=>({userId:n,paid:i===0?700:0,owed:100}));await assertSucceeds(add(db('alice'),expense({cents:700,personIds:names,splits})));
 await assertSucceeds(removeEntry('alice'));await assertSucceeds(restoreEntry('alice'));
 await assertFails(setDoc(doc(db('alice'),'invites/i1'),invitation({email:'eve@example.com'})));
 await env.withSecurityRulesDisabled(async context=>{await setDoc(doc(context.firestore(),'invites/i1'),{...invitation({email:'eve@example.com'}),createdAt:Timestamp.now(),updatedAt:Timestamp.now()});});
 await assertFails(accept(db('eve'),'i1','eve'));
});
test('private /users/{uid} profiles enforce strict UID ownership and validation',async()=>{
 const a=db('alice'),b=db('bob');
 await assertSucceeds(setDoc(doc(a,'users/alice'),{...profile('alice'),updatedAt:serverTimestamp()}));
 await assertSucceeds(getDoc(doc(a,'users/alice')));
 await assertFails(getDoc(doc(b,'users/alice')));
 await assertFails(getDoc(doc(env.unauthenticatedContext().firestore(),'users/alice')));
 await assertFails(getDoc(doc(db('alice',false),'users/alice')));
 await assertFails(setDoc(doc(b,'users/alice'),{...profile('alice'),updatedAt:serverTimestamp()}));
 await assertFails(setDoc(doc(a,'users/alice'),{...profile('alice'),email:'forged@example.com',updatedAt:serverTimestamp()}));
 await assertFails(setDoc(doc(a,'users/alice'),{...profile('alice'),role:'admin',updatedAt:serverTimestamp()}));
 await assertFails(setDoc(doc(a,'users/alice'),{...profile('alice'),name:'x'.repeat(61),updatedAt:serverTimestamp()}));
 await assertSucceeds(updateDoc(doc(a,'users/alice'),{name:'Alice Updated',updatedAt:serverTimestamp()}));
 await assertFails(deleteDoc(doc(b,'users/alice')));
 await assertSucceeds(deleteDoc(doc(a,'users/alice')));
});
test('group members can update only their own display name with a revision bump',async()=>{
 await members();const a=db('alice'),b=db('bob');
 await assertSucceeds(updateDoc(doc(a,'groups/home'),{'memberProfiles.alice.name':'Alice New',revision:increment(1),updatedAt:serverTimestamp()}));
 const updated=(await getDoc(doc(a,'groups/home'))).data();
 assert.equal(updated.memberProfiles.alice.name,'Alice New');
 assert.equal(updated.memberProfiles.bob.name,'BOB');
 await assertFails(updateDoc(doc(a,'groups/home'),{'memberProfiles.alice.name':'NoRev'}));
 await assertFails(updateDoc(doc(a,'groups/home'),{'memberProfiles.alice.email':'other@example.com',revision:increment(1),updatedAt:serverTimestamp()}));
 await assertFails(updateDoc(doc(a,'groups/home'),{'memberProfiles.alice.id':'bob',revision:increment(1),updatedAt:serverTimestamp()}));
 await assertFails(updateDoc(doc(b,'groups/home'),{'memberProfiles.alice.name':'Hacked',revision:increment(1),updatedAt:serverTimestamp()}));
 await assertFails(updateDoc(doc(db('eve'),'groups/home'),{'memberProfiles.eve.name':'Outsider',revision:increment(1),updatedAt:serverTimestamp()}));
});
test('verified tokens missing email claim are denied cleanly',async()=>{
 const noEmail=env.authenticatedContext('alice',{email_verified:true}).firestore();
 await seed();
 await assertFails(getDoc(doc(noEmail,'groups/home')));
 await assertFails(setDoc(doc(noEmail,'users/alice'),{...profile('alice'),updatedAt:serverTimestamp()}));
 await assertFails(setDoc(doc(noEmail,'invites/i-no-mail'),invitation()));
});
