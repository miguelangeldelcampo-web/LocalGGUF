package ar.com.migue.localgguf;

import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.ListView;
import java.util.function.IntConsumer;

/** Horizontal swipe actions on list rows; vertical motion always keeps native scrolling. */
final class AppPropertySwipe implements View.OnTouchListener {
    private final ListView list;
    private final IntConsumer left,right;
    private final float slop,threshold;
    private final boolean exclusive;
    private float x,y;
    private int row=-1,direction;
    private boolean tracking,swiping,pulsed;
    private View sliding;
    private AppPropertySwipe(View view,ListView list,IntConsumer left,IntConsumer right,boolean exclusive){
        this.list=list;this.left=left;this.right=right;this.exclusive=exclusive;
        slop=ViewConfiguration.get(view.getContext()).getScaledTouchSlop();
        threshold=Math.max(slop*3,58*view.getResources().getDisplayMetrics().density);
    }
    static void bindList(ListView list,IntConsumer left){bindList(list,left,null);}
    static void bindList(ListView list,IntConsumer left,IntConsumer right){list.setOnTouchListener(new AppPropertySwipe(list,list,left,right,false));}
    static void bindView(View view,Runnable action,boolean exclusive){view.setOnTouchListener(new AppPropertySwipe(view,null,i->action.run(),null,exclusive));}
    private void releaseParent(View view){if(view.getParent()!=null)view.getParent().requestDisallowInterceptTouchEvent(false);}
    private void clearRow(){
        if(sliding!=null){sliding.setTranslationX(0f);sliding.setAlpha(1f);sliding=null;}
    }
    private void haptic(View v){if(!pulsed){pulsed=true;v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);}}
    @Override public boolean onTouch(View v,MotionEvent e){
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                clearRow();x=e.getX();y=e.getY();row=list==null?0:list.pointToPosition((int)x,(int)y);
                tracking=row>=0;swiping=false;pulsed=false;direction=0;
                if(tracking&&exclusive&&v.getParent()!=null)v.getParent().requestDisallowInterceptTouchEvent(true);
                return false;
            case MotionEvent.ACTION_POINTER_DOWN:
                tracking=false;clearRow();
                if(swiping){swiping=false;releaseParent(v);return true;}
                releaseParent(v);return false;
            case MotionEvent.ACTION_MOVE:
                if(!tracking)return swiping;
                float dx=e.getX()-x,dy=e.getY()-y;
                int possible=GesturePolicy.swipeDirection(dx,dy,slop,right!=null);
                if(!swiping&&possible!=0){
                    swiping=true;direction=possible;
                    sliding=list==null?v:list.getChildAt(row-list.getFirstVisiblePosition());
                    MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);
                    v.onTouchEvent(cancel);cancel.recycle();
                    v.setPressed(false);v.cancelLongPress();
                    if(v.getParent()!=null)v.getParent().requestDisallowInterceptTouchEvent(true);
                }else if(!swiping&&(GesturePolicy.vertical(dx,dy,slop)||(right==null&&dx>slop))){
                    tracking=false;releaseParent(v);
                }
                if(swiping){
                    float travel=Math.max(0,direction*dx);
                    if(sliding!=null){sliding.setTranslationX(direction*Math.min(threshold*.86f,travel*.64f));sliding.setAlpha(1f-.18f*Math.min(1,travel/threshold));}
                    if(travel>=threshold&&GesturePolicy.swipeDirection(dx,dy,slop,right!=null)==direction)haptic(v);
                }
                return swiping;
            case MotionEvent.ACTION_UP:
                boolean consumed=swiping;
                boolean accepted=swiping&&direction*(e.getX()-x)>=threshold&&
                        GesturePolicy.swipeDirection(e.getX()-x,e.getY()-y,slop,right!=null)==direction;
                int index=row,dir=direction;tracking=false;swiping=false;clearRow();releaseParent(v);
                if(accepted&&index>=0){haptic(v);IntConsumer action=dir<0?left:right;if(action!=null)action.accept(index);}
                return consumed;
            case MotionEvent.ACTION_CANCEL:
                boolean was=swiping;tracking=false;swiping=false;clearRow();releaseParent(v);return was;
            default:return swiping;
        }
    }
}
