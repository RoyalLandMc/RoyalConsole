(() => {
  let seq=0; const pending=new Map(), listeners=new Map(), buffered=new Map(), ready=new Set();
  const call=(op,...args)=>new Promise((resolve,reject)=>{const id=++seq;pending.set(id,{resolve,reject});try{Native.call(id,op,JSON.stringify(args));}catch(e){pending.delete(id);reject(e);}});
  window.__rcResolve=(id,ok,value)=>{const p=pending.get(id);if(!p)return;pending.delete(id);ok?p.resolve(value):p.reject(new Error(String(value)));};
  const deliver=(ch,args)=>{for(const fn of listeners.get(ch)||[])fn(...args);};
  window.__rcEvent=(ch,args)=>{if((ch==='data'||ch==='exit')&&!ready.has(args[0])){const q=buffered.get(args[0])||[];q.push([ch,args]);buffered.set(args[0],q);return;}deliver(ch,args);if(ch==='exit')ready.delete(args[0]);};
  const api={}; for(const op of ['hosts','saveHost','delHost','connect','disconnect','run','stats','action','open','scroll','cancel','copy','paste','fs','pickKey'])api[op]=(...args)=>call(op,...args);
  for(const op of ['write','resize','close'])api[op]=(...args)=>{if(!args[0])return;call(op,...args).catch(e=>console.warn(e));};
  api.on=(ch,fn)=>listeners.set(ch,[...(listeners.get(ch)||[]),fn]);
  api.ready=sid=>{ready.add(sid);for(const [ch,args] of buffered.get(sid)||[]){deliver(ch,args);if(ch==='exit')ready.delete(sid);}buffered.delete(sid);};
  api.pathOf=()=>{throw new Error('Use Upload to select files on Android');};window.api=api;
})();
