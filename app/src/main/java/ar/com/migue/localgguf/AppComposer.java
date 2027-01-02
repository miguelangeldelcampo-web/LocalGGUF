package ar.com.migue.localgguf;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.view.HapticFeedbackConstants;
import android.content.pm.ResolveInfo;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.net.Uri;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Local launcher suggestions shared by the full chat and floating assistant. */
final class AppComposer implements AutoCloseable {
    private static final ExecutorService INDEX=Executors.newSingleThreadExecutor();
    private final Activity host;
    private final EditText input;
    private final HorizontalScrollView strip;
    private final LinearLayout options;
    private final UiPalette palette;
    private final Runnable changed;
    private final TextWatcher watcher;
    private List<AppSearch.Entry> allApps=Collections.emptyList(),apps=Collections.emptyList(),matches=Collections.emptyList();
    private View menuAnchor;
    private AppListPopup menu;
    private boolean menuHidden,menuMatches;
    private final SharedPreferences visibilityPrefs;
    private final SharedPreferences.OnSharedPreferenceChangeListener visibilityChanged;
    private String selectedKey="";
    private AppUsage.Ranking frequent=new AppUsage.Ranking(Collections.emptyList(),false);
    private Runnable rankingChanged=()->{}, floatingOpened=()->{};
    private boolean closed, observing, filling, loading;
    private int revision;
    private final BroadcastReceiver packages=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){refresh();}
    };
    AppComposer(Activity host,EditText input,UiPalette palette,Runnable changed) {
        this.host=host; this.input=input; this.palette=palette; this.changed=changed;
        menuAnchor=input;visibilityPrefs=HiddenApps.prefs(host);
        visibilityChanged=(p,key)->{if(HiddenApps.KEY.equals(key)&&!closed)host.runOnUiThread(this::visibilityUpdated);};
        visibilityPrefs.registerOnSharedPreferenceChangeListener(visibilityChanged);
        strip=new HorizontalScrollView(host);
        strip.setHorizontalScrollBarEnabled(false); strip.setFillViewport(false);
        options=new LinearLayout(host); options.setOrientation(LinearLayout.HORIZONTAL);
        options.setGravity(Gravity.CENTER_VERTICAL);
        strip.addView(options,new HorizontalScrollView.LayoutParams(-2,-1));
        strip.setVisibility(View.GONE);
        watcher=new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){
                if(!filling)selectedKey="";
                render();
            }
            public void afterTextChanged(Editable e){}
        };
        input.addTextChangedListener(watcher);
    }
    View view(){return strip;}
    void setMenuAnchor(View anchor){menuAnchor=anchor==null?input:anchor;}
    private void dismissMenu(){if(menu!=null){menu.dismiss();menu=null;}}
    private void refreshMenu(){
        if(menu!=null&&menu.showing())
            menu.replace(menuHidden?AppVisibility.filter(allApps,HiddenApps.packages(host),true):menuMatches?matches:apps);
    }
    private void visibilityUpdated(){
        if(closed)return;
        java.util.Set<String> hidden=HiddenApps.packages(host);
        apps=AppVisibility.filter(allApps,hidden,false);
        frequent=new AppUsage.Ranking(AppVisibility.filter(frequent.apps,hidden,false),frequent.deviceUsage);
        render();rankingChanged.run();refreshMenu();refresh();
    }
    AppUsage.Ranking ranking(){return frequent;}
    void setRankingChanged(Runnable listener){rankingChanged=listener;listener.run();}
    void setFloatingOpened(Runnable listener){floatingOpened=listener;}
    boolean hasMatches(){return !matches.isEmpty();}
    boolean visible(){return strip.getVisibility()==View.VISIBLE;}
    boolean isLoading(){return loading;}
    AppSearch.Entry target(){return AppSearch.target(matches,input.getText().toString(),selectedKey);}
    void resume(){
        if(closed)return;
        if(!observing){
            IntentFilter filter=new IntentFilter();
            filter.addAction(Intent.ACTION_PACKAGE_ADDED);filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
            filter.addAction(Intent.ACTION_PACKAGE_CHANGED);filter.addAction(Intent.ACTION_PACKAGE_REPLACED);
            filter.addDataScheme("package");
            try{
                if(Build.VERSION.SDK_INT>=33)host.registerReceiver(packages,filter,Context.RECEIVER_NOT_EXPORTED);
                else host.registerReceiver(packages,filter);
                observing=true;
            }catch(RuntimeException ex){android.util.Log.w("LocalGGUF","No se pudo observar cambios de apps",ex);}
        }
        refresh();
    }
    void pause(){
        dismissMenu();
        if(observing){try{host.unregisterReceiver(packages);}catch(RuntimeException ignored){} observing=false;}
    }
    void refresh(){
        if(closed)return;
        final int current=++revision; loading=true;
        INDEX.execute(()->{
            ArrayList<AppSearch.Entry> found=new ArrayList<>();
            try{
                Intent filter=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                for(ResolveInfo ri:host.getPackageManager().queryIntentActivities(filter,0)){
                    if(ri.activityInfo==null||host.getPackageName().equals(ri.activityInfo.packageName)||
                            !ri.activityInfo.exported||!ri.activityInfo.enabled||!ri.activityInfo.applicationInfo.enabled)continue;
                    CharSequence label=ri.loadLabel(host.getPackageManager());
                    String name=label==null?ri.activityInfo.packageName:label.toString().trim();
                    found.add(new AppSearch.Entry(name,ri.activityInfo.packageName,ri.activityInfo.name));
                }
            }catch(RuntimeException ex){android.util.Log.w("LocalGGUF","Error consultando apps",ex);}
            List<AppSearch.Entry> sorted=AppSearch.sorted(found);
            List<AppSearch.Entry> visible=AppVisibility.filter(sorted,HiddenApps.packages(host),false);
            AppUsage.Ranking ranking=AppUsage.rank(host,visible);
            host.runOnUiThread(()->{
                if(closed||current!=revision)return;
                loading=false;allApps=sorted;
                java.util.Set<String> hidden=HiddenApps.packages(host);
                apps=AppVisibility.filter(allApps,hidden,false);
                frequent=new AppUsage.Ranking(AppVisibility.filter(ranking.apps,hidden,false),ranking.deviceUsage);
                render();rankingChanged.run();refreshMenu();
            });
        });
    }
    private int dp(int n){return Math.round(n*host.getResources().getDisplayMetrics().density);}
    private TextView chip(String label,boolean primary,Runnable click){
        TextView t=new TextView(host);t.setText(label);t.setTextSize(12);
        t.setTextColor(primary?palette.buttonText:palette.cardText);
        t.setTypeface(Typeface.DEFAULT,primary?Typeface.BOLD:Typeface.NORMAL);
        t.setGravity(Gravity.CENTER_VERTICAL);t.setSingleLine(true);
        t.setMaxWidth(dp(245));t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setPadding(dp(10),0,dp(10),0);
        GradientDrawable bg=new GradientDrawable();bg.setCornerRadius(dp(15));
        bg.setColor(UiPalette.readableAlpha(primary?palette.enter:palette.card,218,primary?palette.buttonText:palette.cardText));
        if(!primary)bg.setStroke(dp(1),palette.border);
        t.setBackground(bg);t.setClickable(true);t.setFocusable(true);t.setOnClickListener(v->click.run());
        return t;
    }
    private void addChip(TextView chip){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(30));
        lp.rightMargin=dp(6);options.addView(chip,lp);
    }
    private void render(){
        if(closed)return;
        matches=AppSearch.match(apps,input.getText().toString());
        AppSearch.Entry preferred=target();
        options.removeAllViews();
        for(int i=0;i<Math.min(6,matches.size());i++){
            AppSearch.Entry e=matches.get(i);
            boolean primary=preferred!=null&&preferred.key.equals(e.key);
            String label=AppSearch.display(e,matches);
            TextView t=chip(label,primary,()->select(e));
            t.setContentDescription("Completar "+AppSearch.display(e,matches)+"; mantené pulsado para ventana flotante; deslizá la selección a la izquierda para propiedades");
            t.setOnLongClickListener(v->{launchFloating(e);return true;});
            if(primary)AppPropertySwipe.bindView(t,()->openProperties(e),true);
            addChip(t);
        }
        if(matches.size()>6){
            TextView more=chip("Todas ("+matches.size()+")",false,()->choose(true));
            more.setOnLongClickListener(v->{choose(true,true);return true;});addChip(more);
        }
        strip.setVisibility(matches.isEmpty()?View.GONE:View.VISIBLE);
        strip.scrollTo(0,0);changed.run();
    }
    void select(AppSearch.Entry e){
        selectedKey=e.key;filling=true;
        input.setText(e.label);input.setSelection(input.length());input.requestFocus();filling=false;
        render();
    }
    void choose(boolean onlyMatches){choose(onlyMatches,false);}
    void choose(boolean onlyMatches,boolean floating){
        showMenu(onlyMatches,floating,false,menuAnchor);
    }
    void showHidden(){showHidden(menuAnchor);}
    void showHidden(View anchor){showMenu(false,false,true,anchor);}
    private void showMenu(boolean onlyMatches,boolean floating,boolean hidden,View anchor){
        if(closed)return;
        dismissMenu();menuHidden=hidden;menuMatches=onlyMatches;
        List<AppSearch.Entry> entries=hidden?AppVisibility.filter(allApps,HiddenApps.packages(host),true):onlyMatches?matches:apps;
        menu=new AppListPopup(host,palette,anchor==null?input:anchor,
                hidden?"Aplicaciones ocultas":floating?"Abrir en ventana":onlyMatches?"Coincidencias":"Aplicaciones",hidden,onlyMatches&&!floating,entries,
                e->{
                    if(hidden){feedback();HiddenApps.set(host,e.pkg,false);toast(e.label+" visible nuevamente");}
                    else {dismissMenu();if(floating)launchFloating(e);else if(onlyMatches)select(e);
                        else if(launch(e))floatingOpened.run();else toast("No se pudo abrir "+e.label);}
                },
                hidden?null:e->{dismissMenu();launchFloating(e);},
                e->{dismissMenu();openProperties(e);},
                e->{HiddenApps.set(host,e.pkg,!hidden);toast(hidden?e.label+" visible nuevamente":e.label+" oculta. Podés restaurarla en Ajustes.");});
        menu.show();
        if(allApps.isEmpty()&&!loading)refresh();
    }
    private void feedback(){host.getWindow().getDecorView().performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);}
    private void toast(String text){android.widget.Toast.makeText(host,text,android.widget.Toast.LENGTH_SHORT).show();}
    void openProperties(AppSearch.Entry e){
        try{
            host.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package",e.pkg,null)));
        }catch(RuntimeException ex){
            android.util.Log.w("LocalGGUF","No se pudieron abrir propiedades de "+e.pkg,ex);
            android.widget.Toast.makeText(host,"Android no pudo abrir las propiedades de "+e.label,android.widget.Toast.LENGTH_SHORT).show();
        }
    }
    /** Long press requests a native window for a third-party app. No hidden APIs or model load. */
    void launchFloating(AppSearch.Entry e){
        if(HiddenApps.packages(host).contains(e.pkg)){refresh();return;}
        if(!WindowMode.supported(host)){
            offerNormal(e,"Tu Android no anuncia soporte de ventanas libres para otras aplicaciones.");
            return;
        }
        try{
            host.startActivity(launchIntent(e),WindowMode.options(host).toBundle());
            AppUsage.record(host,e);feedback();floatingOpened.run();
        }catch(RuntimeException ex){
            android.util.Log.w("LocalGGUF","No se pudo solicitar ventana flotante",ex);
            offerNormal(e,"Android no permitió abrir la aplicación en ventana.");
        }
    }
    private void offerNormal(AppSearch.Entry e,String explanation){
        RoundedMenus.builder(host,palette).setTitle(e.label)
                .setMessage(explanation+" ¿Querés abrirla en pantalla completa?")
                .setNegativeButton("Cancelar",null)
                .setPositiveButton("Abrir normal",(d,w)->{
                    if(launch(e))floatingOpened.run();
                    else android.widget.Toast.makeText(host,"No se pudo abrir "+e.label,android.widget.Toast.LENGTH_SHORT).show();
                }).show();
    }
    private Intent launchIntent(AppSearch.Entry e){
        return new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(new ComponentName(e.pkg,e.cls))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
    }
    /** Only invoked from the user's explicit action. */
    boolean launch(AppSearch.Entry e){
        if(HiddenApps.packages(host).contains(e.pkg)){refresh();return false;}
        try{
            host.startActivity(launchIntent(e));
            AppUsage.record(host,e);feedback();return true;
        }catch(RuntimeException ex){
            android.util.Log.w("LocalGGUF","No se pudo abrir la app seleccionada",ex);
            selectedKey="";refresh();return false;
        }
    }
    @Override public void close(){closed=true;revision++;pause();visibilityPrefs.unregisterOnSharedPreferenceChangeListener(visibilityChanged);input.removeTextChangedListener(watcher);}
}
