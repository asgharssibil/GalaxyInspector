package com.galaxyinspector.mobile.v5;

import android.content.Context;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

// Shizuku starts this short-lived service only after the user authorizes the app.
// Only the bundled diagnostic asset may run. No input command, root, or writes.
public final class ShellScanService extends Binder {
    static final String DESCRIPTOR="com.phoneinspector.mobile.readonly_scan";
    static final int SCAN=IBinder.FIRST_CALL_TRANSACTION;
    private static final int DESTROY=16777114;
    private final Context context;
    private final int appUid;
    private volatile java.lang.Process child;
    public ShellScanService(Context c){context=c;appUid=c.getApplicationInfo().uid;}
    private static String bounded(InputStream in,int max)throws Exception{
        try(InputStream input=in;ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[4096];int n;
            while((n=input.read(buf))!=-1){if(out.size()+n>max)throw new java.io.IOException("Limit");out.write(buf,0,n);}
            return out.toString("UTF-8");
        }
    }
    @Override protected boolean onTransact(int code,Parcel data,Parcel reply,int flags)throws RemoteException{
        if(code==DESTROY){
            int uid=Binder.getCallingUid();
            if(uid!=2000&&uid!=appUid&&uid!=1000)throw new SecurityException("Caller");
            java.lang.Process p=child;if(p!=null)p.destroyForcibly();
            System.exit(0);return true;
        }
        if(code!=SCAN)return super.onTransact(code,data,reply,flags);
        if(android.os.Process.myUid()!=2000||Binder.getCallingUid()!=appUid)throw new SecurityException("Shell-only authorized caller");
        data.enforceInterface(DESCRIPTOR);
        if(data.dataAvail()!=0)throw new SecurityException("No arguments");
        synchronized(this){
            try{
                String script=bounded(context.getAssets().open("scan.sh"),24000);
                child=new ProcessBuilder("/system/bin/timeout","90","/system/bin/sh","-c",script).redirectErrorStream(true).start();
                String raw=bounded(child.getInputStream(),180000);
                if(child.waitFor()!=0)throw new java.io.IOException("Scan failed");
                reply.writeNoException();reply.writeString(raw);
            }catch(Exception e){reply.writeException(new IllegalStateException("Read-only scan failed"));}
            finally{java.lang.Process p=child;child=null;if(p!=null)p.destroyForcibly();}
        }
        return true;
    }
}
