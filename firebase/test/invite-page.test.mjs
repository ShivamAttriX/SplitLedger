import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import vm from 'node:vm';
const script=await readFile(new URL('../public/invite.js',import.meta.url),'utf8');
const id='0123456789abcdef0123456789abcdef';
function page(path){
  const elements=new Map();
  const document={getElementById(key){if(!elements.has(key))elements.set(key,{hidden:true,textContent:'',addEventListener(event,fn){this[event]=fn;}});return elements.get(key);}};
  const copied=[];
  vm.runInNewContext(script,{document,window:{location:{pathname:path}},navigator:{clipboard:{writeText:async value=>{copied.push(value);}}}});
  return {elements,copied};
}
test('invitation page exposes an app route and copyable code only for valid IDs',async()=>{
  const {elements,copied}=page('/invite/'+id);
  assert.equal(elements.get('open-app').hidden,false);assert.equal(elements.get('open-app').href,'splitledger://invite/'+id);
  assert.equal(elements.get('invite-code').textContent,id);elements.get('copy-code').click();await Promise.resolve();assert.deepEqual(copied,[id]);
  assert.match(elements.get('copy-status').textContent,/Copied/);
});
test('malformed invitation paths cannot create app routes or inject content',()=>{
  for(const path of ['/','/invite/invalid','/invite/'+id+'/extra','/invite/%3Cscript%3E']){
    const {elements}=page(path);assert.equal(elements.has('open-app'),false);assert.equal(elements.has('invite-code'),false);
  }
});
test('hosting configuration exposes only the prepared invite app and its public assets',async()=>{
  const config=JSON.parse(await readFile(new URL('../firebase.json',import.meta.url),'utf8'));
  assert.equal(config.hosting.site,'splitledger-35b74');assert.equal(config.hosting.public,'public');
  assert.ok(config.hosting.rewrites.some(r=>r.source==='/invite/**'&&r.destination==='/index.html'));
  assert.ok(!config.hosting.ignore.includes('**/.*'),'Android assetlinks.json must remain deployable');
});
