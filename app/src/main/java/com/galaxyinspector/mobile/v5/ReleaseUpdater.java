package com.galaxyinspector.mobile.v5;
import android.app.Activity;
import android.content.Intent;
import android.content.ClipData;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import org.json.JSONObject;
import org.json.JSONArray;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.concurrent.*;
import java.util.Locale;
final class ReleaseUpdater {
    static final String CERT_SHA256="f564ddaa34423fbe5d820bc5e4acb23517b139c2ceb66e066a82e6f1bb1502a6";
    static final String PACKAGE="com.phoneinspector.mobile";
    static final String API="https://api.github.com/repos/asgharssibil/GalaxyInspector/releases/latest";
    static final String ASSET_ROOT="https://github.com/asgharssibil/GalaxyInspector/releases/download/";
    static final long MAX_APK=100L*1024*1024;
    private final Activity a;
    private final ExecutorService executor=Executors.newSingleThreadExecutor();
    private volatile String status="{\"state\":\"idle\",\"message\":\"\"}",state="idle";
    private volatile boolean closed=false;
    private volatile Meta meta;
    private static class Meta {long version,size;String name,sha,url;}
    ReleaseUpdater(Activity activity){a=activity;}
    String status(){return status;}
    private void set(String s,String message,int progress){
        if(closed)return;
        try{JSONObject o=new JSONObject();o.put("state",s);o.put("message",message);o.put("progress",progress);if(meta!=null)o.put("version",meta.name);status=o.toString();state=s;}catch(Exception ignored){}
    }
    private static long code(PackageInfo p){return Build.VERSION.SDK_INT>=28?p.getLongVersionCode():p.versionCode;}
    private PackageInfo installed() throws Exception {return a.getPackageManager().getPackageInfo(a.getPackageName(),signatureFlag());}
    private static int signatureFlag(){return Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;}
    private static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte v:b)s.append(String.format(Locale.ROOT,"%02x",v&255));return s.toString();}
    private static boolean trusted(PackageInfo p)throws Exception{
        Signature[] signatures=Build.VERSION.SDK_INT>=28?(p.signingInfo==null?null:p.signingInfo.getApkContentsSigners()):p.signatures;
        return signatures!=null&&signatures.length==1&&CERT_SHA256.equals(hex(MessageDigest.getInstance("SHA-256").digest(signatures[0].toByteArray())));
    }
    private static boolean permitted(URL u){
        String host=u.getHost().toLowerCase(Locale.ROOT);
        return "https".equals(u.getProtocol())&&u.getUserInfo()==null&&(u.getPort()==-1||u.getPort()==443)&&
          (host.equals("github.com")||host.equals("api.github.com")||host.equals("release-assets.githubusercontent.com")||host.equals("objects.githubusercontent.com")||host.equals("github-releases.githubusercontent.com"));
    }
    private HttpURLConnection connect(String address)throws Exception{
        URL u=new URL(address);
        for(int i=0;i<6;i++){
            if(closed||!permitted(u))throw new IOException("unsafe URL");
            HttpURLConnection c=(HttpURLConnection)u.openConnection();
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(20000);
            c.setRequestProperty("User-Agent","PhoneInspector-Updater");c.setRequestProperty("Accept",u.getHost().equals("api.github.com")?"application/vnd.github+json":"application/octet-stream");
            int response=c.getResponseCode();
            if(response==200)return c;
            String location=c.getHeaderField("Location");c.disconnect();
            if(response>=300&&response<400&&location!=null){u=new URL(u,location);continue;}
            throw new IOException("HTTP "+response);
        }
        throw new IOException("redirect limit");
    }
    private byte[] get(String url,int limit)throws Exception{
        HttpURLConnection c=connect(url);
        try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(closed||out.size()+n>limit)throw new IOException("size limit");out.write(b,0,n);}return out.toByteArray();
        }finally{c.disconnect();}
    }
    private static JSONObject asset(JSONArray assets,String tag,String name)throws Exception{
        for(int i=0;i<assets.length();i++){
            JSONObject o=assets.getJSONObject(i);
            if(name.equals(o.optString("name"))&&"uploaded".equals(o.optString("state"))){
                if(!(ASSET_ROOT+tag+"/"+name).equals(o.getString("browser_download_url")))throw new IOException("asset mismatch");
                return o;
            }
        }
        throw new IOException("asset missing");
    }
    synchronized void check(){
        if(closed||"checking".equals(state)||"downloading".equals(state))return;
        meta=null;set("checking","در حال بررسی نسخه جدید از GitHub…",0);
        executor.execute(()->{
            try{
                PackageInfo installed=installed();
                if(!PACKAGE.equals(installed.packageName)||!trusted(installed))throw new IOException("invalid installed certificate");
                JSONObject rel=new JSONObject(new String(get(API,1024*1024),java.nio.charset.StandardCharsets.UTF_8));
                String tag=rel.getString("tag_name");
                if(!tag.matches("v[0-9]+\\.[0-9]+\\.[0-9]+")||rel.optBoolean("draft")||rel.optBoolean("prerelease"))throw new IOException("invalid release");
                JSONArray assets=rel.getJSONArray("assets");
                JSONObject manifest=asset(assets,tag,"update.json"),apk=asset(assets,tag,"PhoneInspector.apk");
                JSONObject feed=new JSONObject(new String(get(manifest.getString("browser_download_url"),16384),java.nio.charset.StandardCharsets.UTF_8));
                Meta x=new Meta();x.version=feed.getLong("versionCode");x.name=feed.getString("versionName");x.sha=feed.getString("sha256").toLowerCase(Locale.ROOT);x.size=feed.getLong("size");x.url=apk.getString("browser_download_url");
                if(!PACKAGE.equals(feed.getString("packageName"))||!tag.equals("v"+x.name)||!x.sha.matches("[0-9a-f]{64}")||x.size<1||x.size>MAX_APK||apk.getLong("size")!=x.size||x.version<1)throw new IOException("invalid metadata");
                if(x.version<=code(installed)){set("current","آخرین نسخه نصب است.",0);return;}
                meta=x;set("available","نسخه "+x.name+" آماده دانلود است.",0);
            }catch(Exception e){set("error","بررسی آپدیت ناموفق بود؛ اتصال به GitHub یا اعتبار نسخه را بررسی کن.",0);}
        });
    }
    static File apkFile(Activity a){return new File(a.getCacheDir(),"phone-inspector-update.apk");}
    synchronized void download(){
        if(closed||meta==null||!"available".equals(state))return;
        final Meta x=meta;set("downloading","در حال دانلود نسخه "+x.name+"…",0);
        executor.execute(()->{
            File target=apkFile(a),part=new File(a.getCacheDir(),"phone-inspector-update.part.apk");
            try{
                part.delete();target.delete();MessageDigest hash=MessageDigest.getInstance("SHA-256");
                HttpURLConnection c=connect(x.url);long received=0;
                try(InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(part)){
                    byte[] b=new byte[65536];int n;
                    while((n=in.read(b))!=-1){if(closed||received+n>x.size)throw new IOException("size mismatch");out.write(b,0,n);hash.update(b,0,n);received+=n;set("downloading","در حال دانلود نسخه "+x.name,(int)(100*received/x.size));}
                }finally{c.disconnect();}
                if(received!=x.size||!x.sha.equals(hex(hash.digest())))throw new IOException("hash mismatch");
                PackageInfo p=a.getPackageManager().getPackageArchiveInfo(part.getAbsolutePath(),signatureFlag());
                if(p==null||!PACKAGE.equals(p.packageName)||code(p)!=x.version||code(p)<=code(installed())||!trusted(p))throw new IOException("APK verification failed");
                if(!part.renameTo(target))throw new IOException("rename failed");
                set("ready","دانلود و بررسی امضا انجام شد؛ برای نصب تأیید کن.",100);
            }catch(Exception e){target.delete();set("error","دانلود یا بررسی اصالت فایل ناموفق بود؛ دوباره بررسی نسخه را بزن.",0);}
            finally{part.delete();}
        });
    }
    void install(){
        if(closed||!"ready".equals(state)||!apkFile(a).isFile())return;
        a.runOnUiThread(()->{
            try{
                if(!a.getPackageManager().canRequestPackageInstalls()){
                    a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+a.getPackageName())));
                    set("ready","پس از اجازه نصب از این برنامه، دوباره نصب را بزن.",100);return;
                }
                Uri uri=Uri.parse("content://"+a.getPackageName()+".updates/update.apk");
                Intent i=new Intent(Intent.ACTION_VIEW);i.setDataAndType(uri,"application/vnd.android.package-archive");i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);i.setClipData(ClipData.newRawUri("APK",uri));
                a.startActivity(i);
            }catch(Exception e){set("ready","اندروید اجازه نصب نداد؛ محدودیت‌های امنیتی گوشی را بررسی کن.",100);}
        });
    }
    synchronized void close(){closed=true;executor.shutdownNow();}
}
