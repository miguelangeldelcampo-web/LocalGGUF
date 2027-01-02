package ar.com.migue.localgguf;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Continuous left-to-right ticker, with separate real clickable notification views. */
final class NotificationTicker extends ViewGroup implements AutoCloseable {
    private final Activity host;
    private final UiPalette palette;
    private final LinearLayout[] strips=new LinearLayout[3];
    private final Runnable observer=this::refresh;
    private List<TickerText.Line> lines=Collections.emptyList(),pending;
    private boolean active,closed,touching,framePosted;
    private int period;
    private double phase;
    private long last;
    private final Runnable frame=new Runnable(){
        @Override public void run(){
            framePosted=false;
            if(!canTick()){last=0;return;}
            long now=SystemClock.uptimeMillis();
            // Positive translation = left to right. Clamp after a long frame
            // so resuming or a busy CPU cannot jump the banner abruptly.
            long elapsed=last==0?0:Math.min(64,Math.max(0,now-last));
            last=now;
            phase=TickerText.advance(phase,dp(48)*elapsed/1000d,period);
            translate();
            scheduleFrame();
        }
    };
    NotificationTicker(Activity host,UiPalette palette){
        super(host);this.host=host;this.palette=palette;
        setClipChildren(true);setClipToPadding(true);
        GradientDrawable bg=new GradientDrawable();
        bg.setCornerRadius(dp(16));
        bg.setColor(UiPalette.readableAlpha(palette.card,215,palette.cardText,palette.cardMuted));
        setBackground(bg);setClipToOutline(true);
        for(int i=0;i<strips.length;i++){
            LinearLayout row=new LinearLayout(host);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            strips[i]=row;
            addView(row,new LayoutParams(LayoutParams.WRAP_CONTENT,LayoutParams.MATCH_PARENT));
        }
        setVisibility(GONE);
    }
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String value,boolean separator){
        TextView v=new TextView(host);
        v.setText(value);v.setTextSize(TypedValue.COMPLEX_UNIT_SP,22);
        v.setTypeface(Typeface.DEFAULT,separator?Typeface.NORMAL:Typeface.BOLD);
        v.setTextColor(separator?palette.cardMuted:palette.cardText);
        v.setGravity(Gravity.CENTER_VERTICAL);v.setSingleLine(true);
        v.setPadding(dp(separator?4:10),0,dp(separator?4:10),0);
        return v;
    }
    private static boolean same(List<TickerText.Line> a,List<TickerText.Line> b){
        if(a.size()!=b.size())return false;
        for(int i=0;i<a.size();i++){
            TickerText.Line x=a.get(i),y=b.get(i);
            if(!x.key.equals(y.key)||!x.pkg.equals(y.pkg)||!x.display().equals(y.display()))return false;
        }
        return true;
    }
    void refresh(){
        if(closed||!active)return;
        List<TickerText.Line> latest=NotificationFeed.lines(host);
        if(touching&&!latest.isEmpty()){pending=latest;return;}
        // If the touched notification disappears, the view may no longer
        // receive ACTION_UP. Reset the hold so the next notice can appear.
        if(latest.isEmpty())touching=false;
        apply(latest);
    }
    private void apply(List<TickerText.Line> latest){
        pending=null;
        if(same(lines,latest)){
            syncVisibility();
            if(!lines.isEmpty())scheduleFrame();
            return;
        }
        lines=new ArrayList<>(latest);
        stopFrames();
        for(LinearLayout strip:strips){
            strip.removeAllViews();
            for(int i=0;i<lines.size();i++){
                TickerText.Line line=lines.get(i);
                TextView item=text(line.display(),false);
                item.setContentDescription(line.display()+". Abrir "+line.app);
                item.setClickable(true);item.setFocusable(true);
                item.setOnClickListener(v->NotificationFeed.open(host,line.key));
                strip.addView(item,new LinearLayout.LayoutParams(-2,-1));
                if(lines.size()>1){
                    TickerText.Line next=lines.get((i+1)%lines.size());
                    TextView sep=text(TickerText.separator(line,next),true);
                    sep.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                    strip.addView(sep,new LinearLayout.LayoutParams(-2,-1));
                }
            }
        }
        phase=0;
        syncVisibility();
        requestLayout();
        scheduleFrame();
    }
    private void syncVisibility(){
        // Reserve the same band while enabled and authorized, even with no
        // active notices, so arriving/cleared notices do not move the widget.
        boolean allowed=active&&NotificationFeed.enabled(host)&&NotificationFeed.granted(host);
        setVisibility(!allowed?GONE:lines.isEmpty()?INVISIBLE:VISIBLE);
    }
    void resume(){
        if(active||closed)return;
        active=true;NotificationFeed.observe(observer);
    }
    void pause(){
        if(!active)return;
        active=false;touching=false;pending=null;
        NotificationFeed.unobserve(observer);stopFrames();apply(Collections.emptyList());
    }
    @Override public void close(){pause();closed=true;}
    @Override protected LayoutParams generateDefaultLayoutParams(){
        return new LayoutParams(LayoutParams.WRAP_CONTENT,LayoutParams.MATCH_PARENT);
    }
    @Override protected void onMeasure(int ws,int hs){
        int width=MeasureSpec.getSize(ws);
        float fontPx=TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,22,getResources().getDisplayMetrics());
        int height=resolveSize(Math.max(dp(44),(int)Math.ceil(fontPx*1.5f)+dp(10)),hs);
        int content=0;
        for(LinearLayout strip:strips){
            strip.measure(MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED),
                    MeasureSpec.makeMeasureSpec(height,MeasureSpec.EXACTLY));
            content=Math.max(content,strip.getMeasuredWidth());
        }
        period=TickerText.period(content,width,dp(24));
        phase=TickerText.advance(phase,0,period);
        setMeasuredDimension(width,height);
    }
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
        for(int i=0;i<strips.length;i++){
            LinearLayout strip=strips[i];
            int left=(i-1)*period;
            strip.layout(left,0,left+strip.getMeasuredWidth(),getHeight());
        }
        translate();scheduleFrame();
    }
    private void translate(){
        float x=(float)phase;
        for(LinearLayout strip:strips)strip.setTranslationX(x);
    }
    private boolean canTick(){
        return active&&!closed&&!touching&&!lines.isEmpty()&&period>0&&getWidth()>0
                &&isAttachedToWindow()&&isShown()&&getWindowVisibility()==VISIBLE;
    }
    private void scheduleFrame(){
        if(!framePosted&&canTick()){framePosted=true;postOnAnimation(frame);}
    }
    private void stopFrames(){removeCallbacks(frame);framePosted=false;last=0;}
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){touching=true;stopFrames();}
        boolean handled=super.dispatchTouchEvent(event);
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL||
                (action==MotionEvent.ACTION_DOWN&&!handled)){
            touching=false;
            if(pending!=null)apply(pending);
            scheduleFrame();
        }
        return handled;
    }
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();scheduleFrame();}
    @Override protected void onDetachedFromWindow(){stopFrames();super.onDetachedFromWindow();}
    @Override protected void onWindowVisibilityChanged(int visibility){
        super.onWindowVisibilityChanged(visibility);
        if(visibility==VISIBLE)scheduleFrame();else stopFrames();
    }
}
