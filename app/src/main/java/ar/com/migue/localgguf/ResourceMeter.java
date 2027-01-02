package ar.com.migue.localgguf;

import android.app.ActivityManager;
import android.content.Context;
import android.os.StatFs;
import android.widget.TextView;
import java.util.Locale;

/** Live available device RAM and internal data-volume free bytes, no permissions. */
final class ResourceMeter {
    static final class Reading {
        final RamSnapshot ram;
        final long diskAvailable;
        final boolean modelLoaded;
        final int batteryTenths;
        Reading(RamSnapshot ram,long diskAvailable,boolean modelLoaded,int batteryTenths){
            this.ram=ram;this.diskAvailable=diskAvailable;this.modelLoaded=modelLoaded;this.batteryTenths=batteryTenths;
        }
    }
    static Reading read(Context context){
        // Check the elapsedRealtime deadline every visible resource refresh.
        // Enqueue only if it is actually due; this cannot extend the timer.
        ModelRuntime.checkDue();
        RamSnapshot ram=new RamSnapshot(0,0,false);long disk=-1;
        try{
            ActivityManager am=(ActivityManager)context.getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();
            if(am!=null){am.getMemoryInfo(info);ram=new RamSnapshot(info.totalMem,info.availMem,info.lowMemory);}
        }catch(RuntimeException ex){android.util.Log.w("LocalGGUF","RAM no disponible",ex);}
        try{disk=Math.max(0,new StatFs(context.getFilesDir().getAbsolutePath()).getAvailableBytes());}
        catch(RuntimeException ex){android.util.Log.w("LocalGGUF","Almacenamiento no disponible",ex);}
        return new Reading(ram,disk,ModelRuntime.isLoaded(),LocalGgufApplication.batteryTemperature());
    }
    static String size(long bytes){
        if(bytes<0)return "—";
        return bytes>=1073741824L?String.format(Locale.ROOT,"%.1f GB",bytes/1073741824.0):
                String.format(Locale.ROOT,"%.0f MB",bytes/1048576.0);
    }
    static String temperature(int tenths){
        return tenths>=-400&&tenths<=1000?String.format(Locale.ROOT,"%.1f°C",tenths/10f):"—°C";
    }
    static void show(TextView view,Reading r){
        if(view==null)return;
        String ram=size(r.ram.total>0?r.ram.available:-1), disk=size(r.diskAvailable);
        String temp=temperature(r.batteryTenths);
        view.setText("RAM "+ram+" · "+(r.modelLoaded?"M":"M—")+" · Bat "+temp+" · Disco "+disk);
        view.setContentDescription("Memoria RAM disponible "+ram+", modelo "+(r.modelLoaded?"cargado en RAM":"no cargado en RAM")+
                ", temperatura de batería "+temp+", almacenamiento interno disponible "+disk);
    }
    private ResourceMeter(){}
}
