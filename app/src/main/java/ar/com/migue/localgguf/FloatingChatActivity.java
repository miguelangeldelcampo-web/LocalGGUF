package ar.com.migue.localgguf;

import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

/** Bounded draggable translucent conversation fallback; no system overlay permission. */
public final class FloatingChatActivity extends MainActivity {
    private int screenWidth,screenHeight,width,height;
    private boolean placed;
    @Override protected boolean isWindow(){return true;}
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        getWindow().setDimAmount(0f);
        getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        setFinishOnTouchOutside(false);
    }
    @Override protected void onStart(){super.onStart();place();}
    private void place(){
        DisplayMetrics m=new DisplayMetrics();getWindowManager().getDefaultDisplay().getRealMetrics(m);
        screenWidth=m.widthPixels;screenHeight=m.heightPixels;
        width=Math.max(1,Math.round(screenWidth*.91f));height=Math.max(1,Math.round(screenHeight*.72f));
        WindowManager.LayoutParams p=getWindow().getAttributes();p.gravity=Gravity.TOP|Gravity.START;
        p.width=width;p.height=height;
        if(!placed){p.x=(screenWidth-width)/2;p.y=Math.round(screenHeight*.09f);placed=true;}
        p.x=Math.max(0,Math.min(screenWidth-width,p.x));p.y=Math.max(0,Math.min(screenHeight-height,p.y));
        getWindow().setAttributes(p);
    }
    @Override protected boolean hasCustomDragHandle(){return true;}
    @Override protected void configureWindowHeader(View handle){
        handle.setContentDescription("Arrastrá para mover la ventana.");
        handle.setOnTouchListener(new View.OnTouchListener(){
            float firstX,firstY;int initialX,initialY;
            @Override public boolean onTouch(View v,MotionEvent e){
                WindowManager.LayoutParams p=getWindow().getAttributes();
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:firstX=e.getRawX();firstY=e.getRawY();initialX=p.x;initialY=p.y;return true;
                    case MotionEvent.ACTION_MOVE:
                        p.x=Math.max(0,Math.min(Math.max(0,screenWidth-width),initialX+Math.round(e.getRawX()-firstX)));
                        p.y=Math.max(0,Math.min(Math.max(0,screenHeight-height),initialY+Math.round(e.getRawY()-firstY)));
                        getWindow().setAttributes(p);return true;
                    case MotionEvent.ACTION_UP:v.performClick();return true;
                    case MotionEvent.ACTION_CANCEL:return true;
                }
                return false;
            }
        });
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration c){super.onConfigurationChanged(c);placed=false;place();}
}
