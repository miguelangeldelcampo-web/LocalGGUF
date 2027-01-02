package ar.com.migue.localgguf;

import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Hosts genuine Android AppWidgets, with OS binding consent and provider configuration. */
final class WidgetShelf implements AutoCloseable {
    static final int BIND=36, CONFIGURE=37;
    private static final int HOST_ID=9072;
    private static final String IDS="widget_ids", PENDING="pending_widget";
    private final Activity activity;
    private final SharedPreferences prefs;
    private final AppWidgetManager manager;
    private final AppWidgetHost host;
    private final UiPalette palette;
    private final LinearLayout root,cards;
    private final HorizontalScrollView strip;
    private final ArrayList<Integer> ids=new ArrayList<>();
    private final ArrayList<Card> displayed=new ArrayList<>();
    private static final class Card {
        final FrameLayout page;
        final LinearLayout card;
        final int preferred;
        final View content;
        Card(FrameLayout page,LinearLayout card,int preferred,View content){
            this.page=page;this.card=card;this.preferred=preferred;this.content=content;
        }
    }
    private boolean listening,closed;
    WidgetShelf(Activity activity,UiPalette palette){
        this.activity=activity;this.palette=palette;
        prefs=activity.getSharedPreferences("localgguf_widgets",Activity.MODE_PRIVATE);
        manager=AppWidgetManager.getInstance(activity);host=new AppWidgetHost(activity,HOST_ID);
        try{
            JSONArray array=new JSONArray(prefs.getString(IDS,"[]"));
            for(int i=0;i<array.length();i++){int id=array.getInt(i);if(id>0&&!ids.contains(id))ids.add(id);}
        }catch(Exception ignored){}
        root=new LinearLayout(activity);root.setOrientation(LinearLayout.VERTICAL);
        strip=new HorizontalScrollView(activity);strip.setHorizontalScrollBarEnabled(false);strip.setFillViewport(true);
        cards=new LinearLayout(activity);cards.setGravity(Gravity.CENTER_VERTICAL);cards.setOrientation(LinearLayout.HORIZONTAL);
        strip.addView(cards,new HorizontalScrollView.LayoutParams(-2,-2));
        root.addView(strip,new LinearLayout.LayoutParams(-1,-1));
        render();
    }
    View view(){return root;}
    private int dp(int n){return Math.round(n*activity.getResources().getDisplayMetrics().density);}
    private int dip(int px){return Math.round(px/activity.getResources().getDisplayMetrics().density);}
    private GradientDrawable background(int fill,int radius){
        GradientDrawable d=new GradientDrawable();d.setCornerRadius(dp(radius));
        d.setColor(UiPalette.readableAlpha(fill,200,palette.cardText));
        d.setStroke(dp(1),UiPalette.alpha(palette.border,170));return d;
    }
    private TextView text(String s,int sp,int color,boolean bold){
        TextView t=new TextView(activity);t.setText(s);t.setTextSize(sp);t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;
    }
    private TextView button(String s,Runnable click){
        TextView t=text(s,12,palette.cardText,true);t.setGravity(Gravity.CENTER);
        t.setPadding(dp(10),0,dp(10),0);t.setBackground(background(palette.card,12));
        t.setFocusable(true);t.setClickable(true);t.setOnClickListener(v->click.run());return t;
    }
    private void persist(){
        JSONArray data=new JSONArray();for(int id:ids)data.put(id);
        prefs.edit().putString(IDS,data.toString()).apply();
    }
    void start(){
        if(closed||listening)return;
        try{host.startListening();listening=true;}
        catch(RuntimeException ex){android.util.Log.w("LocalGGUF","No se inició AppWidgetHost",ex);}
    }
    void stop(){
        if(listening){try{host.stopListening();}catch(RuntimeException ignored){}listening=false;}
    }
    private void disposePending(){
        int id=prefs.getInt(PENDING,-1);
        if(id>0&&!ids.contains(id))try{host.deleteAppWidgetId(id);}catch(RuntimeException ignored){}
        prefs.edit().remove(PENDING).apply();
    }
    private String providerLabel(AppWidgetProviderInfo p){
        try{String s=p.loadLabel(activity.getPackageManager());return s==null||s.trim().isEmpty()?p.provider.getPackageName():s;}
        catch(RuntimeException ex){return p.provider.getPackageName();}
    }
    void showMenu(){
        ArrayList<Integer> current=new ArrayList<>(ids);
        String[] labels=new String[current.size()+1];labels[0]="Añadir widget";
        for(int i=0;i<current.size();i++){
            int id=current.get(i);
            AppWidgetProviderInfo info=null;
            try{info=manager.getAppWidgetInfo(id);}catch(RuntimeException ignored){}
            labels[i+1]=info==null?"Widget no disponible":providerLabel(info);
        }
        RoundedMenus.builder(activity,palette).setTitle("Widgets").setItems(labels,(d,i)->{
            if(i==0){pick();return;}
            int id=current.get(i-1);
            RoundedMenus.builder(activity,palette).setTitle(labels[i])
                    .setItems(new String[]{"Cambiar altura","Quitar widget"},(dialog,which)->{
                        if(which==0)resize(id);else remove(id);
                    }).setNegativeButton("Cancelar",null).show();
        }).setNegativeButton("Cerrar",null).show();
    }
    private void pick(){
        if(ids.size()>=8){Toast.makeText(activity,"Quitá un widget para añadir otro (máximo 8).",Toast.LENGTH_SHORT).show();return;}
        try{
            List<AppWidgetProviderInfo> providers=new ArrayList<>(manager.getInstalledProviders());
            providers.sort(Comparator.comparing(this::providerLabel,String.CASE_INSENSITIVE_ORDER));
            if(providers.isEmpty()){Toast.makeText(activity,"No hay widgets disponibles en el perfil actual.",Toast.LENGTH_LONG).show();return;}
            String[] names=new String[providers.size()];
            for(int i=0;i<providers.size();i++)names[i]=providerLabel(providers.get(i))+"\n"+providers.get(i).provider.getPackageName();
            RoundedMenus.builder(activity,palette).setTitle("Añadir widget").setItems(names,(d,i)->bind(providers.get(i)))
                    .setNegativeButton("Cancelar",null).show();
        }catch(RuntimeException ex){Toast.makeText(activity,"No se pudo consultar los widgets.",Toast.LENGTH_SHORT).show();}
    }
    private void bind(AppWidgetProviderInfo provider){
        disposePending();
        try{
            int id=host.allocateAppWidgetId();
            prefs.edit().putInt(PENDING,id).apply();
            if(manager.bindAppWidgetIdIfAllowed(id,provider.provider)){configure(id);return;}
            Intent ask=new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND);
            ask.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id);
            ask.putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER,provider.provider);
            if(provider.getProfile()!=null)ask.putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE,provider.getProfile());
            activity.startActivityForResult(ask,BIND);
        }catch(RuntimeException ex){disposePending();Toast.makeText(activity,"Android no permitió añadir el widget.",Toast.LENGTH_SHORT).show();}
    }
    private void configure(int id){
        try{
            AppWidgetProviderInfo info=manager.getAppWidgetInfo(id);
            if(info==null){disposePending();return;}
            if(info.configure!=null){
                host.startAppWidgetConfigureActivityForResult(activity,id,0,CONFIGURE,null);return;
            }
            complete(id);
        }catch(RuntimeException ex){disposePending();Toast.makeText(activity,"No se pudo configurar ese widget.",Toast.LENGTH_SHORT).show();}
    }
    private void complete(int id){
        if(manager.getAppWidgetInfo(id)==null){disposePending();return;}
        if(!ids.contains(id))ids.add(id);
        persist();prefs.edit().remove(PENDING).apply();render();
    }
    boolean result(int request,int result,Intent data){
        if(request!=BIND&&request!=CONFIGURE)return false;
        int id=prefs.getInt(PENDING,-1);
        if(id<=0)return true;
        if(result!=Activity.RESULT_OK){disposePending();return true;}
        if(request==BIND)configure(id);else complete(id);
        return true;
    }
    private void remove(int id){
        RoundedMenus.builder(activity,palette).setTitle("¿Quitar widget?")
                .setMessage("Se quitará de Local GGUF; la aplicación original no se modifica.")
                .setNegativeButton("Cancelar",null).setPositiveButton("Quitar",(d,w)->{
                    try{host.deleteAppWidgetId(id);}catch(RuntimeException ex){android.util.Log.w("LocalGGUF","No se pudo eliminar el vínculo del widget",ex);}
                    ids.remove(Integer.valueOf(id));prefs.edit().remove("height_"+id).apply();persist();render();
                }).show();
    }
    private void resize(int id){
        String[] labels={"Compacto · 110 dp","Mediano · 170 dp","Grande · 250 dp","Alto · 320 dp"};
        int[] heights={110,170,250,320};
        RoundedMenus.builder(activity,palette).setTitle("Altura del widget").setItems(labels,(d,i)->{
            prefs.edit().putInt("height_"+id,heights[i]).apply();render();
        }).setNegativeButton("Cancelar",null).show();
    }
    /** Desired outer height; actual viewport is supplied by the pinned layout. */
    int preferredHeight(){
        int tallest=0;
        for(Card c:displayed)tallest=Math.max(tallest,c.preferred+dp(10));
        return tallest;
    }
    void fitSize(int width,int height){
        int cardWidth=Math.max(0,Math.min(width-dp(12),dp(560)));
        for(Card c:displayed){
            int outerHeight=Math.max(0,Math.min(height,c.preferred+dp(10)));
            // Fit the provider's view to available space instead of cropping large widgets.
            updateSize(c.page,width,height);
            updateSize(c.card,cardWidth,outerHeight);
            updateSize(c.content,LinearLayout.LayoutParams.MATCH_PARENT,Math.max(0,outerHeight-dp(10)));
        }
    }
    private void updateSize(View view,int width,int height){
        android.view.ViewGroup.LayoutParams lp=view.getLayoutParams();
        if(lp.width!=width||lp.height!=height){lp.width=width;lp.height=height;view.setLayoutParams(lp);}
    }
    void render(){
        if(closed)return;
        cards.removeAllViews();displayed.clear();
        root.setVisibility(ids.isEmpty()?View.GONE:View.VISIBLE);
        for(int id:ids){
            AppWidgetProviderInfo info=null;
            try{info=manager.getAppWidgetInfo(id);}catch(RuntimeException ignored){}
            FrameLayout page=new FrameLayout(activity);
            LinearLayout card=new LinearLayout(activity);card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(6),dp(4),dp(6),dp(6));card.setBackground(background(palette.card,18));
            int defaultHeight=info==null?110:Math.max(110,Math.min(320,dip(info.minHeight)+12));
            int preferred=dp(Math.max(100,Math.min(340,prefs.getInt("height_"+id,defaultHeight))));
            View content;
            try{
                if(info!=null){
                    AppWidgetHostView view=host.createView(activity,id,info);
                    // Report the actual size after the layout, only when it changes.
                    view.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
                        if(r-l<=0||b-t<=0||(r-l==or-ol&&b-t==ob-ot))return;
                        int w=Math.max(1,dip(r-l)),h=Math.max(1,dip(b-t));
                        try{view.updateAppWidgetSize(null,w,h,w,h);}catch(RuntimeException ignored){}
                    });
                    content=view;
                }else content=text("Quitá o volvé a añadir este widget.",13,palette.cardText,false);
            }catch(RuntimeException ex){content=text("No se pudo mostrar el widget.",13,palette.cardText,false);}
            card.addView(content,new LinearLayout.LayoutParams(-1,preferred));
            page.addView(card,new FrameLayout.LayoutParams(-1,preferred+dp(10),Gravity.CENTER));
            cards.addView(page,new LinearLayout.LayoutParams(-2,preferred+dp(10)));
            displayed.add(new Card(page,card,preferred,content));
        }
        root.requestLayout();
    }
    @Override public void close(){closed=true;stop();}
}
