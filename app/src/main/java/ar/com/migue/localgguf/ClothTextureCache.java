package ar.com.migue.localgguf;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** Real fabric sampled from the supplied reference, not a premade hole.
 * Decode and rectify once on a background worker; no screen capture. */
final class ClothTextureCache {
    static final int RIM_HEIGHT=48;
    static final int RIM_WIDTH=320;
    static final class Atlas {
        final Bitmap weave,top,bottom;
        Atlas(Bitmap weave,Bitmap top,Bitmap bottom){this.weave=weave;this.top=top;this.bottom=bottom;}
    }
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final ArrayList<Consumer<Atlas>> waiting=new ArrayList<>();
    private static boolean started,ready;
    private static Atlas atlas;
    // Photographic rim landmarks, in original 906 x 511 image coordinates.
    // The strips sample only a narrow edge and do not contain a static hole.
    private static final int[] TOP_X={300,320,340,360,380,400,420,440,460,480,500,520,540,560,580,600,620};
    private static final int[] TOP_Y={203,193,189,188,187,186,186,183,182,188,191,194,195,197,207,214,224};
    private static final int[] BOT_X={320,340,360,380,400,420,440,460,480,500,520,540,560,580,600,620,640};
    private static final int[] BOT_Y={259,274,280,286,301,311,320,329,332,333,342,341,344,337,327,320,308};

    static void request(Context context,Consumer<Atlas> cb){
        if(ready){cb.accept(atlas);return;}
        waiting.add(cb);
        if(started)return;started=true;
        Context app=context.getApplicationContext();
        java.util.concurrent.ExecutorService worker=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"LocalGGUF-cloth-atlas");t.setDaemon(true);return t;});
        worker.execute(()->{
            Atlas decoded=null;
            try(InputStream stream=app.getAssets().open("tear/cloth_reference.webp")){
                Bitmap image=BitmapFactory.decodeStream(stream);
                if(image!=null){
                    decoded=extract(image);image.recycle();
                }
            }catch(Exception|OutOfMemoryError ex){Log.w("LocalGGUF","Textura de tela no disponible; se usará respaldo procedural",ex);}
            final Atlas result=decoded;
            MAIN.post(()->{
                atlas=result;ready=true;
                ArrayList<Consumer<Atlas>> callbacks=new ArrayList<>(waiting);waiting.clear();
                for(Consumer<Atlas> listener:callbacks)listener.accept(result);
            });
        });
        worker.shutdown();
    }
    private static Atlas extract(Bitmap image){
        int w=image.getWidth(),h=image.getHeight();
        int[] pixels=new int[w*h];image.getPixels(pixels,0,w,0,0,w,h);
        // Unbroken twill on the far left of the reference (no aperture).
        int size=160;int[] tile=new int[size*size];
        for(int y=0;y<size;y++)for(int x=0;x<size;x++){
            float sx=(40+x*.86f)*w/906f,sy=(170+y*.90f)*h/511f;
            int c=sample(pixels,w,h,sx,sy);
            // Keep its natural thread contrast without carrying the large
            // illumination gradient of the reference into a repeated tile.
            int l=luma(c);int v=clampInt(14+(int)(l*.80f),0,88);
            tile[y*size+x]=0xff000000|(v<<16)|(v<<8)|v;
        }
        Bitmap weave=Bitmap.createBitmap(tile,size,size,Bitmap.Config.ARGB_8888);
        Bitmap top=strip(pixels,w,h,TOP_X,TOP_Y,true),bottom=strip(pixels,w,h,BOT_X,BOT_Y,false);
        return new Atlas(weave,top,bottom);
    }
    private static Bitmap strip(int[] pixels,int w,int h,int[] xx,int[] yy,boolean upper){
        int[] data=new int[RIM_WIDTH*RIM_HEIGHT];
        for(int u=0;u<RIM_WIDTH;u++){
            float px=xx[0]+(xx[xx.length-1]-xx[0])*u/(float)(RIM_WIDTH-1);
            float seam=interpolate(px,xx,yy);
            for(int v=0;v<RIM_HEIGHT;v++){
                float t=v/(float)(RIM_HEIGHT-1);
                float dy=(t-.66f)*39f;
                float sx=px*w/906f,sy=(seam+(upper?dy:-dy))*h/511f;
                int c=sample(pixels,w,h,sx,sy);
                // A matte real-fabric rim: dark, variable highlights, not gold.
                int l=luma(c),gray=clampInt((int)(l*(upper?.80f:.94f)),0,125);
                float alpha=smooth(t/.34f)*(1-smooth((t-.72f)/.28f));
                int a=clampInt(Math.round(255*alpha),0,255);
                data[v*RIM_WIDTH+u]=(a<<24)|(gray<<16)|(gray<<8)|gray;
            }
        }
        return Bitmap.createBitmap(data,RIM_WIDTH,RIM_HEIGHT,Bitmap.Config.ARGB_8888);
    }
    private static float interpolate(float x,int[] xx,int[] yy){
        for(int i=1;i<xx.length;i++)if(x<=xx[i]){
            float t=(x-xx[i-1])/(xx[i]-xx[i-1]);
            return yy[i-1]+(yy[i]-yy[i-1])*t;
        }return yy[yy.length-1];
    }
    private static int sample(int[] data,int w,int h,float x,float y){
        x=Math.max(0,Math.min(w-1,x));y=Math.max(0,Math.min(h-1,y));
        int x0=(int)x,y0=(int)y,x1=Math.min(w-1,x0+1),y1=Math.min(h-1,y0+1);
        float a=x-x0,b=y-y0;
        int c0=data[y0*w+x0],c1=data[y0*w+x1],c2=data[y1*w+x0],c3=data[y1*w+x1];
        int r=channel(c0,c1,c2,c3,16,a,b),g=channel(c0,c1,c2,c3,8,a,b),bl=channel(c0,c1,c2,c3,0,a,b);
        return 0xff000000|(r<<16)|(g<<8)|bl;
    }
    private static int channel(int c0,int c1,int c2,int c3,int shift,float a,float b){
        float p=((c0>>>shift)&255)*(1-a)+((c1>>>shift)&255)*a;
        float q=((c2>>>shift)&255)*(1-a)+((c3>>>shift)&255)*a;
        return Math.round(p*(1-b)+q*b);
    }
    private static int luma(int c){return (((c>>>16)&255)*54+((c>>>8)&255)*183+(c&255)*19)>>8;}
    private static float smooth(float f){f=Math.max(0,Math.min(1,f));return f*f*(3-2*f);}
    private static int clampInt(int v,int lo,int hi){return Math.max(lo,Math.min(hi,v));}
    private ClothTextureCache(){}
}
