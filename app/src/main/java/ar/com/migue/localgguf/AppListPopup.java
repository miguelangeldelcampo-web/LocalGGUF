package ar.com.migue.localgguf;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.PixelCopy;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupWindow;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** Compact glass list anchored above the launcher ellipsis. Only the app's
 * own window is read by PixelCopy; no screen recording and no other app capture. */
final class AppListPopup {
    private static final ExecutorService BLUR=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"LocalGGUF-glass");t.setDaemon(true);return t;});
    private final Activity host;
    private final UiPalette palette;
    private final View anchor;
    private final PopupWindow popup;
    private final FrameLayout panel;
    private final ImageView glass;
    private final ListView list;
    private final TextView title,empty;
    private final List<AppSearch.Entry> entries=new ArrayList<>();
    private final Adapter adapter=new Adapter();
    private final String heading;
    private final boolean hidden,selectOnly;
    private final Consumer<AppSearch.Entry> tap,longTap,left,right;
    private boolean disposed;
    AppListPopup(Activity host,UiPalette palette,View anchor,String heading,boolean hidden,boolean selectOnly,
                 List<AppSearch.Entry> initial,Consumer<AppSearch.Entry> tap,Consumer<AppSearch.Entry> longTap,
                 Consumer<AppSearch.Entry> left,Consumer<AppSearch.Entry> right){
        this.host=host;this.palette=palette;this.anchor=anchor;this.heading=heading;this.hidden=hidden;this.selectOnly=selectOnly;
        this.tap=tap;this.longTap=longTap;this.left=left;this.right=right;
        entries.addAll(initial);
        panel=new FrameLayout(host);
        int radius=dp(24);
        GradientDrawable base=new GradientDrawable();base.setColor(UiPalette.alpha(palette.card,110));base.setCornerRadius(radius);
        panel.setBackground(base);panel.setOutlineProvider(ViewOutlineProvider.BACKGROUND);panel.setClipToOutline(true);
        glass=new ImageView(host);glass.setScaleType(ImageView.ScaleType.FIT_XY);
        panel.addView(glass,new FrameLayout.LayoutParams(-1,-1));
        View overlay=new View(host);
        int tint=UiPalette.readableAlpha(palette.card,179,palette.cardText,palette.cardMuted);
        GradientDrawable glaze=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{tint,UiPalette.readableAlpha(palette.card,211,palette.cardText,palette.cardMuted)});
        overlay.setBackground(glaze);panel.addView(overlay,new FrameLayout.LayoutParams(-1,-1));
        GradientDrawable border=new GradientDrawable();border.setColor(Color.TRANSPARENT);
        border.setCornerRadius(radius);border.setStroke(dp(1),UiPalette.alpha(palette.cardText,95));panel.setForeground(border);
        LinearLayout content=new LinearLayout(host);content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(12),dp(10),dp(12),dp(9));panel.addView(content,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout head=new LinearLayout(host);head.setGravity(Gravity.CENTER_VERTICAL);head.setOrientation(LinearLayout.HORIZONTAL);
        title=text("",17,true);title.setSingleLine(true);title.setEllipsize(TextUtils.TruncateAt.END);
        title.setPadding(dp(5),0,0,0);head.addView(title,new LinearLayout.LayoutParams(0,dp(38),1));
        TextView close=text("×",23,false);close.setGravity(Gravity.CENTER);close.setContentDescription("Cerrar menú");
        close.setBackground(ripple());head.addView(close,new LinearLayout.LayoutParams(dp(38),dp(38)));
        close.setOnClickListener(v->dismiss());
        content.addView(head,new LinearLayout.LayoutParams(-1,-2));
        TextView hint=text(hidden?"Tocá para restaurar · ← Info":"← Info   ·   Ocultar →",12,false);
        hint.setTextColor(palette.cardMuted);hint.setPadding(dp(5),0,dp(5),dp(7));content.addView(hint);
        FrameLayout body=new FrameLayout(host);content.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        list=new ListView(host);list.setDivider(null);list.setDividerHeight(0);list.setCacheColorHint(Color.TRANSPARENT);
        list.setSelector(new ColorDrawable(Color.TRANSPARENT));list.setVerticalScrollBarEnabled(false);
        list.setPadding(0,0,0,dp(3));list.setClipToPadding(false);
        body.addView(list,new FrameLayout.LayoutParams(-1,-1));
        empty=text(hidden?"No hay aplicaciones ocultas.":"No hay aplicaciones disponibles.",14,false);
        empty.setGravity(Gravity.CENTER);empty.setTextColor(palette.cardMuted);empty.setPadding(dp(10),dp(5),dp(10),dp(5));
        body.addView(empty,new FrameLayout.LayoutParams(-1,-1));list.setEmptyView(empty);
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent,v,i,id)->{if(i>=0&&i<entries.size())tap.accept(entries.get(i));});
        if(longTap!=null)list.setOnItemLongClickListener((parent,v,i,id)->{
            if(i>=0&&i<entries.size()){longTap.accept(entries.get(i));return true;}return false;
        });
        AppPropertySwipe.bindList(list,i->{if(i>=0&&i<entries.size())left.accept(entries.get(i));},
                i->{if(i>=0&&i<entries.size())right.accept(entries.get(i));});
        updateTitle();
        popup=new PopupWindow(panel,-2,-2,true);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));popup.setOutsideTouchable(true);
        popup.setElevation(dp(18));popup.setClippingEnabled(true);
        popup.setInputMethodMode(PopupWindow.INPUT_METHOD_NOT_NEEDED);
        popup.setOnDismissListener(()->{disposed=true;glass.setImageDrawable(null);});
    }
    private int dp(float d){return Math.round(d*host.getResources().getDisplayMetrics().density);}
    private TextView text(String label,int size,boolean bold){
        TextView t=new TextView(host);t.setText(label);t.setTextSize(size);t.setTextColor(palette.cardText);
        t.setGravity(Gravity.CENTER_VERTICAL);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;
    }
    private RippleDrawable ripple(){
        GradientDrawable mask=new GradientDrawable();mask.setCornerRadius(dp(12));mask.setColor(Color.WHITE);
        return new RippleDrawable(ColorStateList.valueOf(UiPalette.alpha(palette.cardText,34)),null,mask);
    }
    private void updateTitle(){title.setText(heading+" · "+entries.size());}
    void replace(List<AppSearch.Entry> data){if(disposed)return;entries.clear();entries.addAll(data);adapter.notifyDataSetChanged();updateTitle();}
    void show(){
        if(disposed||!anchor.isAttachedToWindow()||host.isFinishing())return;
        View root=anchor.getRootView();
        Rect visible=new Rect();anchor.getWindowVisibleDisplayFrame(visible);
        int[] a=new int[2],r=new int[2];anchor.getLocationOnScreen(a);root.getLocationOnScreen(r);
        int left=Math.max(visible.left,r[0]),top=Math.max(visible.top,r[1]);
        int right=Math.min(visible.right,r[0]+root.getWidth()),bottom=Math.min(visible.bottom,r[1]+root.getHeight());
        if(right<=left||bottom<=top)return;
        AppMenuGeometry.Placement pos=AppMenuGeometry.place(left,top,right,bottom,a[0],a[1],anchor.getHeight(),entries.size(),host.getResources().getDisplayMetrics().density);
        popup.setWidth(pos.w);popup.setHeight(pos.h);
        // Use window coordinates for the source crop; avoid reading a dialog's or another app's window.
        if(root==host.getWindow().getDecorView()){
            int[] win=new int[2];root.getLocationInWindow(win);
            Rect crop=new Rect(pos.x-r[0]+win[0],pos.y-r[1]+win[1],pos.x-r[0]+win[0]+pos.w,pos.y-r[1]+win[1]+pos.h);
            capture(crop,pos.w,pos.h);
        }
        try{
            popup.showAsDropDown(anchor,pos.x-a[0],pos.y-a[1]-anchor.getHeight(),Gravity.LEFT);
            panel.setAlpha(0f);panel.setTranslationY(dp(8));panel.animate().alpha(1f).translationY(0).setDuration(180).start();
        }catch(RuntimeException ex){disposed=true;android.util.Log.w("LocalGGUF","No se pudo abrir el menú flotante",ex);}
    }
    private void capture(Rect crop,int w,int h){
        // PixelCopy writes only a tiny downsample (at most 144x216).
        float scale=Math.min(1f,Math.min(144f/w,216f/h));
        Bitmap bitmap;
        try{bitmap=Bitmap.createBitmap(Math.max(1,Math.round(w*scale)),Math.max(1,Math.round(h*scale)),Bitmap.Config.ARGB_8888);}
        catch(OutOfMemoryError ex){return;}
        try{
            PixelCopy.request(host.getWindow(),crop,bitmap,result->{
                if(result!=PixelCopy.SUCCESS||disposed){bitmap.recycle();return;}
                BLUR.execute(()->{
                    try{
                        GlassBlur.blur(bitmap);
                        host.runOnUiThread(()->{
                            if(disposed){bitmap.recycle();return;}
                            glass.setImageBitmap(bitmap);glass.setAlpha(0f);glass.animate().alpha(1f).setDuration(160).start();
                        });
                    }catch(RuntimeException|OutOfMemoryError ex){bitmap.recycle();}
                });
            },new Handler(Looper.getMainLooper()));
        }catch(RuntimeException ex){bitmap.recycle();}
    }
    void dismiss(){disposed=true;if(popup.isShowing())popup.dismiss();}
    boolean showing(){return popup.isShowing()&&!disposed;}
    private final class Adapter extends BaseAdapter{
        public int getCount(){return entries.size();}
        public Object getItem(int i){return entries.get(i);}
        public long getItemId(int i){return i;}
        public View getView(int i,View convert,ViewGroup parent){
            TextView row=convert instanceof TextView?(TextView)convert:text("",15,false);
            row.setLayoutParams(new android.widget.AbsListView.LayoutParams(-1,dp(48)));
            row.setPadding(dp(13),0,dp(13),0);row.setGravity(Gravity.CENTER_VERTICAL);
            row.setSingleLine(true);row.setEllipsize(TextUtils.TruncateAt.END);row.setBackground(ripple());
            row.setTranslationX(0);row.setAlpha(1f);
            AppSearch.Entry e=entries.get(i);row.setText(AppSearch.display(e,entries));
            row.setContentDescription(e.label+(hidden?", tocar para restaurar":selectOnly?", tocar para completar":", tocar para abrir")+", deslizá a la izquierda para información; a la derecha para "+(hidden?"restaurar":"ocultar"));
            return row;
        }
    }
}
