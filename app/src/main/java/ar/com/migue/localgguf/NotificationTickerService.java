package ar.com.migue.localgguf;

import android.app.Notification;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;

/** Android binds this service only after notification access is explicitly authorized. */
public final class NotificationTickerService extends NotificationListenerService {
    private static NotificationTickerService connected;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private boolean queued;
    private final Runnable refresh=()->{queued=false;snapshot();};
    static boolean isConnected(){return connected!=null;}
    static void refreshConnected(){
        if(connected!=null){connected.ui.removeCallbacks(connected.refresh);connected.queued=false;connected.snapshot();}
        else NotificationFeed.publish(Collections.emptyList());
    }
    @Override public void onListenerConnected(){
        super.onListenerConnected();connected=this;snapshot();
    }
    @Override public void onListenerDisconnected(){
        disconnected();super.onListenerDisconnected();
    }
    @Override public void onDestroy(){
        disconnected();super.onDestroy();
    }
    private void disconnected(){
        ui.removeCallbacks(refresh);queued=false;
        if(connected==this){connected=null;NotificationFeed.publish(Collections.emptyList());}
    }
    @Override public void onNotificationPosted(StatusBarNotification sbn){schedule();}
    @Override public void onNotificationRemoved(StatusBarNotification sbn){schedule();}
    private void schedule(){
        if(connected!=this||!NotificationFeed.wants(this))return;
        // Coalesce bursts without postponing updates indefinitely.
        if(!queued){queued=true;ui.postDelayed(refresh,160);}
    }
    private boolean inProfile(StatusBarNotification sbn){
        return sbn!=null&&sbn.getUser().equals(Process.myUserHandle())&&sbn.getNotification()!=null;
    }
    private void snapshot(){
        if(connected!=this||!NotificationFeed.wants(this)){NotificationFeed.publish(Collections.emptyList());return;}
        try{
            StatusBarNotification[] active=getActiveNotifications();
            if(active==null){NotificationFeed.publish(Collections.emptyList());return;}
            boolean previews=NotificationFeed.previews(this);
            Set<String> groupsWithChildren=new HashSet<>();
            for(StatusBarNotification sbn:active)if(inProfile(sbn)){
                Notification n=sbn.getNotification();
                if(sbn.isGroup()&&(n.flags&Notification.FLAG_GROUP_SUMMARY)==0)groupsWithChildren.add(sbn.getGroupKey());
            }
            Arrays.sort(active,Comparator.nullsLast(Comparator.comparingLong(StatusBarNotification::getPostTime).reversed()));
            ArrayList<NotificationFeed.Notice> result=new ArrayList<>();
            HashMap<String,String> labels=new HashMap<>();
            for(StatusBarNotification sbn:active){
                if(!inProfile(sbn))continue;
                try{
                    Notification n=sbn.getNotification();
                    if((n.flags&Notification.FLAG_GROUP_SUMMARY)!=0&&groupsWithChildren.contains(sbn.getGroupKey()))continue;
                    String pkg=sbn.getPackageName(),app=labels.get(pkg);
                    if(app==null){
                        app=label(pkg);labels.put(pkg,app);
                    }
                    String title="",body="";
                    // Secret notifications never expose their text in the launcher.
                    if(previews&&n.visibility!=Notification.VISIBILITY_SECRET){
                        Bundle extras=n.extras;
                        if(extras!=null){
                            title=TickerText.clean(extras.getCharSequence(Notification.EXTRA_TITLE),80);
                            if(title.isEmpty())title=TickerText.clean(extras.getCharSequence(Notification.EXTRA_TITLE_BIG),80);
                            body=TickerText.clean(extras.getCharSequence(Notification.EXTRA_TEXT),130);
                            if(body.isEmpty())body=TickerText.clean(extras.getCharSequence(Notification.EXTRA_BIG_TEXT),130);
                        }
                    }
                    result.add(new NotificationFeed.Notice(
                            new TickerText.Line(sbn.getKey(),pkg,app,title,body,sbn.getPostTime()),n.contentIntent));
                    if(result.size()>=TickerText.LIMIT)break;
                }catch(RuntimeException ignored){} // A malformed app notification cannot break the ticker.
            }
            NotificationFeed.publish(result);
        }catch(RuntimeException ex){
            NotificationFeed.publish(Collections.emptyList());
        }
    }
    private String label(String pkg){
        try{
            PackageManager pm=getPackageManager();ApplicationInfo info=pm.getApplicationInfo(pkg,0);
            return pm.getApplicationLabel(info).toString();
        }catch(PackageManager.NameNotFoundException|RuntimeException ex){return pkg;}
    }
}
