package ar.com.migue.localgguf;

import android.app.AppOpsManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Process;
import android.provider.Settings;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;

/** Usage access is optional and local-only; fallback counts explicit launcher openings. */
final class AppUsage {
    private static final String PREFS="localgguf_app_usage";
    private static final long WEEK=7L*24*60*60*1000;
    static final class Ranking {
        final List<AppSearch.Entry> apps;
        final boolean deviceUsage;
        Ranking(List<AppSearch.Entry> apps,boolean deviceUsage){this.apps=apps;this.deviceUsage=deviceUsage;}
    }
    static synchronized void record(Context c,AppSearch.Entry e){
        SharedPreferences p=c.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
        long old=p.getLong(e.pkg,0L);
        p.edit().putLong(e.pkg,old==Long.MAX_VALUE?old:old+1).apply();
    }
    static boolean granted(Context c){
        try{
            AppOpsManager ops=(AppOpsManager)c.getSystemService(Context.APP_OPS_SERVICE);
            return ops!=null && ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,Process.myUid(),c.getPackageName())==AppOpsManager.MODE_ALLOWED;
        }catch(RuntimeException ex){return false;}
    }
    static void openSettings(android.app.Activity host){
        try{host.startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));}
        catch(RuntimeException ex){android.widget.Toast.makeText(host,"Abrí Ajustes > Acceso de uso de aplicaciones.",android.widget.Toast.LENGTH_LONG).show();}
    }
    static Ranking rank(Context c,List<AppSearch.Entry> apps){
        HashMap<String,Long> scores=new HashMap<>();Set<String> visible=new HashSet<>();
        for(AppSearch.Entry e:apps)visible.add(e.pkg);
        if(granted(c)){
            try{
                UsageStatsManager m=(UsageStatsManager)c.getSystemService(Context.USAGE_STATS_SERVICE);
                long now=System.currentTimeMillis();
                Map<String,UsageStats> all=m==null?null:m.queryAndAggregateUsageStats(now-WEEK,now);
                if(all!=null){
                    for(Map.Entry<String,UsageStats> e:all.entrySet())
                        if(visible.contains(e.getKey()) && e.getValue()!=null && e.getValue().getTotalTimeInForeground()>0)
                            scores.put(e.getKey(),e.getValue().getTotalTimeInForeground());
                    if(!scores.isEmpty())return new Ranking(FrequentApps.top(apps,scores,10),true);
                }
            }catch(RuntimeException ex){android.util.Log.w("LocalGGUF","Acceso de uso no disponible; se usan aperturas locales");}
        }
        SharedPreferences prefs=c.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
        for(String pkg:visible)scores.put(pkg,prefs.getLong(pkg,0L));
        return new Ranking(FrequentApps.top(apps,scores,10),false);
    }
    private AppUsage(){}
}
