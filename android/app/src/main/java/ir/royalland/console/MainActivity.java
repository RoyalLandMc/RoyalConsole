package ir.royalland.console;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;ب
import android.provider.OpenableColumns;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import android.webkit.*;
import androidx.webkit.WebViewAssetLoader;
import com.jcraft.jsch.*;
import org.json.*;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.spec.GCMParameterSpec;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public class MainActivity extends Activity {
    private WebView web;
    private final ExecutorService work = Executors.newCachedThreadPool();
    private final ExecutorService input = Executors.newSingleThreadExecutor();
    private final Map<String,Session> sessions = new ConcurrentHashMap<>();
    private final Map<Integer,Channel> terminals = new ConcurrentHashMap<>();
    private final AtomicInteger next = new AtomicInteger();
    private JSONArray hosts = new JSONArray();
    private final Map<String,Object> locks = new ConcurrentHashMap<>();
    private static final String ORIGIN="https://appassets.androidplatform.net/assets/";
    private static final int PICK=91;
    private CompletableFuture<Intent> selection;
    private volatile boolean destroyed;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        try {
            java.security.Security.removeProvider("BC");
            java.security.Security.addProvider(new org.bouncycastle.jce.provider.BouncyCastleProvider());
            hosts=load();
        } catch(Exception e) { new AlertDialog.Builder(this).setTitle("Storage error").setMessage(e.toString()).setPositiveButton("Close",(d,w)->finish()).show();return; }
        web=new WebView(this);
        web.setBackgroundColor(0xff14161a);
        WebSettings settings=web.getSettings();settings.setJavaScriptEnabled(true);settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);settings.setAllowContentAccess(false);settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        WebViewAssetLoader loader=new WebViewAssetLoader.Builder().addPathHandler("/assets/",new WebViewAssetLoader.AssetsPathHandler(this)).build();
        web.setWebViewClient(new WebViewClient(){
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
                WebResourceResponse res=loader.shouldInterceptRequest(r.getUrl());
                return res!=null?res:new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;}
        });
        web.setWebChromeClient(new WebChromeClient());web.addJavascriptInterface(new Bridge(),"Native");
        setContentView(web);web.loadUrl(ORIGIN+"src/index.html");
    }
    private void js(String s){runOnUiThread(()->{if(!destroyed&&web!=null)web.evaluateJavascript(s,null);});}
    private static String json(Object x){return x==null||x==JSONObject.NULL?"null":x instanceof String?JSONObject.quote((String)x):x.toString();}
    private static JSONArray arr(Object... values){JSONArray a=new JSONArray();for(Object o:values)a.put(o==null?JSONObject.NULL:o);return a;}
    private void answer(int id,boolean ok,Object v){js("window.__rcResolve("+id+","+ok+","+json(v)+")");}
    private void event(String name,Object... args){js("window.__rcEvent("+JSONObject.quote(name)+","+arr(args)+")");}
    public final class Bridge {
        @JavascriptInterface public void call(int id,String op,String params){
            if(destroyed)return;
            ExecutorService pool=(op.equals("write")||op.equals("resize")||op.equals("close"))?input:work;
            pool.execute(()->{try{answer(id,true,dispatch(op,new JSONArray(params)));}catch(Exception e){answer(id,false,e.getMessage()==null?e.toString():e.getMessage());}});
        }
    }
    private javax.crypto.SecretKey storageKey() throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(!ks.containsAlias("royal.hosts")){
            KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
            gen.init(new KeyGenParameterSpec.Builder("royal.hosts",KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());gen.generateKey();
        }return (javax.crypto.SecretKey)ks.getKey("royal.hosts",null);
    }
    private JSONArray load() throws Exception {
        String saved=getSharedPreferences("royal",MODE_PRIVATE).getString("hosts",null);if(saved==null)return new JSONArray();
        byte[] all=Base64.decode(saved,Base64.NO_WRAP);Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,storageKey(),new GCMParameterSpec(128,Arrays.copyOfRange(all,0,12)));
        return new JSONArray(new String(c.doFinal(Arrays.copyOfRange(all,12,all.length)),StandardCharsets.UTF_8));
    }
    private synchronized void persist() throws Exception {
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,storageKey());byte[] enc=c.doFinal(hosts.toString().getBytes(StandardCharsets.UTF_8));
        ByteArrayOutputStream out=new ByteArrayOutputStream();out.write(c.getIV());out.write(enc);
        if(!getSharedPreferences("royal",MODE_PRIVATE).edit().putString("hosts",Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP)).commit())throw new IOException("Cannot save hosts");
    }
    private synchronized JSONObject host(String id) throws Exception {for(int i=0;i<hosts.length();i++){JSONObject h=hosts.getJSONObject(i);if(id.equals(h.optString("id")))return new JSONObject(h.toString());}throw new IOException("Unknown host");}
    private synchronized void update(JSONObject h) throws Exception {for(int i=0;i<hosts.length();i++)if(hosts.getJSONObject(i).optString("id").equals(h.optString("id"))){hosts.put(i,h);persist();return;}hosts.put(h);persist();}
    private JSONObject pub(JSONObject h) throws Exception {JSONObject r=new JSONObject(h.toString());r.put("hasSecret",h.has("password")||h.has("passphrase"));r.remove("password");r.remove("passphrase");return r;}
    private synchronized JSONArray publicHosts() throws Exception {JSONArray r=new JSONArray();for(int i=0;i<hosts.length();i++)r.put(pub(hosts.getJSONObject(i)));return r;}
    private JSONObject saveHost(JSONObject h) throws Exception {
        String id=h.optString("id",UUID.randomUUID().toString());h.put("id",id);JSONObject old;try{old=host(id);}catch(Exception e){old=new JSONObject();}
        boolean changed=!old.optString("host").equals(h.optString("host"))||old.optInt("port",22)!=h.optInt("port",22)||!old.optString("user").equals(h.optString("user"))||!old.optString("auth").equals(h.optString("auth"))||!old.optString("key").equals(h.optString("key"))||!h.optString("password").isEmpty()||!h.optString("passphrase").isEmpty();
        boolean sameEndpoint=old.optString("host").equals(h.optString("host"))&&old.optInt("port",22)==h.optInt("port",22);
        for(String k:new String[]{"password","passphrase"}){if(h.optString(k).isEmpty()){h.remove(k);if(old.has(k))h.put(k,old.getString(k));}}
        h.remove("hasSecret");h.remove("fp");if(sameEndpoint&&old.has("fp"))h.put("fp",old.getString("fp"));
        if(h.optString("host").isEmpty()||h.optString("user").isEmpty())throw new IOException("Address and user are required");
        update(h);if(changed)disconnect(id);return pub(h);
    }
    private synchronized void deleteHost(String id) throws Exception {for(int i=0;i<hosts.length();i++)if(id.equals(hosts.getJSONObject(i).optString("id"))){hosts.remove(i);persist();break;}disconnect(id);}
    private boolean confirmKey(String host,String fp) throws Exception {
        CompletableFuture<Boolean> f=new CompletableFuture<>();runOnUiThread(()->{if(destroyed){f.complete(false);return;}new AlertDialog.Builder(this).setTitle("Verify SSH host key").setMessage(host+"\n\nSHA256:"+fp+"\n\nCompare this fingerprint with your server before trusting it.").setPositiveButton("Trust",(d,w)->f.complete(true)).setNegativeButton("Reject",(d,w)->f.complete(false)).setOnCancelListener(d->f.complete(false)).show();});
        return f.get(120,TimeUnit.SECONDS);
    }
    private Session connect(String id) throws Exception {
        synchronized(locks.computeIfAbsent(id,k->new Object())) {
            Session old=sessions.get(id);if(old!=null&&old.isConnected())return old;if(old!=null){sessions.remove(id);old.disconnect();}
            JSONObject h=host(id);JSch ssh=new JSch();String auth=h.optString("auth","key");
            if("key".equals(auth)){
                String ref=h.optString("key");if(!ref.startsWith("content:"))throw new IOException("Select an SSH private key file");
                byte[] key;try(InputStream in=getContentResolver().openInputStream(Uri.parse(ref))){if(in==null)throw new IOException("Cannot read private key");key=readLimited(in,1024*1024);}
                byte[] pass=h.optString("passphrase").getBytes(StandardCharsets.UTF_8);try{ssh.addIdentity("royal",key,null,pass.length==0?null:pass);}finally{Arrays.fill(key,(byte)0);Arrays.fill(pass,(byte)0);}
            }else if(!"password".equals(auth))throw new IOException("SSH agent authentication is unavailable on Android");
            int port=h.optInt("port",22);if(port<1||port>65535)throw new IOException("Invalid SSH port");
            Session s=ssh.getSession(h.getString("user"),h.getString("host"),port);
            if("password".equals(auth)){s.setPassword(h.optString("password"));s.setConfig("PreferredAuthentications","password,keyboard-interactive");}else s.setConfig("PreferredAuthentications","publickey");
            s.setConfig("StrictHostKeyChecking","yes");s.setServerAliveInterval(15000);s.setServerAliveCountMax(4);
            s.setHostKeyRepository(new HostKeyRepository(){
                public int check(String name,byte[] key){try{String fp=Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(key),Base64.NO_WRAP|Base64.NO_PADDING);JSONObject current=host(id);String known=current.optString("fp");if(!known.isEmpty())return known.equals(fp)?OK:CHANGED;if(!confirmKey(name,fp))return CHANGED;current.put("fp",fp);update(current);return OK;}catch(Exception e){return CHANGED;}}
                public void add(HostKey k,UserInfo u){} public void remove(String h,String t){} public void remove(String h,String t,byte[] k){} public String getKnownHostsRepositoryID(){return "RoyalConsole pinned keys";} public HostKey[] getHostKey(){return new HostKey[0];}public HostKey[] getHostKey(String h,String t){return new HostKey[0];}
            });
            try{s.connect(30000);sessions.put(id,s);return s;}catch(Exception e){s.disconnect();throw e;}
        }
    }
    private void disconnect(String id){Session s=sessions.remove(id);if(s!=null)s.disconnect();}
    private static String q(String s){return "'"+s.replace("'","'\\''")+"'";}
    private static byte[] readLimited(InputStream in,int max) throws IOException {ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>max)throw new IOException("File exceeds size limit");out.write(b,0,n);}return out.toByteArray();}
    private JSONObject run(String id,String cmd) throws Exception {
        ChannelExec c=(ChannelExec)connect(id).openChannel("exec");c.setCommand(cmd);ByteArrayOutputStream o=new ByteArrayOutputStream();c.setOutputStream(o);c.setErrStream(o);
        try{c.connect(15000);long until=System.currentTimeMillis()+45000;while(!c.isClosed()){if(System.currentTimeMillis()>until)throw new IOException("Command timed out");Thread.sleep(40);}return new JSONObject().put("code",c.getExitStatus()).put("out",o.toString("UTF-8"));}finally{c.disconnect();}
    }
    private JSONObject stats(String id) throws Exception {
        String cmd="tmux list-sessions -F '#{session_name} #{session_created} #{pane_pid}' 2>/dev/null | while read n t p; do printf 'S %s %s ' \"$n\" \"$t\"; ps -o %cpu=,rss= -p \"$p\" --ppid \"$p\" | awk '{c+=$1;r+=$2}END{printf \"%.1f %d\\n\",c,r/1024}'; done; printf 'H '; vmstat 1 2 | tail -1 | awk '{printf \"%s \",100-$15}'; free -m | awk '/^Mem:/{printf \"%s %s \",$3,$2}'; df -P / | awk 'NR==2{print $5}'";
        JSONObject consoles=new JSONObject(),h=null;for(String line:run(id,cmd).optString("out").split("\n")){String[] p=line.trim().split("\\s+");try{if(p.length>=5&&p[0].equals("S"))consoles.put(p[1],new JSONObject().put("created",Long.parseLong(p[2])).put("cpu",Double.parseDouble(p[3])).put("ram",Integer.parseInt(p[4])));if(p.length>=5&&p[0].equals("H"))h=new JSONObject().put("cpu",Double.parseDouble(p[1])).put("used",Integer.parseInt(p[2])).put("total",Integer.parseInt(p[3])).put("disk",p[4]);}catch(Exception ignored){}}
        return new JSONObject().put("consoles",consoles).put("host",h==null?JSONObject.NULL:h);
    }
    private JSONObject action(String id,String a,JSONObject c) throws Exception {
        String n=q(c.getString("name")),cmd;switch(a){
            case "start":String dir=c.optString("dir","~");if(dir.isEmpty())dir="~";String start=c.optString("cmd","bash");if(start.isEmpty())start="bash";cmd="tmux new-session -d -s "+n+" -c "+(dir.equals("~")?"\"$HOME\"":dir.startsWith("~/")?"\"$HOME\"/"+q(dir.substring(2)):q(dir))+" "+q(start);break;
            case "stop":String stop=c.optString("stop","stop");if(stop.isEmpty())stop="stop";cmd="tmux send-keys -t "+n+" -l -- "+q(stop)+" && tmux send-keys -t "+n+" Enter";break;
            case "kill":cmd="tmux kill-session -t "+n;break;
            case "send":cmd="tmux send-keys -t "+n+" -l -- "+q(c.getString("text"))+" && tmux send-keys -t "+n+" Enter";break;
            default:throw new IOException("Unknown action");}return run(id,cmd);
    }
    private int open(String id,Object spec,int cols,int rows) throws Exception {
        Session s=connect(id);Channel c;String command=null;
        if(spec instanceof JSONObject)command=((JSONObject)spec).getString("cmd");else if(spec instanceof String&&!((String)spec).isEmpty())command="tmux set-option -q -t "+q((String)spec)+" status off \\; attach-session -t "+q((String)spec);
        if(command!=null){ChannelExec e=(ChannelExec)s.openChannel("exec");e.setCommand(command);e.setPty(true);e.setPtyType("xterm-256color",cols,rows,0,0);c=e;}else{ChannelShell sh=(ChannelShell)s.openChannel("shell");sh.setPtyType("xterm-256color",cols,rows,0,0);c=sh;}
        InputStream in=c.getInputStream();if(c instanceof ChannelExec)((ChannelExec)c).setErrStream(new OutputStream(){public void write(int b){}});
        int sid=next.incrementAndGet();c.connect(15000);terminals.put(sid,c);
        work.execute(()->{try(Reader r=new InputStreamReader(in,StandardCharsets.UTF_8)){char[] buf=new char[4096];int n;while((n=r.read(buf))!=-1)event("data",sid,new String(buf,0,n));}catch(Exception e){event("data",sid,"\r\n"+e.getMessage()+"\r\n");}finally{terminals.remove(sid);c.disconnect();event("exit",sid);}});
        return sid;
    }
    private ChannelSftp sftp(String id) throws Exception {ChannelSftp c=(ChannelSftp)connect(id).openChannel("sftp");c.connect(15000);return c;}
    private Intent picker(Intent request) throws Exception {
        CompletableFuture<Intent> f=new CompletableFuture<>();synchronized(this){if(selection!=null)throw new IOException("Another file picker is open");selection=f;}
        runOnUiThread(()->{try{startActivityForResult(request,PICK);}catch(Exception e){f.completeExceptionally(e);}});
        try{return f.get(10,TimeUnit.MINUTES);}finally{synchronized(this){if(selection==f)selection=null;}}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==PICK){CompletableFuture<Intent> f; synchronized(this){f=selection;}if(f!=null)f.complete(result==RESULT_OK?data:null);}}
    private Intent openDoc(boolean multiple){return new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION).putExtra(Intent.EXTRA_ALLOW_MULTIPLE,multiple);}
    private String name(Uri uri){try(android.database.Cursor c=getContentResolver().query(uri,null,null,null,null)){if(c!=null&&c.moveToFirst()){int i=c.getColumnIndex(OpenableColumns.DISPLAY_NAME);if(i>=0)return c.getString(i);}}return "upload";}
    private Object file(String id,String op,JSONArray a) throws Exception {
        if(op.equals("rm"))return run(id,"rm -rf -- "+q(a.getString(2)));
        if(op.equals("upload")){
            Intent result=picker(openDoc(true));if(result==null)return null;ArrayList<Uri> uris=new ArrayList<>();if(result.getClipData()!=null){for(int i=0;i<result.getClipData().getItemCount();i++)uris.add(result.getClipData().getItemAt(i).getUri());}else if(result.getData()!=null)uris.add(result.getData());
            ChannelSftp c=sftp(id);try{for(Uri u:uris){String n=name(u);if(n.isEmpty()||n.equals(".")||n.equals("..")||n.contains("/"))throw new IOException("Invalid filename");try(InputStream in=getContentResolver().openInputStream(u)){if(in==null)throw new IOException("Cannot read file");c.put(in,a.getString(2)+"/"+n);}}}finally{c.disconnect();}return null;
        }
        if(op.equals("download")){
            String p=a.getString(2);Intent result=picker(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/octet-stream").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,p.substring(p.lastIndexOf('/')+1)));if(result==null)return null;
            ChannelSftp c=sftp(id);try(OutputStream out=getContentResolver().openOutputStream(result.getData(),"w")){if(out==null)throw new IOException("Cannot write file");c.get(p,out);}finally{c.disconnect();}return null;
        }
        ChannelSftp c=sftp(id);try{switch(op){
            case "home":return c.realpath(".");
            case "ls":JSONArray list=new JSONArray();for(ChannelSftp.LsEntry entry:c.ls(a.getString(2))){String n=entry.getFilename();if(n.equals(".")||n.equals(".."))continue;SftpATTRS at=entry.getAttrs();if(at.isLink())try{at=c.stat(a.getString(2)+"/"+n);}catch(Exception ignored){}list.put(new JSONObject().put("name",n).put("dir",at.isDir()).put("size",at.getSize()).put("mtime",at.getMTime()));}return list;
            case "read":try(InputStream in=c.get(a.getString(2))){return new String(readLimited(in,5*1024*1024),StandardCharsets.UTF_8);}
            case "write":String path=a.getString(2),text=a.getString(3);if(path.toLowerCase(Locale.ROOT).matches(".*\\.ya?ml$")){try{for(Object x:new Yaml(new SafeConstructor(new LoaderOptions())).loadAll(text)){} }catch(Exception e){return new JSONObject().put("err",e.getMessage());}}try(InputStream in=new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8))){c.put(in,path);}return null;
            case "rename":c.rename(a.getString(2),a.getString(3));return null;
            default:throw new IOException("Unsupported file operation");
        }}finally{c.disconnect();}
    }
    private Object dispatch(String op,JSONArray a) throws Exception {
        switch(op){
            case "hosts":return publicHosts();case "saveHost":return saveHost(a.getJSONObject(0));case "delHost":deleteHost(a.getString(0));return null;
            case "connect":connect(a.getString(0));return true;case "disconnect":disconnect(a.getString(0));return null;case "run":return run(a.getString(0),a.getString(1));case "stats":return stats(a.getString(0));case "action":return action(a.getString(0),a.getString(1),a.getJSONObject(2));
            case "open":return open(a.getString(0),a.opt(1),a.getInt(2),a.getInt(3));
            case "write":{Channel c=terminals.get(a.getInt(0));if(c!=null){OutputStream out=c.getOutputStream();out.write(a.getString(1).getBytes(StandardCharsets.UTF_8));out.flush();}return null;}
            case "resize":{Channel c=terminals.get(a.getInt(0));if(c instanceof ChannelShell)((ChannelShell)c).setPtySize(a.getInt(1),a.getInt(2),0,0);else if(c instanceof ChannelExec)((ChannelExec)c).setPtySize(a.getInt(1),a.getInt(2),0,0);return null;}
            case "close":{Channel c=terminals.remove(a.getInt(0));if(c!=null)c.disconnect();return null;}
            case "scroll":{String n=q(a.getString(1));int d=a.getInt(2);if(d==0)return null;return run(a.getString(0),d<0?"tmux copy-mode -e -t "+n+" \\; send-keys -X -N "+(-d)+" -t "+n+" scroll-up":"tmux send-keys -X -N "+d+" -t "+n+" scroll-down");}
            case "cancel":return run(a.getString(0),"tmux send-keys -X -t "+q(a.getString(1))+" cancel");
            case "copy":{CompletableFuture<Boolean> f=new CompletableFuture<>();runOnUiThread(()->{((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("RoyalConsole",a.optString(0)));f.complete(true);});return f.get(10,TimeUnit.SECONDS);}
            case "paste":{CompletableFuture<String> f=new CompletableFuture<>();runOnUiThread(()->{ClipboardManager c=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);ClipData clip=c.getPrimaryClip();f.complete(clip==null||clip.getItemCount()==0?"":clip.getItemAt(0).coerceToText(this).toString());});return f.get(10,TimeUnit.SECONDS);}
            case "pickKey":{Intent r=picker(openDoc(false));if(r==null||r.getData()==null)return null;getContentResolver().takePersistableUriPermission(r.getData(),Intent.FLAG_GRANT_READ_URI_PERMISSION);return r.getData().toString();}
            case "fs":return file(a.getString(0),a.getString(1),a);
            default:throw new IOException("Unknown bridge operation");
        }
    }
    @Override protected void onDestroy(){destroyed=true;for(Channel c:terminals.values())c.disconnect();for(Session s:sessions.values())s.disconnect();work.shutdownNow();input.shutdownNow();if(web!=null){web.removeJavascriptInterface("Native");web.destroy();}super.onDestroy();}
}
