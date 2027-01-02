package ar.com.migue.localgguf;

import android.app.Activity;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.LinkedHashMap;

/** Process-local, transient feed. Only collects when the launcher ticker is visible. */
final class NotificationFeed {
    private static final String PREFS="localgguf_ticker";
    static final class Notice{
        final TickerText.Line line;
        final PendingIntent tap;
        Notice(TickerText.Line line,PendingIntent tap){this.line=line;this.tap=tap;}
    }
    private static List<Notice> notices=Collections.emptyList();
    private static final ArrayList<Runnable> observers=new ArrayList<>();
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREFS,Context.MODE_PRIVATE);}
    static boolean enabled(Context c){return prefs(c).getBoolean("enabled",true);}
    static boolean previews(Context c){return prefs(c).getBoolean("previews",true);}
    static void settings(Context c,boolean enabled,boolean previews){
        prefs(c).edit().putBoolean("enabled",enabled).putBoolean("previews",previews).apply();
        if(!enabled||!previews)publish(Collections.emptyList());
        NotificationTickerService.refreshConnected();
    }
    static ComponentName component(Context c){return new ComponentName(c,NotificationTickerService.class);}
    static boolean granted(Context c){
        try{
            if(Build.VERSION.SDK_INT>=27){
                NotificationManager manager=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
                return manager!=null&&manager.isNotificationListenerAccessGranted(component(c));
            }
            String raw=Settings.Secure.getString(c.getContentResolver(),"enabled_notification_listeners");
            if(raw!=null)for(String part:raw.split(":"))
                if(component(c).equals(ComponentName.unflattenFromString(part)))return true;
        }catch(RuntimeException ignored){}
        return false;
    }
    static boolean wants(Context c){return !observers.isEmpty()&&enabled(c)&&granted(c);}
    static void observe(Runnable observer){
        if(!observers.contains(observer))observers.add(observer);
        NotificationTickerService.refreshConnected();
        observer.run();
    }
    static void unobserve(Runnable observer){
        observers.remove(observer);
        if(observers.isEmpty())notices=Collections.emptyList();
    }
    static void publish(List<Notice> incoming){
        if(observers.isEmpty()){notices=Collections.emptyList();return;}
        ArrayList<TickerText.Line> lines=new ArrayList<>();
        LinkedHashMap<String,Notice> byKey=new LinkedHashMap<>();
        for(Notice n:incoming){
            lines.add(n.line);
            Notice old=byKey.get(n.line.key);
            if(old==null||old.line.posted<n.line.posted)byKey.put(n.line.key,n);
        }
        ArrayList<Notice> sorted=new ArrayList<>();
        for(TickerText.Line l:TickerText.newest(lines))sorted.add(byKey.get(l.key));
        notices=Collections.unmodifiableList(sorted);
        for(Runnable observer:new ArrayList<>(observers))observer.run();
    }
    static List<TickerText.Line> lines(Context c){
        if(!enabled(c)||!granted(c))return Collections.emptyList();
        ArrayList<TickerText.Line> result=new ArrayList<>();
        for(Notice n:notices)result.add(n.line);
        return result;
    }
    static void open(Activity host,String key){
        if(!enabled(host)||!granted(host))return;
        Notice notice=null;
        for(Notice n:notices)if(n.line.key.equals(key)){notice=n;break;}
        if(notice==null){Toast.makeText(host,"La notificación ya no está activa.",Toast.LENGTH_SHORT).show();return;}
        TickerText.Line line=notice.line;
        try{
            Intent launch=host.getPackageManager().getLaunchIntentForPackage(line.pkg);
            if(launch!=null){
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                host.startActivity(launch);
                if(launch.getComponent()!=null)AppUsage.record(host,new AppSearch.Entry(line.app,line.pkg,launch.getComponent().getClassName()));
                return;
            }
        }catch(RuntimeException ignored){}
        // Non-launchable/system notices: use only the standard tap action supplied
        // by Android, and only when the user explicitly touches the ticker.
        if(notice.tap!=null){
            try{notice.tap.send();return;}
            catch(PendingIntent.CanceledException|RuntimeException ignored){}
        }
        Toast.makeText(host,"Esta notificación no tiene una aplicación que se pueda abrir.",Toast.LENGTH_SHORT).show();
    }
    static void openAccess(Activity host){
        try{host.startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));}
        catch(RuntimeException e){Toast.makeText(host,"Abrí Ajustes de Android > Acceso a notificaciones.",Toast.LENGTH_LONG).show();}
    }
    private NotificationFeed(){}
}
