package ar.com.migue.localgguf;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** One asynchronous bitmap decode per selected image, shared across layout rebuilds.
 * Never invoked from a swipe or a drawing callback. Main-thread state only. */
final class TearImageCache {
    private static final ExecutorService DECODER=Executors.newSingleThreadExecutor(task->{
        Thread t=new Thread(task,"LocalGGUF-tear-image");t.setDaemon(true);return t;
    });
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final ArrayList<Consumer<Bitmap>> waiting=new ArrayList<>();
    private static Bitmap bitmap;
    private static boolean loaded,loading;
    private static int revision,sourceRevision=-1;

    static void request(Context context,Consumer<Bitmap> callback){
        if(sourceRevision!=TearBackdrop.revision())invalidate();
        if(loaded){callback.accept(bitmap);return;}
        waiting.add(callback);
        if(loading)return;
        loading=true;
        int token=revision;
        Context app=context.getApplicationContext();
        DECODER.execute(()->{
            Bitmap decoded=null;
            try{if(TearBackdrop.customized(app))decoded=TearBackdrop.load(app);}
            catch(RuntimeException|OutOfMemoryError ex){Log.w("LocalGGUF","No se pudo preparar imagen del rasgado",ex);}
            final Bitmap result=decoded;
            MAIN.post(()->{
                if(token!=revision)return;
                bitmap=result;loaded=true;loading=false;
                ArrayList<Consumer<Bitmap>> listeners=new ArrayList<>(waiting);
                waiting.clear();
                for(Consumer<Bitmap> listener:listeners)listener.accept(result);
            });
        });
    }
    static void invalidate(){
        revision++;sourceRevision=TearBackdrop.revision();loaded=loading=false;bitmap=null;waiting.clear();
        // Do not recycle an image potentially referenced by Android's RenderThread.
    }
    private TearImageCache(){}
}
