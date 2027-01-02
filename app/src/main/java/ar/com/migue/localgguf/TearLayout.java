package ar.com.migue.localgguf;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

/** Interactive cloth tear. A local aperture originates at the actual touch, follows
 * the fingertip, and repairs itself after every release. No bitmap decoding here. */
final class TearLayout extends FrameLayout {
    private final View content,reply,header,footer;
    private final TearMaterialRenderer material;
    private final TearGeometry geometry=new TearGeometry();
    private final Paint imagePaint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Path aperture=new Path();
    private final Path ridgeOne=new Path(),ridgeTwo=new Path(),ridgeThree=new Path();
    private final RectF imageDst=new RectF();
    private final float slop;
    private float downX,downY,tipY,length,opening=1f,tension=1f,releaseTension=1f;
    private long lastMoveNanos;
    private int activePointer=-1,imageEpoch;
    private boolean eligible,dragging,repairing;
    private Bitmap preparedImage,gestureImage;
    private Shader defaultSky;
    private long repairStart;
    private float fromLength,fromY;
    private final Choreographer.FrameCallback repairFrame=this::repairAt;

    TearLayout(Context context,View content,View reply,View header,View footer,int materialColor){
        super(context);this.content=content;this.reply=reply;this.header=header;this.footer=footer;
        material=new TearMaterialRenderer(materialColor,density());
        slop=ViewConfiguration.get(context).getScaledTouchSlop();
        addView(content,new LayoutParams(-1,-1));
    }
    private float density(){return getResources().getDisplayMetrics().density;}
    private float dp(float value){return value*density();}

    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        if(getWidth()>0&&getHeight()>0)material.resize(getWidth(),getHeight());
        material.prepare(getContext());prepareImage();
    }
    private void prepareImage(){
        int token=++imageEpoch;
        TearImageCache.request(getContext(),image->{
            if(token!=imageEpoch||!isAttachedToWindow())return;
            preparedImage=image;
            // Freeze the bitmap for an entire gesture. An asynchronous load never
            // replaces the background in the middle of a visible tear.
        });
    }
    void invalidateImage(){
        reset();preparedImage=null;TearImageCache.invalidate();
        if(isAttachedToWindow())prepareImage();
    }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){
        super.onSizeChanged(w,h,oldw,oldh);
        reset();material.resize(w,h);
        defaultSky=new LinearGradient(0,0,Math.max(1,w)*.25f,Math.max(1,h),
                new int[]{0xff0a1427,0xff203b59,0xff496c7b,0xffe0a17b},new float[]{0,.43f,.76f,1},Shader.TileMode.CLAMP);
        makeRidge(ridgeOne,w,h,new float[]{.67f,.53f,.66f,.43f,.62f,.51f,.68f});
        makeRidge(ridgeTwo,w,h,new float[]{.80f,.68f,.76f,.61f,.79f,.65f,.73f});
        makeRidge(ridgeThree,w,h,new float[]{.88f,.80f,.91f,.76f,.84f,.83f,.79f});
    }
    private static void makeRidge(Path path,float w,float h,float[] y){
        path.rewind();path.moveTo(0,h);
        for(int i=0;i<y.length;i++)path.lineTo(w*i/(y.length-1f),h*y[i]);
        path.lineTo(w,h);path.close();
    }
    private void fitImage(){
        if(gestureImage==null||getWidth()==0||getHeight()==0)return;
        float scale=Math.max(getWidth()/(float)gestureImage.getWidth(),getHeight()/(float)gestureImage.getHeight());
        float w=gestureImage.getWidth()*scale,h=gestureImage.getHeight()*scale;
        imageDst.set((getWidth()-w)/2,(getHeight()-h)/2,(getWidth()+w)/2,(getHeight()+h)/2);
    }
    private void drawBackdrop(Canvas canvas){
        // Subtle relative parallax: the image feels farther behind the torn
        // sheet. Overscan is larger than translation, so no empty image edges.
        int state=canvas.save();
        float w=getWidth(),h=getHeight(),progress=geometry.extent>0?length/geometry.extent:0;
        canvas.scale(1.025f,1.025f,w*.5f,h*.5f);
        canvas.translate(-geometry.direction*w*.007f*progress,
                -(tipY-geometry.originY)*.009f*progress);
        drawRawBackdrop(canvas);
        canvas.restoreToCount(state);
    }
    private void drawRawBackdrop(Canvas canvas){
        imagePaint.setColor(Color.WHITE);
        if(gestureImage!=null){imagePaint.setShader(null);canvas.drawBitmap(gestureImage,null,imageDst,imagePaint);return;}
        float w=getWidth(),h=getHeight();
        imagePaint.setShader(defaultSky);canvas.drawRect(0,0,w,h,imagePaint);imagePaint.setShader(null);
        imagePaint.setColor(0xfff4d7ae);canvas.drawCircle(w*.72f,h*.32f,Math.min(w,h)*.085f,imagePaint);
        imagePaint.setColor(0xff284555);canvas.drawPath(ridgeOne,imagePaint);
        imagePaint.setColor(0xff152f40);canvas.drawPath(ridgeTwo,imagePaint);
        imagePaint.setColor(0xff0b2031);canvas.drawPath(ridgeThree,imagePaint);
    }
    private void paths(int n){
        aperture.rewind();
        aperture.moveTo(geometry.x[0],geometry.upper[0]);
        for(int i=1;i<n;i++)aperture.lineTo(geometry.x[i],geometry.upper[i]);
        for(int i=n-2;i>=0;i--)aperture.lineTo(geometry.x[i],geometry.lower[i]);
        aperture.close();
    }
    @Override protected void dispatchDraw(Canvas canvas){
        super.dispatchDraw(canvas);
        if(length<=0||(!dragging&&!repairing))return;
        int n=geometry.build(length,tipY,opening);
        if(n<3||geometry.area<.25f)return;
        paths(n);
        material.build(geometry,tension);
        int state=canvas.save();
        canvas.clipPath(aperture);
        drawBackdrop(canvas);
        material.drawInside(canvas);
        canvas.restoreToCount(state);
        // The folded front surface is outside the hole; sharp contact shadows
        // and thickness remain on the rear image inside the aperture.
        state=canvas.save();
        canvas.clipOutPath(aperture);
        material.drawOutside(canvas);
        canvas.restoreToCount(state);
        material.drawRim(canvas);
    }
    private boolean isEligible(float x,float y){
        if(y<header.getBottom()||y>=footer.getTop())return false;
        return (y>=reply.getTop()&&y<reply.getBottom())||x<dp(18)||x>getWidth()-dp(18);
    }
    private void trackDown(MotionEvent event){
        activePointer=event.getPointerId(0);
        downX=event.getX(0);downY=event.getY(0);
        eligible=!repairing&&isEligible(downX,downY);
    }
    private boolean classify(MotionEvent event){
        if(!eligible||repairing||dragging)return false;
        int index=event.findPointerIndex(activePointer);
        if(index<0){eligible=false;return false;}
        float x=event.getX(index),y=event.getY(index),dx=x-downX,dy=y-downY;
        if(GesturePolicy.horizontal(dx,dy,slop)){
            geometry.begin(getWidth(),getHeight(),downX,downY,dx<0?-1:1,density());
            dragging=true;opening=1f;tension=1f;lastMoveNanos=0;
            gestureImage=preparedImage;fitImage();material.beginGesture();
            move(x,y);return true;
        }
        // Once vertical motion wins, this touch sequence is never stolen.
        if(GesturePolicy.vertical(dx,dy,slop))eligible=false;
        return false;
    }
    private void move(float x,float y){
        float next=geometry.lengthFor(x);
        long now=System.nanoTime();
        if(lastMoveNanos>0&&now>lastMoveNanos){
            float dt=Math.max(.006f,(now-lastMoveNanos)/1_000_000_000f);
            float speed=Math.abs(next-length)/(density()*dt);
            float goal=.93f+Math.min(.34f,speed/2200f);
            tension=.79f*tension+.21f*goal;
        }
        lastMoveNanos=now;length=next;tipY=geometry.clampY(y);
        postInvalidateOnAnimation();
    }
    @Override public boolean onInterceptTouchEvent(MotionEvent event){
        switch(event.getActionMasked()){
            case MotionEvent.ACTION_DOWN:trackDown(event);return false;
            case MotionEvent.ACTION_MOVE:
                if(dragging)return true;
                return classify(event);
            case MotionEvent.ACTION_POINTER_DOWN:eligible=false;return false;
            case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:
                eligible=false;activePointer=-1;return false;
            default:return false;
        }
    }
    @Override public boolean onTouchEvent(MotionEvent event){
        switch(event.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                // If no child consumed DOWN, still allow a rip from vacant space.
                trackDown(event);return eligible;
            case MotionEvent.ACTION_MOVE:{
                if(!dragging)classify(event);
                int index=event.findPointerIndex(activePointer);
                if(dragging&&index>=0)move(event.getX(index),event.getY(index));
                return dragging||eligible;
            }
            case MotionEvent.ACTION_UP:{
                if(dragging){
                    int index=event.findPointerIndex(activePointer);
                    if(index>=0)move(event.getX(index),event.getY(index));
                    startRepair();
                }
                eligible=false;activePointer=-1;return true;
            }
            case MotionEvent.ACTION_CANCEL:case MotionEvent.ACTION_POINTER_DOWN:
                if(dragging)startRepair();
                eligible=false;activePointer=-1;return true;
            case MotionEvent.ACTION_POINTER_UP:
                if(dragging&&event.getPointerId(event.getActionIndex())==activePointer)startRepair();
                eligible=false;return true;
            default:return dragging;
        }
    }
    private void startRepair(){
        if(repairing)return;
        dragging=false;eligible=false;activePointer=-1;
        if(length<=0){finishRepair();return;}
        fromLength=length;fromY=tipY;releaseTension=tension;repairing=true;repairStart=System.nanoTime();
        // Monotonic elapsed time, independent of the Android animator scale.
        Choreographer.getInstance().postFrameCallback(repairFrame);
        postInvalidateOnAnimation();
    }
    private void repairAt(long frameTimeNanos){
        if(!repairing)return;
        long elapsed=Math.max(0L,frameTimeNanos-repairStart);
        float f=TearGeometry.repairFraction(elapsed);
        if(f<=0){finishRepair();return;}
        float healing=(float)Math.sqrt(f);
        length=fromLength*healing;tipY=geometry.originY+(fromY-geometry.originY)*healing;
        opening=healing;
        tension=TearMaterialGeometry.releaseTension(releaseTension,f,elapsed);
        invalidate();
        Choreographer.getInstance().postFrameCallback(repairFrame);
    }
    private void finishRepair(){
        dragging=repairing=false;eligible=false;activePointer=-1;length=0;opening=1;
        gestureImage=null;material.clearGesture();tension=1;lastMoveNanos=0;invalidate();
    }
    boolean closeIfOpen(){
        if(dragging){startRepair();return true;}
        return repairing;
    }
    void reset(){
        Choreographer.getInstance().removeFrameCallback(repairFrame);
        finishRepair();
        // preparedImage is intentionally retained between gestures and pauses.
    }
    @Override protected void onDetachedFromWindow(){
        reset();material.dispose();++imageEpoch;preparedImage=null;super.onDetachedFromWindow();
    }
}
