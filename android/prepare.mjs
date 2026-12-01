import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
const here=path.dirname(fileURLToPath(import.meta.url)), root=path.dirname(here), out=path.join(here,'app/src/main/assets');
fs.rmSync(out,{recursive:true,force:true});
const copy=(from,to)=>{fs.mkdirSync(path.dirname(path.join(out,to)),{recursive:true});fs.copyFileSync(path.join(root,from),path.join(out,to));};
for(const f of ['index.html','renderer.js','style.css']) copy('src/'+f,'src/'+f);
for(const f of ['@xterm/xterm/css/xterm.css','@xterm/xterm/lib/xterm.js','@xterm/addon-fit/lib/addon-fit.js']) copy('node_modules/'+f,'node_modules/'+f);
for(const f of ['bridge.js','mobile.js','mobile.css']) copy('android/mobile/'+f,'src/'+f);
const html=path.join(out,'src/index.html');
let s=fs.readFileSync(html,'utf8').replace('<head>','<head>\n<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">\n<link rel="stylesheet" href="mobile.css">').replace('<script src="renderer.js"></script>','<script src="bridge.js"></script><script src="renderer.js"></script><script src="mobile.js"></script>');
fs.writeFileSync(html,s);
const renderer=path.join(out,'src/renderer.js');
s=fs.readFileSync(renderer,'utf8');
function patch(a,b){if(!s.includes(a))throw new Error('Upstream renderer changed: '+a.slice(0,90));s=s.replace(a,b);}
// Do not permit a file picker to overwrite the stored key URI unless a new key is selected.
patch("['key', 'password', 'agent']", "['key', 'password']");
patch("'empty = ~/.ssh/id_ed25519'", "'Choose private key file'");
// Browser notifications are unsupported in Android WebView. Use the existing toast.
patch("new Notification('RoyalConsole', { body: `${d.name} on ${hostOf(id).name} stopped` })", "toast(`${d.name} on ${hostOf(id).name} stopped`)");
patch('bySid.set(t.sid, t)', 'bySid.set(t.sid, t); api.ready(t.sid)');
patch('<button data-f="ref">Refresh</button>', '<button data-f="ref">Refresh</button><button data-f="upload">Upload</button>');
patch("if (a === 'ref') ls()", "if (a === 'ref') ls(); if (a === 'upload') { try { await F('upload', cwd); await ls() } catch(e) { fail(e) } }");
patch('el.ondblclick = e => {', "el.addEventListener('click', e => {");
patch("f.dir ? ls(full(f.name)) : TXT.test(f.name) ? edit(f) : toast('Not a text file')\n  }", "f.dir ? ls(full(f.name)) : TXT.test(f.name) ? edit(f) : toast('Not a text file')\n  })");
fs.writeFileSync(renderer,s);
