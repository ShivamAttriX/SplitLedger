import {existsSync} from 'node:fs';
import {readFile} from 'node:fs/promises';
import {execFileSync} from 'node:child_process';
import {fileURLToPath} from 'node:url';
import {join,dirname} from 'node:path';
const root=dirname(fileURLToPath(import.meta.url));
const cli=join(root,'node_modules/firebase-tools/lib/bin/firebase.js');
const project='splitledger-35b74';
if(!existsSync(cli))throw new Error('Run npm ci in firebase/ first.');
for(const file of ['public/invite-config.json','public/.well-known/assetlinks.json','public/downloads/SplitLedger.apk'])if(!existsSync(join(root,file)))throw new Error('Hosting assets are not prepared. Build/sign the APK and run prepare-hosting.ps1 first.');
const config=JSON.parse(await readFile(join(root,'public/invite-config.json'),'utf8'));
if(config.projectId!==project||!config.supportsInviteLinks)throw new Error('Invitation configuration does not match this project.');
let sites;
try{sites=execFileSync(process.execPath,[cli,'hosting:sites:list','--project',project,'--json'],{cwd:root,encoding:'utf8'});}
catch{console.error('Sign in using the Google account that owns SplitLedger: npx firebase login');process.exit(1);}
if(!/sites\/splitledger-35b74["/]/.test(sites))execFileSync(process.execPath,[cli,'hosting:sites:create',project,'--project',project],{cwd:root,stdio:'inherit'});
execFileSync(process.execPath,[cli,'deploy','--only','hosting','--project',project],{cwd:root,stdio:'inherit'});
console.log('Invitation and Android download page published at https://splitledger-35b74.web.app');
