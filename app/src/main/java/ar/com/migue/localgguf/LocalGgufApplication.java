package ar.com.migue.localgguf;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;

/** Process-wide power observation, also when the launcher/assistant is not visible. */
public final class LocalGgufApplication extends Application {
    private static volatile int batteryTemperature=Integer.MIN_VALUE;
    static int batteryTemperature(){return batteryTemperature;}
    private final BroadcastReceiver powerReceiver=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){
            String action=intent.getAction();
            if(Intent.ACTION_POWER_CONNECTED.equals(action))ModelRuntime.powerConnected(true);
            else if(Intent.ACTION_POWER_DISCONNECTED.equals(action))ModelRuntime.powerConnected(false);
            else if(Intent.ACTION_BATTERY_CHANGED.equals(action))updateBattery(intent);
            else if(Intent.ACTION_SCREEN_ON.equals(action)||Intent.ACTION_USER_PRESENT.equals(action))
                ModelRuntime.checkExpiry();
            ModelRuntime.checkDue();
        }
    };
    @Override public void onCreate(){
        super.onCreate();
        ModelRuntime.setDeadlineListener(new ModelExpiryAlarm(this));
        ModelRuntime.configureIdleMinutes(getSharedPreferences("localgguf",MODE_PRIVATE)
                .getInt("idle_minutes",ModelResidencyPolicy.DEFAULT_MINUTES));
        IntentFilter filter=new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        // A sticky battery broadcast reports charger state even at 100%.
        filter.addAction(Intent.ACTION_POWER_CONNECTED);
        filter.addAction(Intent.ACTION_POWER_DISCONNECTED);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(powerReceiver,filter,Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(powerReceiver,filter);
        refreshPower(this);
    }
    private static void updateBattery(Intent battery){
        if(battery==null)return;
        if(battery.hasExtra(BatteryManager.EXTRA_TEMPERATURE))
            batteryTemperature=battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,Integer.MIN_VALUE);
        if(battery.hasExtra(BatteryManager.EXTRA_PLUGGED))
            ModelRuntime.powerConnected(battery.getIntExtra(BatteryManager.EXTRA_PLUGGED,0)!=0);
    }
    static void refreshPower(Context context){
        updateBattery(context.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED)));
        ModelRuntime.checkExpiry();
    }
}
