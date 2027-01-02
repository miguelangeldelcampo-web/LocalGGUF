package ar.com.migue.localgguf;

import android.content.Context;
import android.view.MotionEvent;
import android.widget.ScrollView;

/** Follow streaming text without overriding a user's manual scroll back. */
final class TailScrollView extends ScrollView {
    private boolean following=true,moving,tailPosted;
    private final Runnable reachTail=()->{
        tailPosted=false;
        if(!following||getChildCount()==0)return;
        moving=true;
        scrollTo(0,Math.max(0,getChildAt(0).getHeight()-getHeight()+getPaddingTop()+getPaddingBottom()));
        moving=false;
    };
    TailScrollView(Context context){super(context);}
    private boolean nearTail(){
        if(getChildCount()==0)return true;
        return getChildAt(0).getHeight()-getHeight()+getPaddingTop()+getPaddingBottom()-getScrollY()
                <=Math.round(24*getResources().getDisplayMetrics().density);
    }
    void followLatest(){following=true;requestTail();}
    void requestTail(){
        if(!following||tailPosted)return;
        tailPosted=true;postDelayed(reachTail,32);
    }
    @Override protected void onScrollChanged(int x,int y,int ox,int oy){
        super.onScrollChanged(x,y,ox,oy);
        if(!moving&&y!=oy)following=nearTail();
    }
    @Override public boolean onTouchEvent(MotionEvent event){
        if(event.getActionMasked()==MotionEvent.ACTION_DOWN){following=false;removeCallbacks(reachTail);tailPosted=false;}
        boolean handled=super.onTouchEvent(event);
        if(event.getActionMasked()==MotionEvent.ACTION_UP||event.getActionMasked()==MotionEvent.ACTION_CANCEL)
            following=nearTail();
        return handled;
    }
    @Override protected void onDetachedFromWindow(){
        removeCallbacks(reachTail);tailPosted=false;super.onDetachedFromWindow();
    }
}
