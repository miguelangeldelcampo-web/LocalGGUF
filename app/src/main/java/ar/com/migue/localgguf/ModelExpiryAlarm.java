package ar.com.migue.localgguf;

import android.app.AlarmManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

/** Best-effort non-wakeup OS alarm in elapsedRealtime, backed by the worker
 * timer and wake/foreground watchdog. No exact-alarm permission or wake lock. */
final class ModelExpiryAlarm implements ModelRuntime.DeadlineListener {
    private final AlarmManager manager;
    private final Handler main=new Handler(Looper.getMainLooper());
    private long armed=Long.MAX_VALUE;
    private final AlarmManager.OnAlarmListener listener=()->{
        synchronized(this){armed=Long.MAX_VALUE;}
        ModelRuntime.checkExpiry();
    };
    ModelExpiryAlarm(Context context){manager=(AlarmManager)context.getSystemService(Context.ALARM_SERVICE);}
    @Override public synchronized void changed(long deadline){
        if(manager==null||deadline==armed)return;
        try{
            manager.cancel(listener);
            armed=Long.MAX_VALUE;
            if(deadline!=Long.MAX_VALUE){
                manager.set(AlarmManager.ELAPSED_REALTIME,deadline,"LocalGGUF-expiry",listener,main);
                armed=deadline;
            }
        }catch(RuntimeException ex){
            // Worker timer and wake checks still work if the device refuses
            // a process-bound alarm.
            Log.w("LocalGGUF","Alarma de respaldo no disponible",ex);
        }
    }
}
