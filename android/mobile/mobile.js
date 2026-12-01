(() => {
  const narrow=()=>innerWidth<=760;
  if(narrow()){ui.noinfo=true;ui.noside=false;applyUi();}
  const hide=(which)=>{if(narrow()){ui[which]=true;applyUi();}};
  document.querySelector('#side').addEventListener('click',e=>{if(e.target.closest('[data-n],[data-files],[data-panel]'))hide('noside');});
  document.querySelector('#tside').addEventListener('click',()=>{if(narrow()&&!ui.noside)hide('noinfo');});
  document.querySelector('#tinfo').addEventListener('click',()=>{if(narrow()&&!ui.noinfo)hide('noside');});
  const keys=document.createElement('div');keys.id='mobilekeys';keys.hidden=true;
  document.querySelector('#center').append(keys);
  for(const [label,seq] of [['Esc','\x1b'],['Tab','\t'],['↑','\x1b[A'],['↓','\x1b[B'],['←','\x1b[D'],['→','\x1b[C'],['Enter','\r'],['Ctrl+C','\x03'],['Paste',null],['Copy',null],['Log ↑',null],['Log ↓',null]]){
    const b=document.createElement('button');b.textContent=label;b.onclick=async()=>{const t=tabs.get(active);if(!t||t.files)return;if(label==='Ctrl+C'&&t.tmux){toast('Ctrl+C disabled in server consoles');return;}if(label==='Paste')t.term.paste(await api.paste());else if(label==='Copy')await api.copy(t.term.getSelection());else if(label.startsWith('Log')){if(t.tmux){const [id,n]=active.split(/:(.*)/);t.scrolled=true;await api.scroll(id,n,label.endsWith('↑')?-5:5);}else t.term.scrollLines(label.endsWith('↑')?-5:5);}else if(t.closed&&seq==='\r')t.reattach();else {if(t.scrolled){const [id,n]=active.split(/:(.*)/);await api.cancel(id,n);t.scrolled=false;}api.write(t.sid,seq);}t.term.focus();};keys.append(b);
  }
  let prior;setInterval(()=>{if(prior!==active){prior=active;const t=tabs.get(active);keys.hidden=!t||t.files;requestAnimationFrame(()=>t?.fit.fit());}},200);
  new MutationObserver(()=>{const field=document.querySelector('#modal input[name=key]');if(!field||field.dataset.mobile)return;field.dataset.mobile='1';field.readOnly=true;field.placeholder='Tap to choose private key';field.onclick=async()=>{try{const uri=await api.pickKey();if(uri)field.value=uri;}catch(e){toast(e);}};}).observe(document.querySelector('#modal'),{childList:true,subtree:true});
})();
