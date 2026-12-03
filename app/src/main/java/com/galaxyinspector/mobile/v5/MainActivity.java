package com.galaxyinspector.mobile.v5;

import android.app.*;
import android.content.*;
import android.os.*;
import android.net.nsd.NsdManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiManager;
import android.net.nsd.NsdServiceInfo;
import android.content.pm.PackageManager;
import android.util.AtomicFile;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.cert.CertificateFactory;
import android.hardware.SensorManager;
import android.hardware.camera2.CameraManager;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.webkit.*;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.security.*;
import java.security.cert.Certificate;
import java.math.BigInteger;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import io.github.muntashirakon.adb.AbsAdbConnectionManager;
import io.github.muntashirakon.adb.AdbStream;
import rikka.shizuku.Shizuku;

public class MainActivity extends Activity {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final LinkedBlockingQueue<String> codes=new LinkedBlockingQueue<>(1);
    private static final String SECURE="android.permission.WRITE_SECURE_SETTINGS";
    private static final String WIFI="adb_wifi_enabled";
    private static final String CHANNEL="gi_setup";
    private static final int NOTICE=51;
    private volatile int originalWifi=-1;
    private volatile boolean cancelled=false;
    private volatile boolean pendingConsent=false;
    private BroadcastReceiver codeReceiver;
    private volatile Future<?> job;
    private volatile Thread activeWorker;
    private volatile AdbStream activeStream;
    private volatile Manager manager;
    private volatile String status="{\"state\":\"idle\",\"message\":\"\"}";
    private volatile boolean busy=false;
    private long generation=0;
    private String script;
    private WebView web;
    private ReleaseUpdater updater;
    static class Manager extends AbsAdbConnectionManager {
        final PrivateKey key; final Certificate cert;
        Manager(Context ctx) throws Exception {
            setApi(Build.VERSION.SDK_INT); setTimeout(12,TimeUnit.SECONDS); setHostAddress("127.0.0.1");
            AtomicFile f=new AtomicFile(new File(ctx.getNoBackupFilesDir(),"local-adb-identity"));
            if(f.getBaseFile().exists()){
                try(DataInputStream in=new DataInputStream(f.openRead())){
                    int n=in.readInt();if(n<1||n>8192)throw new IOException("key length");
                    byte[] k=new byte[n];in.readFully(k);int c=in.readInt();if(c<1||c>8192)throw new IOException("cert length");
                    byte[] bytes=new byte[c];in.readFully(bytes);
                    key=KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(k));
                    cert=CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(bytes));
                }
            }else{
                KeyPairGenerator gen=KeyPairGenerator.getInstance("RSA");gen.initialize(2048);KeyPair kp=gen.generateKeyPair();key=kp.getPrivate();
                X500Name name=new X500Name("CN=Phone Inspector 6.0");long now=System.currentTimeMillis();
                cert=new JcaX509CertificateConverter().getCertificate(new JcaX509v3CertificateBuilder(name,new BigInteger(128,new SecureRandom()).add(BigInteger.ONE),new Date(now-86400000L),new Date(now+5L*31536000000L),name,kp.getPublic()).build(new JcaContentSignerBuilder("SHA256withRSA").build(key)));
                FileOutputStream out=f.startWrite();try{DataOutputStream d=new DataOutputStream(out);byte[] k=key.getEncoded(),c=cert.getEncoded();d.writeInt(k.length);d.write(k);d.writeInt(c.length);d.write(c);d.flush();f.finishWrite(out);}catch(Exception e){f.failWrite(out);throw e;}
            }
        }
        @Override protected PrivateKey getPrivateKey(){return key;}
        @Override protected Certificate getCertificate(){return cert;}
        @Override protected String getDeviceName(){return "Phone Inspector 6.0";}
    }
    private static String read(InputStream in,int max) throws IOException {
        try(InputStream input=in; ByteArrayOutputStream out=new ByteArrayOutputStream()) {
            byte[] buf=new byte[4096]; int n; while((n=input.read(buf))!=-1){if(out.size()+n>max)throw new IOException("Output limit");out.write(buf,0,n);}return out.toString("UTF-8");
        }
    }
    private static String file(String path){try{return read(new FileInputStream(path),64000).trim();}catch(Exception e){return "";}}
    private static void put(JSONObject d,String k,Object v){try{d.put(k,v==null?"":String.valueOf(v));}catch(Exception ignored){}}
    private JSONObject snapshot(){JSONObject d=new JSONObject();
        for(String[] pair:new String[][]{{"model",Build.MODEL},{"manufacturer",Build.MANUFACTURER},{"brand",Build.BRAND},{"device",Build.DEVICE},{"product",Build.PRODUCT},{"hardware",Build.HARDWARE},{"board",Build.BOARD},{"bootloader",Build.BOOTLOADER},{"build_id",Build.ID},{"display_build",Build.DISPLAY},{"fingerprint",Build.FINGERPRINT},{"build_type",Build.TYPE},{"build_tags",Build.TAGS},{"soc",Build.VERSION.SDK_INT>=31?Build.SOC_MODEL:Build.HARDWARE},{"soc_maker",Build.VERSION.SDK_INT>=31?Build.SOC_MANUFACTURER:""},{"android",Build.VERSION.RELEASE},{"patch",Build.VERSION.SECURITY_PATCH},{"incremental",Build.VERSION.INCREMENTAL},{"radio",Build.getRadioVersion()},{"abis",Arrays.toString(Build.SUPPORTED_ABIS)}})put(d,pair[0],pair[1]);
        put(d,"sdk",Build.VERSION.SDK_INT);put(d,"uptime_ms",SystemClock.elapsedRealtime());put(d,"cores",Runtime.getRuntime().availableProcessors());put(d,"boot_count",Settings.Global.getInt(getContentResolver(),"boot_count",-1));
        Intent b=registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if(b!=null){for(String k:new String[]{"level","scale","health","status","plugged","temperature","voltage","cycle_count"})put(d,k,b.getIntExtra(k,Integer.MIN_VALUE));put(d,"cycle_count_alt",b.getIntExtra("android.os.extra.CYCLE_COUNT",Integer.MIN_VALUE));put(d,"technology",b.getStringExtra("technology"));for(String[] p:new String[][]{{"samsung_asoc","asoc"},{"samsung_bsoh","bsoh"},{"samsung_usage","battery_usage"}})put(d,p[0],b.getIntExtra(p[1],Integer.MIN_VALUE));}
        BatteryManager bm=getSystemService(BatteryManager.class);if(bm!=null){put(d,"charge_uah",bm.getIntProperty(1));put(d,"current_ua",bm.getIntProperty(2));put(d,"avg_current_ua",bm.getIntProperty(3));put(d,"capacity_percent",bm.getIntProperty(4));put(d,"energy_nwh",bm.getLongProperty(5));}
        ActivityManager.MemoryInfo mem=new ActivityManager.MemoryInfo();getSystemService(ActivityManager.class).getMemoryInfo(mem);put(d,"ram_total",mem.totalMem);put(d,"ram_available",mem.availMem);
        StatFs fs=new StatFs(Environment.getDataDirectory().getPath());put(d,"storage_total",fs.getTotalBytes());put(d,"storage_free",fs.getAvailableBytes());
        DisplayMetrics dm=getResources().getDisplayMetrics();put(d,"screen_width",dm.widthPixels);put(d,"screen_height",dm.heightPixels);put(d,"density_dpi",dm.densityDpi);put(d,"refresh_hz",getWindowManager().getDefaultDisplay().getRefreshRate());
        try{List<android.hardware.Sensor> sensors=getSystemService(SensorManager.class).getSensorList(-1);put(d,"sensor_count",sensors.size());put(d,"sensors",sensors);}catch(Exception ignored){}
        try{put(d,"camera_ids",Arrays.toString(getSystemService(CameraManager.class).getCameraIdList()));}catch(Exception ignored){}
        for(String[] p:new String[][]{{"wifi","wifi"},{"bluetooth","bluetooth"},{"ble","bluetooth_le"},{"nfc","nfc"},{"gps","location.gps"},{"fingerprint_feature","fingerprint"},{"camera_flash","camera.flash"},{"camera_front_feature","camera.front"},{"mic","microphone"},{"usb_host","usb.host"},{"usb_accessory","usb.accessory"},{"accelerometer","sensor.accelerometer"},{"gyro","sensor.gyroscope"},{"compass","sensor.compass"},{"proximity","sensor.proximity"},{"light_sensor","sensor.light"},{"barometer","sensor.barometer"},{"step_counter","sensor.stepcounter"},{"telephony","telephony"},{"multitouch","touchscreen.multitouch"}})put(d,"feature_"+p[0],getPackageManager().hasSystemFeature("android.hardware."+p[1]));
        put(d,"asoc",file("/sys/class/power_supply/battery/fg_asoc"));
        put(d,"bsoh",file("/sys/class/power_supply/battery/battery_bsoh"));
        put(d,"usage",file("/sys/class/power_supply/battery/battery_cycle"));
        put(d,"cycle_sys",file("/sys/class/power_supply/battery/cycle_count"));
        put(d,"cycle_bms",file("/sys/class/power_supply/bms/cycle_count"));
        put(d,"first_use",file("/sys/class/power_supply/battery/batt_first_use_date"));
        put(d,"first_use_alt",file("/sys/class/power_supply/battery/first_use_date"));
        put(d,"manufacture_date",file("/sys/class/power_supply/battery/manufacture_date"));
        put(d,"battery_serial",file("/sys/class/power_supply/battery/serial_number"));
        put(d,"full_charge",file("/sys/class/power_supply/battery/charge_full"));
        put(d,"design_charge",file("/sys/class/power_supply/battery/charge_full_design"));
        put(d,"battery_vendor",file("/sys/class/power_supply/battery/manufacturer"));
        put(d,"battery_type",file("/sys/class/power_supply/battery/batt_type"));
        put(d,"battery_auth",file("/sys/class/power_supply/battery/authentic"));
        put(d,"panel",file("/sys/class/lcd/panel/lcd_type"));
        put(d,"panel_id",file("/sys/class/lcd/panel/window_type"));
        put(d,"camera_rear",file("/sys/class/camera/rear/rear_camfw"));
        put(d,"camera_front",file("/sys/class/camera/front/front_camfw"));
        put(d,"ufs_life",file("/sys/class/scsi_host/host0/lt"));
        put(d,"ufs_eol",file("/sys/class/scsi_host/host0/eol"));
        put(d,"cpuinfo",file("/proc/cpuinfo"));
        put(d,"meminfo",file("/proc/meminfo"));
        put(d,"max_cpu",file("/sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_max_freq"));
        return d;
    }
    @Override public void onCreate(Bundle b){super.onCreate(b);setupNotice();updater=new ReleaseUpdater(this);try{
        script=read(getAssets().open("scan.sh"),24000);
        String html=read(getAssets().open("index.html"),200000).replace("__NATIVE_JSON__",snapshot().toString().replace("<","\\u003c").replace("\u2028","\\u2028").replace("\u2029","\\u2029"));
        web=new WebView(this);web.getSettings().setJavaScriptEnabled(true);web.getSettings().setDomStorageEnabled(true);web.getSettings().setAllowFileAccess(false);web.getSettings().setAllowContentAccess(false);web.getSettings().setBlockNetworkLoads(true);
        web.setWebViewClient(new WebViewClient(){@Override public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r){return true;}});
        web.addJavascriptInterface(new Bridge(),"GalaxyNative");android.widget.FrameLayout root=new android.widget.FrameLayout(this);root.setBackgroundColor(0xff0b1220);root.addView(web,new android.widget.FrameLayout.LayoutParams(-1,-1));root.setOnApplyWindowInsetsListener((v,insets)->{if(Build.VERSION.SDK_INT>=30){android.graphics.Insets bars=insets.getInsets(android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout());v.setPadding(bars.left,bars.top,bars.right,bars.bottom);}else{v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());}return insets;});setContentView(root);root.requestApplyInsets();web.loadDataWithBaseURL("https://galaxyinspector.invalid/",html,"text/html","UTF-8",null);
    }catch(Exception e){android.widget.TextView t=new android.widget.TextView(this);t.setText("Initialization error: "+e.getClass().getSimpleName());setContentView(t);}}
    private synchronized void update(long id,String state,String msg,String raw){if(id!=generation)return;JSONObject j=new JSONObject();put(j,"state",state);put(j,"message",msg);put(j,"raw",raw);put(j,"source",scanSource);status=j.toString();}
    private static int port(String s){if(s==null||!s.matches("[0-9]{1,5}"))throw new IllegalArgumentException();int p=Integer.parseInt(s);if(p<1||p>65535)throw new IllegalArgumentException();return p;}
    private boolean complete(String raw){List<String> l=Arrays.asList(raw.replace("\r","").split("\n"));return l.contains("GI_SCAN_V5_BEGIN")&&l.contains("GI_SCAN_V5_END")&&l.contains("scan_uid=2000")&&l.contains("device_model="+Build.MODEL);}
    private String runScan(Manager m,int p) throws Exception {
        if(!m.isConnected())throw new IOException("Not connected");
        // Fixed asset only; no externally provided command or host.
        String command="shell:/system/bin/timeout 90 /system/bin/sh -c '"+script.replace("'","'\\''")+"'";
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try(AdbStream stream=m.openStream(command)){activeStream=stream;try(InputStream in=stream.openInputStream()){
            byte[] buf=new byte[4096];while(true){int n;try{n=in.read(buf);}catch(IOException e){if(complete(out.toString("UTF-8")))break;throw e;}if(n<0)break;if(out.size()+n>180000)throw new IOException("Output limit");out.write(buf,0,n);if(complete(out.toString("UTF-8")))break;}
        }}finally{activeStream=null;}
        String raw=out.toString("UTF-8");if(!complete(raw))throw new IOException("Incomplete or different device");return raw;
    }
    // Only the platform's local-only hotspot API, with user consent. No tethered
    // internet, legacy TCP port, root, or hidden privilege escalation.
    private volatile boolean pendingHotspot,pendingShizuku;
    private volatile String scanSource="Local ADB / Shell UID 2000";
    private static final int SCAN_PERMISSIONS=61;
    private boolean connectedWifi(){
        try{
            ConnectivityManager cm=getSystemService(ConnectivityManager.class);
            if(cm==null)return false;
            for(Network n:cm.getAllNetworks()){
                NetworkCapabilities c=cm.getNetworkCapabilities(n);
                if(c!=null&&c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))return true;
            }
        }catch(Exception ignored){}
        return false;
    }
    private String hotspotPermission(){
        return Build.VERSION.SDK_INT>=33?"android.permission.NEARBY_WIFI_DEVICES":"android.permission.ACCESS_FINE_LOCATION";
    }
    private boolean hotspotAllowed(){
        return checkSelfPermission(hotspotPermission())==PackageManager.PERMISSION_GRANTED;
    }
    private static final class LocalHotspot implements AutoCloseable {
        private WifiManager.LocalOnlyHotspotReservation reservation;
        private boolean closed;
        private final CountDownLatch ready=new CountDownLatch(1);
        synchronized void accept(WifiManager.LocalOnlyHotspotReservation r){
            if(closed){r.close();return;}
            reservation=r;ready.countDown();
        }
        synchronized void stopped(){reservation=null;ready.countDown();}
        synchronized boolean active(){return !closed&&reservation!=null;}
        @Override public synchronized void close(){
            closed=true;
            if(reservation!=null){try{reservation.close();}catch(Exception ignored){}reservation=null;}
            ready.countDown();
        }
    }
    private LocalHotspot requestLocalHotspot(long id) throws InterruptedException {
        if(!hotspotAllowed()||!foreground)return null;
        WifiManager wm=(WifiManager)getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if(wm==null)return null;
        final LocalHotspot lease=new LocalHotspot();
        update(id,"busy","در حال ساخت هات‌اسپات محلی بدون اینترنت…","");
        runOnUiThread(()->{
            if(cancelled||!busy||generation!=id){lease.close();return;}
            try{
                wm.startLocalOnlyHotspot(new WifiManager.LocalOnlyHotspotCallback(){
                    @Override public void onStarted(WifiManager.LocalOnlyHotspotReservation r){lease.accept(r);}
                    @Override public void onStopped(){lease.stopped();}
                    @Override public void onFailed(int reason){lease.stopped();}
                },new Handler(Looper.getMainLooper()));
            }catch(Exception e){lease.close();}
        });
        try{
            long until=SystemClock.elapsedRealtime()+12000;
            while(SystemClock.elapsedRealtime()<until){checkCancel();if(lease.ready.await(250,TimeUnit.MILLISECONDS))break;}
            if(!lease.active()){lease.close();return null;}
            // Wait for the interface before initiating any DNS-SD discovery.
            Thread.sleep(800);checkCancel();
            return lease;
        }catch(InterruptedException e){lease.close();throw e;}
    }
    private boolean secure(){return checkSelfPermission(SECURE)==PackageManager.PERMISSION_GRANTED;}
    private int wifi(){try{return Settings.Global.getInt(getContentResolver(),WIFI,-1);}catch(Exception e){return -1;}}
    private boolean setWifi(int value){try{return secure()&&Settings.Global.putInt(getContentResolver(),WIFI,value);}catch(Exception e){return false;}}
    private void checkCancel() throws InterruptedException {if(cancelled||Thread.currentThread().isInterrupted())throw new InterruptedException();}
    private void setupNotice(){
        NotificationManager nm=getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL,"اتصال امن برای تست",NotificationManager.IMPORTANCE_HIGH));
        codeReceiver=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){
            if(!busy||!getPackageName().concat(".PAIR_CODE").equals(i.getAction()))return;
            Bundle b=RemoteInput.getResultsFromIntent(i);if(b!=null){CharSequence v=b.getCharSequence("code");if(v!=null)submitCode(v.toString());}
        }};
        IntentFilter filter=new IntentFilter(getPackageName()+".PAIR_CODE");
        if(Build.VERSION.SDK_INT>=33)registerReceiver(codeReceiver,filter,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(codeReceiver,filter);
    }
    private void notice(String msg,boolean reply){
        runOnUiThread(()->{try{
            Notification.Builder b=new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_menu_search).setContentTitle("Phone Inspector").setContentText(msg).setStyle(new Notification.BigTextStyle().bigText(msg)).setOnlyAlertOnce(true).setOngoing(true);
            Intent back=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP);
            b.setContentIntent(PendingIntent.getActivity(this,51,back,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
            if(reply){
                Intent i=new Intent(getPackageName()+".PAIR_CODE").setPackage(getPackageName());
                PendingIntent pi=PendingIntent.getBroadcast(this,52,i,PendingIntent.FLAG_MUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
                RemoteInput input=new RemoteInput.Builder("code").setLabel("کد ۶ رقمی").build();
                b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_edit,"وارد کردن کد",pi).addRemoteInput(input).build());
            }
            getSystemService(NotificationManager.class).notify(NOTICE,b.build());
        }catch(Exception ignored){}});
    }
    private void clearNotice(){runOnUiThread(()->getSystemService(NotificationManager.class).cancel(NOTICE));}
    private void openWireless(){
        runOnUiThread(()->{
            try{startActivity(new Intent("android.settings.WIRELESS_DEBUGGING_SETTINGS"));return;}catch(Exception ignored){}
            try{startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));}catch(Exception e){try{startActivity(new Intent(Settings.ACTION_DEVICE_INFO_SETTINGS));}catch(Exception ignored){}}
        });
    }
    private String submitCode(String code){
        if(!busy||code==null)return "invalid";
        code=code.trim().replace('۰','0').replace('۱','1').replace('۲','2').replace('۳','3').replace('۴','4').replace('۵','5').replace('۶','6').replace('۷','7').replace('۸','8').replace('۹','9');
        if(!code.matches("[0-9]{6}"))return "invalid";
        codes.clear();codes.offer(code);return "accepted";
    }
    private boolean isLocal(InetAddress addr){
        if(addr==null)return false;if(addr.isLoopbackAddress())return true;
        try{return NetworkInterface.getByInetAddress(addr)!=null;}catch(Exception e){return false;}
    }
    // Discover local ADB TLS services only. Never connect to a network peer.
    private int discover(String type,long millis) throws Exception {
        NsdManager nsd=getSystemService(NsdManager.class);if(nsd==null)throw new IOException("NSD unavailable");
        LinkedBlockingQueue<NsdServiceInfo> found=new LinkedBlockingQueue<>();
        NsdManager.DiscoveryListener dl=new NsdManager.DiscoveryListener(){
            @Override public void onDiscoveryStarted(String s){}
            @Override public void onStartDiscoveryFailed(String s,int e){}
            @Override public void onStopDiscoveryFailed(String s,int e){}
            @Override public void onDiscoveryStopped(String s){}
            @Override public void onServiceFound(NsdServiceInfo s){found.offer(s);}
            @Override public void onServiceLost(NsdServiceInfo s){}
        };
        long end=SystemClock.elapsedRealtime()+millis;
        nsd.discoverServices(type,NsdManager.PROTOCOL_DNS_SD,dl);
        try{
            while(SystemClock.elapsedRealtime()<end){
                checkCancel();NsdServiceInfo s=found.poll(300,TimeUnit.MILLISECONDS);if(s==null)continue;
                CountDownLatch latch=new CountDownLatch(1);java.util.concurrent.atomic.AtomicReference<NsdServiceInfo> result=new java.util.concurrent.atomic.AtomicReference<>();
                try{nsd.resolveService(s,new NsdManager.ResolveListener(){
                    @Override public void onResolveFailed(NsdServiceInfo i,int e){latch.countDown();}
                    @Override public void onServiceResolved(NsdServiceInfo i){result.set(i);latch.countDown();}
                });}catch(Exception e){continue;}
                latch.await(2500,TimeUnit.MILLISECONDS);NsdServiceInfo q=result.get();
                if(q!=null&&isLocal(q.getHost())&&q.getPort()>0&&q.getPort()<=65535)return q.getPort();
            }return -1;
        }finally{try{nsd.stopServiceDiscovery(dl);}catch(Exception ignored){}}
    }
    private int connectLocal(Manager m) throws Exception {
        for(int i=0;i<2;i++){
            checkCancel();int p=discover("_adb-tls-connect._tcp.",6500);
            if(p>0){try{if(m.connect("127.0.0.1",p)||m.isConnected())return p;}catch(Exception e){try{m.disconnect();}catch(Exception ignored){}}}
        }
        throw new IOException("No local TLS connection");
    }
    private boolean grantAuto(Manager m){
        if(secure())return true;
        try(AdbStream stream=m.openStream("shell:pm grant "+getPackageName()+" android.permission.WRITE_SECURE_SETTINGS")){
            activeStream=stream;try(InputStream in=stream.openInputStream()){read(in,16000);}
        }catch(Exception ignored){}finally{activeStream=null;}
        for(int i=0;i<10&&!secure();i++){try{Thread.sleep(100);}catch(InterruptedException e){Thread.currentThread().interrupt();break;}}
        return secure();
    }
    private String restore(Manager m,int initial){
        if(Build.VERSION.SDK_INT>=37)return "اتصال قطع شد؛ به علت محدودیت مشاهده وضعیت Debugging در Android 17، تنظیم اولیه را دستی بررسی کن." ;
        if(initial==1)return "اتصال قطع شد؛ Wireless debugging از قبل روشن بود و تغییر نکرد.";
        if(initial!=0)return "اتصال قطع شد؛ وضعیت اولیه مشخص نبود، تنظیم را دستی بررسی کن.";
        if(wifi()==0)return "Wireless debugging خاموش است.";
        if(secure())setWifi(0);
        else if(m!=null&&m.isConnected()){
            try(AdbStream stream=m.openStream("shell:settings put global adb_wifi_enabled 0")){
                activeStream=stream;try(InputStream in=stream.openInputStream()){read(in,16000);}
            }catch(Exception ignored){}finally{activeStream=null;}
        }
        for(int i=0;i<15&&wifi()!=0;i++){try{Thread.sleep(100);}catch(InterruptedException e){break;}}
        return wifi()==0?"Wireless debugging به وضعیت خاموش اولیه برگشت.":"خاموش شدن خودکار تأیید نشد؛ Wireless debugging را دستی خاموش کن.";
    }
    private boolean shizukuReady(){
        try{return Shizuku.pingBinder()&&!Shizuku.isPreV11()&&Shizuku.getUid()==2000&&Shizuku.checkSelfPermission()==PackageManager.PERMISSION_GRANTED;}catch(Exception|LinkageError e){return false;}
    }
    private boolean authorizeShizuku(long id) throws InterruptedException {
        if(shizukuReady())return true;
        try{
            if(!Shizuku.pingBinder()||Shizuku.isPreV11()||Shizuku.shouldShowRequestPermissionRationale())return false;
            CountDownLatch result=new CountDownLatch(1);
            final int request=663;
            Shizuku.OnRequestPermissionResultListener listener=(code,grant)->{if(code==request)result.countDown();};
            Shizuku.addRequestPermissionResultListener(listener);
            try{
                update(id,"busy","در صورت نمایش پیام Shizuku، دسترسی اسکن خواندنی را تأیید کن.","");
                runOnUiThread(()->{try{if(!cancelled&&busy)Shizuku.requestPermission(request);else result.countDown();}catch(Exception e){result.countDown();}});
                long end=SystemClock.elapsedRealtime()+25000;
                while(SystemClock.elapsedRealtime()<end){checkCancel();if(result.await(250,TimeUnit.MILLISECONDS))break;}
                return shizukuReady();
            }finally{Shizuku.removeRequestPermissionResultListener(listener);}
        }catch(InterruptedException e){throw e;}catch(Exception|LinkageError e){return false;}
    }
    private String scanWithShizuku(long id) throws Exception {
        if(!authorizeShizuku(id))return "";
        final Shizuku.UserServiceArgs args=new Shizuku.UserServiceArgs(new ComponentName(getPackageName(),ShellScanService.class.getName())).processNameSuffix("readonly_scan").daemon(false).version(15);
        final CountDownLatch ready=new CountDownLatch(1);
        final java.util.concurrent.atomic.AtomicReference<IBinder> binder=new java.util.concurrent.atomic.AtomicReference<>();
        final ServiceConnection conn=new ServiceConnection(){
            @Override public void onServiceConnected(ComponentName n,IBinder b){binder.set(b);ready.countDown();}
            @Override public void onServiceDisconnected(ComponentName n){binder.set(null);ready.countDown();}
        };
        try{
            Shizuku.bindUserService(args,conn);
            long end=SystemClock.elapsedRealtime()+12000;
            while(SystemClock.elapsedRealtime()<end){checkCancel();if(ready.await(250,TimeUnit.MILLISECONDS))break;}
            IBinder service=binder.get();if(service==null)throw new IOException("Shizuku service unavailable");
            update(id,"busy","در حال اسکن خواندنی با سرویس مجاز Shizuku…","");
            Parcel data=Parcel.obtain(),reply=Parcel.obtain();
            try{
                data.writeInterfaceToken(ShellScanService.DESCRIPTOR);
                if(!service.transact(ShellScanService.SCAN,data,reply,0))throw new IOException("Shizuku scan unavailable");
                reply.readException();String raw=reply.readString();checkCancel();
                if(raw==null||!complete(raw))throw new IOException("Shizuku report incomplete");
                return raw;
            }finally{data.recycle();reply.recycle();}
        }finally{
            try{Shizuku.unbindUserService(args,conn,true);}catch(Exception ignored){}
        }
    }
    private synchronized String startEasy(boolean auto,boolean hotspot,boolean shizuku){
        if(capacityActive||busy)return "busy";
        if(Build.VERSION.SDK_INT<30)return "unsupported";
        busy=true;cancelled=false;codes.clear();originalWifi=Build.VERSION.SDK_INT>=37?-1:wifi();scanSource="Local ADB / Shell UID 2000";
        getPreferences(MODE_PRIVATE).edit().putBoolean("auto_opt_in",auto).putBoolean("hotspot_opt_in",hotspot).apply();
        pendingConsent=auto;pendingHotspot=hotspot;pendingShizuku=shizuku;
        final long id=++generation;update(id,"busy","آماده‌سازی تست…","");
        runOnUiThread(()->{
            ArrayList<String> permissions=new ArrayList<>();
            if(Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=PackageManager.PERMISSION_GRANTED)permissions.add("android.permission.POST_NOTIFICATIONS");
            // Public local-only hotspot API is opt-in and may be rejected by any OS.
            if(hotspot&&!connectedWifi()&&!hotspotAllowed()&&!(shizuku&&shizukuReady())){
                if(Build.VERSION.SDK_INT<33)permissions.add("android.permission.ACCESS_COARSE_LOCATION");
                permissions.add(hotspotPermission());
            }
            if(!permissions.isEmpty())requestPermissions(permissions.toArray(new String[0]),SCAN_PERMISSIONS);
            else launchEasy(id,auto,hotspot,shizuku);
        });
        return "started";
    }
    @Override public void onRequestPermissionsResult(int req,String[] permissions,int[] results){
        super.onRequestPermissionsResult(req,permissions,results);
        if(req==SCAN_PERMISSIONS&&busy&&!cancelled)launchEasy(generation,pendingConsent,pendingHotspot,pendingShizuku);
    }
    private void launchEasy(long id,boolean auto,boolean hotspot,boolean shizuku){
        job=worker.submit(()->{
            activeWorker=Thread.currentThread();
            String raw="",error="";Manager m=null;LocalHotspot lease=null;int initial=originalWifi;boolean optGranted=false;boolean offline=false;boolean usedShizuku=false;
            try{
                checkCancel();
                if(shizuku){
                    try{raw=scanWithShizuku(id);if(!raw.isEmpty()){usedShizuku=true;scanSource="Shizuku / Shell UID 2000";return;}}
                    catch(InterruptedException e){throw e;}catch(Exception|LinkageError e){raw="";checkCancel();}
                }
                if(manager==null)manager=new Manager(this);m=manager;
                offline=!connectedWifi();
                // Reuse a still-authorized TLS session if the OS exposes one.
                int p=-1;boolean paired=getPreferences(MODE_PRIVATE).getBoolean("paired",false);
                if(paired){
                    update(id,"busy","در حال بررسی اتصال محلی فعال و مجاز…","");
                    try{p=connectLocal(m);}catch(Exception e){checkCancel();}
                }
                if(offline&&p<0){
                    if(!hotspot)throw new IOException("هات‌اسپات محلی غیرفعال است");
                    lease=requestLocalHotspot(id);
                    if(lease==null)throw new IOException("هات‌اسپات محلی در دسترس نیست یا مجوز داده نشده");
                    update(id,"busy","هات‌اسپات محلی آماده است؛ بررسی امکان اتصال مجاز…","");
                }
                if(p<0&&Build.VERSION.SDK_INT<37&&wifi()!=1&&auto&&secure())setWifi(1);
                if(p<0&&Build.VERSION.SDK_INT<37&&wifi()!=1){
                    if(offline)throw new IOException("سیستم Wireless debugging را روی هات‌اسپات محلی فعال نکرد؛ اتصال خارجی برای اسکن عمیق لازم است");
                    update(id,"busy","Wireless debugging را در صفحه تنظیمات روشن کن؛ در صورت نمایش پیام شبکه، فقط شبکه مورد اعتماد را تأیید کن.","");
                    notice("در تنظیمات Wireless debugging را روشن کن.",false);openWireless();
                    long until=SystemClock.elapsedRealtime()+120000;
                    while(wifi()!=1&&SystemClock.elapsedRealtime()<until){checkCancel();Thread.sleep(500);}
                    if(wifi()!=1)throw new IOException("Wireless debugging is off");
                }
                checkCancel();
                if(p<0&&paired){
                    update(id,"busy","در حال پیدا کردن خودکار اتصال قبلی…","");
                    try{p=connectLocal(m);}catch(Exception e){checkCancel();}
                }
                if(p<0){
                    if(offline)throw new IOException("اتصال مجاز روی هات‌اسپات پیدا نشد. در Android 17 ممکن است سیستم به شبکه Wi-Fi واقعی یا سرویس Shizuku از قبل فعال نیاز داشته باشد");
                    update(id,"busy","در Wireless debugging گزینه Pair device with pairing code را بزن. کد را از اعلان وارد کن؛ در صورت نبود اعلان از Split screen و کادر برنامه استفاده کن.","");
                    notice("Pair device with pairing code را بزن؛ کد را از همین اعلان وارد کن.",true);
                    openWireless();long until=SystemClock.elapsedRealtime()+120000;int pp=-1;
                    while(pp<0&&SystemClock.elapsedRealtime()<until){checkCancel();pp=discover("_adb-tls-pairing._tcp.",6500);}
                    if(pp<0)throw new IOException("Pairing service not found");
                    update(id,"busy","پورت جفت‌سازی پیدا شد. فقط کد شش رقمی را از اعلان یا کادر برنامه وارد کن.","");
                    notice("پورت پیدا شد؛ کد شش رقمی را وارد کن.",true);
                    String code=null;while(code==null&&SystemClock.elapsedRealtime()<until){checkCancel();code=codes.poll(500,TimeUnit.MILLISECONDS);}
                    if(code==null)throw new IOException("Pairing code expired");
                    if(!m.pair("127.0.0.1",pp,code))throw new IOException("Pair rejected");
                    getPreferences(MODE_PRIVATE).edit().putBoolean("paired",true).apply();
                    update(id,"busy","جفت‌سازی موفق؛ اتصال و اسکن خودکار…","");notice("جفت‌سازی موفق؛ به برنامه برگرد.",false);p=connectLocal(m);
                }
                checkCancel();
                if(auto&&Build.VERSION.SDK_INT<37){update(id,"busy","در حال فعال‌سازی اختیاری کنترل اتصال برای دفعات بعد…","");optGranted=grantAuto(m);}
                checkCancel();update(id,"busy","در حال خواندن اطلاعات باتری و قطعات…","");notice("اسکن عمیق در حال اجراست.",false);
                raw=runScan(m,p);
            }catch(InterruptedException e){error="عملیات لغو شد.";}
            catch(Exception|LinkageError e){error="اسکن عمیق کامل نشد: "+String.valueOf(e.getMessage())+". تست‌های عمومی همچنان قابل اجرا هستند.";}
            finally{
                Thread.interrupted();
                String cleanup;try{cleanup=usedShizuku?"اسکن Shizuku پایان یافت؛ تنظیم Debugging تغییر نکرد.":restore(m,initial);}catch(Exception|LinkageError e){cleanup="بازیابی تأیید نشد؛ Wireless debugging را دستی بررسی کن.";}
                if(m!=null)try{m.disconnect();}catch(Exception ignored){}
                if(lease!=null){lease.close();cleanup+=" درخواست هات‌اسپات محلی آزاد شد.";}
                clearNotice();codes.clear();synchronized(MainActivity.this){busy=false;job=null;activeWorker=null;}
                String suffix=" "+cleanup+(auto&&!usedShizuku&&Build.VERSION.SDK_INT<37?(optGranted||secure()?" مجوز اختیاری کنترل اتصال حفظ شد.":" مجوز خودکار تأیید نشد؛ نوبت بعد ممکن است نیاز به روشن کردن دستی باشد."):"");
                if(error.isEmpty()&&!raw.isEmpty()&&!cancelled)update(id,"done","اسکن تکمیل شد."+suffix,raw);else update(id,cancelled?"cancelled":"error",(error.isEmpty()?"عملیات لغو شد.":error)+suffix,"");
            }
        });
    }
    private synchronized void cancel(String reason){
        if(!busy)return;cancelled=true;codes.clear();Thread t=activeWorker;if(t!=null)t.interrupt();
        AdbStream stream=activeStream;if(stream!=null)new Thread(()->{try{stream.close();}catch(Exception ignored){}}).start();
        if(job==null){busy=false;update(generation,"cancelled",reason,"");clearNotice();}
    }
    @Override protected void onDestroy(){cancel("عملیات متوقف شد.");worker.shutdownNow();if(updater!=null)updater.close();try{unregisterReceiver(codeReceiver);}catch(Exception ignored){}if(web!=null){web.removeJavascriptInterface("GalaxyNative");web.destroy();}super.onDestroy();}
    private volatile boolean capacityActive=false, foreground=false;
    @Override protected void onStart(){super.onStart();foreground=true;}
    @Override protected void onStop(){foreground=false;endCapacity();super.onStop();}
    private synchronized void endCapacity(){capacityActive=false;runOnUiThread(()->getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));}
    private synchronized String beginCapacity(String mode){
        if(!foreground)return "برنامه روی صفحه نیست";
        if(busy||capacityActive)return "تست دیگری در حال اجراست";
        if(!"charge".equals(mode)&&!"discharge".equals(mode))return "حالت نامعتبر";
        capacityActive=true;
        runOnUiThread(()->{if(capacityActive&&foreground)getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);});
        return "started";
    }
    private String capacityReading(){
        JSONObject o=new JSONObject();
        try{
            o.put("active",capacityActive&&foreground);o.put("t",SystemClock.elapsedRealtime());
            Intent i=registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if(i==null)return o.toString();
            int level=i.getIntExtra(BatteryManager.EXTRA_LEVEL,-1),scale=i.getIntExtra(BatteryManager.EXTRA_SCALE,-1);
            if(level>=0&&scale>0&&level<=scale)o.put("level",Math.round(100.0*level/scale));
            int temp=i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,Integer.MIN_VALUE);
            if(temp!=Integer.MIN_VALUE)o.put("temp",temp/10.0);
            o.put("plugged",i.getIntExtra(BatteryManager.EXTRA_PLUGGED,-1));
            o.put("status",i.getIntExtra(BatteryManager.EXTRA_STATUS,-1));
            BatteryManager bm=getSystemService(BatteryManager.class);
            if(bm!=null){
                int ua=bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
                int uah=bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
                if(ua!=Integer.MIN_VALUE)o.put("ua",ua);
                if(uah!=Integer.MIN_VALUE&&uah>=0)o.put("uah",uah);
            }
            if(temp>=430||temp==Integer.MIN_VALUE)endCapacity();
        }catch(Exception e){endCapacity();}
        return o.toString();
    }
    private String openVendorApp(){
        if(!"samsung".equalsIgnoreCase(Build.MANUFACTURER))return "unavailable";
        for(String pkg:new String[]{"com.samsung.android.voc","com.samsung.android.app.repaircal"}){
            try{Intent intent=getPackageManager().getLaunchIntentForPackage(pkg);if(intent!=null){runOnUiThread(()->{try{startActivity(intent);}catch(Exception ignored){}});return "launched";}}catch(Exception ignored){}
        }
        return "unavailable";
    }
    final class Bridge {
        @JavascriptInterface public String updateStatus(){return updater.status();}
        @JavascriptInterface public void updateCheck(){updater.check();}
        @JavascriptInterface public void updateDownload(){if(!busy&&!capacityActive)updater.download();}
        @JavascriptInterface public void updateInstall(){if(!busy&&!capacityActive)updater.install();}
        @JavascriptInterface public String capacityStart(String mode){return beginCapacity(mode);}
        @JavascriptInterface public String capacitySample(){return capacityReading();}
        @JavascriptInterface public void capacityStop(){endCapacity();}
        @JavascriptInterface public String localStatus(){return status;}
        @JavascriptInterface public String startEasy(boolean auto,boolean hotspot,boolean shizuku){return MainActivity.this.startEasy(auto,hotspot,shizuku);}
        @JavascriptInterface public String nativeSnapshot(){return snapshot().toString();}
        @JavascriptInterface public String shizukuStatus(){return shizukuReady()?"ready":Shizuku.pingBinder()?"permission":"inactive";}
        @JavascriptInterface public String openVendorDiagnostics(){return openVendorApp();}
        @JavascriptInterface public boolean hotspotPreference(){return getPreferences(MODE_PRIVATE).getBoolean("hotspot_opt_in",true);}
        @JavascriptInterface public String submitCode(String code){return MainActivity.this.submitCode(code);}
        @JavascriptInterface public void openWirelessSettings(){openWireless();}
        @JavascriptInterface public String secureStatus(){return secure()?"granted":"not granted";}
        @JavascriptInterface public boolean autoPreference(){return getPreferences(MODE_PRIVATE).getBoolean("auto_opt_in",false);}
        @JavascriptInterface public void cancelLocal(){cancel("لغو شد.");}
        @JavascriptInterface public String launch(String action){if(action==null||!action.matches("android\\.(settings\\.[A-Z_]+|media\\.action\\.[A-Z_]+|intent\\.action\\.[A-Z_]+)"))return "unavailable";try{Intent i=new Intent(action);if(i.resolveActivity(getPackageManager())==null)return "unavailable";startActivity(i);return "launched";}catch(Exception e){return "unavailable";}}
        @JavascriptInterface public String vibrateTest(){try{getSystemService(Vibrator.class).vibrate(VibrationEffect.createOneShot(450,VibrationEffect.DEFAULT_AMPLITUDE));return "requested";}catch(Exception e){return "unavailable";}}
        @JavascriptInterface public String storageTest(){File f=null;try{f=File.createTempFile("gi-test-",".tmp",getCacheDir());try(FileOutputStream o=new FileOutputStream(f)){o.write(83);}try(FileInputStream in=new FileInputStream(f)){return String.valueOf(in.read());}}catch(Exception e){return "unavailable";}finally{if(f!=null)f.delete();}}
    }
}
