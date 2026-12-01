package com.galaxyinspector.mobile.v5;

import android.app.*;
import android.content.*;
import android.os.*;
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

public class MainActivity extends Activity {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ScheduledExecutorService timer=Executors.newSingleThreadScheduledExecutor();
    private volatile Future<?> job;
    private volatile AdbStream activeStream;
    private volatile Manager manager;
    private volatile String status="{\"state\":\"idle\",\"message\":\"\"}";
    private volatile boolean busy=false;
    private long generation=0;
    private String script;
    private WebView web;
    static class Manager extends AbsAdbConnectionManager {
        final java.security.KeyPair key; final Certificate cert;
        Manager() throws Exception {
            setApi(Build.VERSION.SDK_INT); setTimeout(15,TimeUnit.SECONDS);
            setHostAddress("127.0.0.1");
            KeyPairGenerator g=KeyPairGenerator.getInstance("RSA"); g.initialize(2048); key=g.generateKeyPair();
            X500Name name=new X500Name("CN=Galaxy Inspector V5");
            long now=System.currentTimeMillis();
            cert=new JcaX509CertificateConverter().getCertificate(new JcaX509v3CertificateBuilder(name,new BigInteger(128,new SecureRandom()).add(BigInteger.ONE),new Date(now-86400000L),new Date(now+31536000000L),name,key.getPublic()).build(new JcaContentSignerBuilder("SHA256withRSA").build(key.getPrivate())));
        }
        @Override protected PrivateKey getPrivateKey(){return key.getPrivate();}
        @Override protected Certificate getCertificate(){return cert;}
        @Override protected String getDeviceName(){return "Galaxy Inspector V5";}
    }
    private static String read(InputStream in,int max) throws IOException {
        try(InputStream input=in; ByteArrayOutputStream out=new ByteArrayOutputStream()) {
            byte[] buf=new byte[4096]; int n; while((n=input.read(buf))!=-1){if(out.size()+n>max)throw new IOException("Output limit");out.write(buf,0,n);}return out.toString("UTF-8");
        }
    }
    private static String file(String path){try{return read(new FileInputStream(path),64000).trim();}catch(Exception e){return "";}}
    private static void put(JSONObject d,String k,Object v){try{d.put(k,v==null?"":String.valueOf(v));}catch(Exception ignored){}}
    private JSONObject snapshot(){JSONObject d=new JSONObject();
        for(String[] pair:new String[][]{{"model",Build.MODEL},{"manufacturer",Build.MANUFACTURER},{"brand",Build.BRAND},{"device",Build.DEVICE},{"product",Build.PRODUCT},{"hardware",Build.HARDWARE},{"board",Build.BOARD},{"bootloader",Build.BOOTLOADER},{"build_id",Build.ID},{"display_build",Build.DISPLAY},{"fingerprint",Build.FINGERPRINT},{"build_type",Build.TYPE},{"build_tags",Build.TAGS},{"soc",Build.SOC_MODEL},{"soc_maker",Build.SOC_MANUFACTURER},{"android",Build.VERSION.RELEASE},{"patch",Build.VERSION.SECURITY_PATCH},{"incremental",Build.VERSION.INCREMENTAL},{"radio",Build.getRadioVersion()},{"abis",Arrays.toString(Build.SUPPORTED_ABIS)}})put(d,pair[0],pair[1]);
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
    @Override public void onCreate(Bundle b){super.onCreate(b);try{
        script=read(getAssets().open("scan.sh"),16000);
        String html=read(getAssets().open("index.html"),200000).replace("__NATIVE_JSON__",snapshot().toString().replace("<","\\u003c").replace("\u2028","\\u2028").replace("\u2029","\\u2029"));
        web=new WebView(this);web.getSettings().setJavaScriptEnabled(true);web.getSettings().setDomStorageEnabled(true);web.getSettings().setAllowFileAccess(false);web.getSettings().setAllowContentAccess(false);web.getSettings().setBlockNetworkLoads(true);
        web.setWebViewClient(new WebViewClient(){@Override public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r){return true;}});
        web.addJavascriptInterface(new Bridge(),"GalaxyNative");setContentView(web);web.loadDataWithBaseURL("https://galaxyinspector.invalid/",html,"text/html","UTF-8",null);
    }catch(Exception e){android.widget.TextView t=new android.widget.TextView(this);t.setText("Initialization error: "+e.getClass().getSimpleName());setContentView(t);}}
    private synchronized void update(long id,String state,String msg,String raw){if(id!=generation)return;JSONObject j=new JSONObject();put(j,"state",state);put(j,"message",msg);put(j,"raw",raw);status=j.toString();}
    private static int port(String s){if(s==null||!s.matches("[0-9]{1,5}"))throw new IllegalArgumentException();int p=Integer.parseInt(s);if(p<1||p>65535)throw new IllegalArgumentException();return p;}
    private boolean complete(String raw){List<String> l=Arrays.asList(raw.replace("\r","").split("\n"));return l.contains("GI_SCAN_V5_BEGIN")&&l.contains("GI_SCAN_V5_END")&&l.contains("scan_uid=2000")&&l.contains("device_model="+Build.MODEL);}
    private String runScan(Manager m,int p) throws Exception {
        if(!m.connect("127.0.0.1",p)&&!m.isConnected())throw new IOException("Not connected");
        // Fixed asset only; no externally provided command or host.
        String command="shell:/system/bin/timeout 45 /system/bin/sh -c '"+script.replace("'","'\\''")+"'";
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try(AdbStream stream=m.openStream(command)){activeStream=stream;try(InputStream in=stream.openInputStream()){
            byte[] buf=new byte[4096];while(true){int n;try{n=in.read(buf);}catch(IOException e){if(complete(out.toString("UTF-8")))break;throw e;}if(n<0)break;if(out.size()+n>180000)throw new IOException("Output limit");out.write(buf,0,n);if(complete(out.toString("UTF-8")))break;}
        }}finally{activeStream=null;}
        String raw=out.toString("UTF-8");if(!complete(raw))throw new IOException("Incomplete or different device");return raw;
    }
    private synchronized String start(boolean pair,String p,String code){
        if(busy)return "busy";final int prt;try{prt=port(p);if(pair&&(code==null||!code.matches("[0-9]{6}")))throw new IllegalArgumentException();}catch(Exception e){return "invalid";}
        busy=true;final long id=++generation;update(id,"busy",pair?"در حال جفت‌سازی…":"در حال اسکن…","");
        job=worker.submit(()->{try{
            if(pair){if(manager==null)manager=new Manager();if(!manager.pair("127.0.0.1",prt,code))throw new IOException("Pair rejected");update(id,"done","جفت‌سازی موفق؛ پورت اصلی ADB را وارد کن.","");}
            else {if(manager==null)throw new IOException("Pair first");String raw=runScan(manager,prt);update(id,"done","اسکن تکمیل شد.",raw);}
        }catch(Exception|LinkageError e){update(id,"error","عملیات ناموفق: "+e.getClass().getSimpleName()+"؛ پورت، کد و Wireless debugging را بررسی کن.","");}
        finally{if(!pair&&manager!=null)try{manager.disconnect();}catch(Exception ignored){} synchronized(MainActivity.this){if(generation==id)busy=false;}}});
        timer.schedule(()->{synchronized(MainActivity.this){if(busy&&generation==id)cancel("مهلت عملیات تمام شد.");}},pair?40:70,TimeUnit.SECONDS);return "started";
    }
    private synchronized void cancel(String reason){if(!busy)return;long id=++generation;update(id,"error",reason,"");if(job!=null)job.cancel(true);AdbStream stream=activeStream;if(stream!=null)timer.execute(()->{try{stream.close();}catch(Exception ignored){}});busy=false;}
    @Override protected void onDestroy(){cancel("عملیات متوقف شد.");worker.shutdownNow();timer.shutdown();if(web!=null){web.removeJavascriptInterface("GalaxyNative");web.destroy();}super.onDestroy();}
    final class Bridge {
        @JavascriptInterface public String localStatus(){return status;}
        @JavascriptInterface public String startPair(String p,String code){return start(true,p,code);}
        @JavascriptInterface public String startScan(String p){return start(false,p,null);}
        @JavascriptInterface public void cancelLocal(){cancel("لغو شد.");}
        @JavascriptInterface public String launch(String action){if(action==null||!action.matches("android\\.(settings\\.[A-Z_]+|media\\.action\\.[A-Z_]+|intent\\.action\\.[A-Z_]+)"))return "unavailable";try{Intent i=new Intent(action);if(i.resolveActivity(getPackageManager())==null)return "unavailable";startActivity(i);return "launched";}catch(Exception e){return "unavailable";}}
        @JavascriptInterface public String vibrateTest(){try{getSystemService(Vibrator.class).vibrate(VibrationEffect.createOneShot(450,VibrationEffect.DEFAULT_AMPLITUDE));return "requested";}catch(Exception e){return "unavailable";}}
        @JavascriptInterface public String storageTest(){File f=null;try{f=File.createTempFile("gi-test-",".tmp",getCacheDir());try(FileOutputStream o=new FileOutputStream(f)){o.write(83);}try(FileInputStream in=new FileInputStream(f)){return String.valueOf(in.read());}}catch(Exception e){return "unavailable";}finally{if(f!=null)f.delete();}}
    }
}
