package ar.com.migue.localgguf;

import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.ListView;
import java.util.function.IntConsumer;

/** Swipe a row left to open properties; normal taps, long presses and vertical scrolling remain native. */
final class AppPropertySwipe implements View.OnTouchListener {
    private final ListView list;
    private final IntConsumer action;
    private final float slop, threshold;
    private final boolean exclusive;
    private float x,y;
    private int row=-1;
    private boolean tracking, swiping;
    private AppPropertySwipe(View view,ListView list,IntConsumer action,boolean exclusive){
        this.list=list;this.action=action;this.exclusive=exclusive;
        slop=ViewConfiguration.get(view.getContext()).getScaledTouchSlop();
        threshold=Math.max(slop*3,64*view.getResources().getDisplayMetrics().density);
    }
    static void bindList(ListView list,IntConsumer action){list.setOnTouchListener(new AppPropertySwipe(list,list,action,false));}
    static void bindView(View view,Runnable action,boolean exclusive){view.setOnTouchListener(new AppPropertySwipe(view,null,i->action.run(),exclusive));}
    private void releaseParent(View view){if(view.getParent()!=null)view.getParent().requestDisallowInterceptTouchEvent(false);}
    @Override public boolean onTouch(View v,MotionEvent e){
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                x=e.getX();y=e.getY();row=list==null?0:list.pointToPosition((int)x,(int)y);
                tracking=row>=0;swiping=false;
                if(tracking&&exclusive&&v.getParent()!=null)v.getParent().requestDisallowInterceptTouchEvent(true);
                return false;
            case MotionEvent.ACTION_POINTER_DOWN:
                tracking=false;
                if(swiping){swiping=false;releaseParent(v);return true;}
                releaseParent(v);return false;
            case MotionEvent.ACTION_MOVE:
                if(!tracking)return swiping;
                float dx=e.getX()-x,dy=e.getY()-y;
                if(!swiping&&GesturePolicy.left(dx,dy,slop)){
                    swiping=true;
                    MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);
                    v.onTouchEvent(cancel);cancel.recycle();
                    v.setPressed(false);v.cancelLongPress();
                    if(v.getParent()!=null)v.getParent().requestDisallowInterceptTouchEvent(true);
                }else if(!swiping&&(Math.abs(dy)>slop||dx>slop)){
                    tracking=false;releaseParent(v);
                }
                return swiping;
            case MotionEvent.ACTION_UP:
                boolean consumed=swiping;
                boolean accepted=swiping&&e.getX()-x<=-threshold&&GesturePolicy.left(e.getX()-x,e.getY()-y,slop);
                int index=row;tracking=false;swiping=false;releaseParent(v);
                if(accepted&&index>=0)action.accept(index);
                return consumed;
            case MotionEvent.ACTION_CANCEL:
                boolean was=swiping;tracking=false;swiping=false;releaseParent(v);return was;
            default:return swiping;
        }
    }
}
