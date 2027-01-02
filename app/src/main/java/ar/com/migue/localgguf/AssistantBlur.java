package ar.com.migue.localgguf;

import android.os.Build;
import android.view.Window;
import android.view.WindowManager;
import java.util.function.Consumer;

/** Public cross-window compositor blur, with a dimmed translucent fallback on Android 8–11
 * and devices/states where Android 12+ disables blur. No screen recording/overlay permission. */
final class AssistantBlur {
    private final Window window;
    private final WindowManager manager;
    private final int radius;
    private final Consumer<Boolean> listener=this::apply;
    private boolean observing;
    AssistantBlur(Window window,WindowManager manager,float density){
        this.window=window;this.manager=manager;radius=Math.max(1,Math.min(60,Math.round(22*density)));
    }
    void start(){
        if(Build.VERSION.SDK_INT>=31){
            try{
                if(!observing){manager.addCrossWindowBlurEnabledListener(listener);observing=true;}
                apply(manager.isCrossWindowBlurEnabled());return;
            }catch(RuntimeException e){android.util.Log.w("LocalGGUF","Desenfoque no disponible",e);}
        }
        apply(false);
    }
    void stop(){
        if(Build.VERSION.SDK_INT>=31&&observing){
            try{manager.removeCrossWindowBlurEnabledListener(listener);}
            catch(RuntimeException e){android.util.Log.w("LocalGGUF","No se pudo quitar listener blur",e);}
        }
        observing=false;
    }
    private void apply(boolean available){
        // Only system-supported devices have cross-window blur.
        boolean enabled=Build.VERSION.SDK_INT>=31&&available;
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        if(enabled)window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
        else window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
        WindowManager.LayoutParams lp=window.getAttributes();
        lp.dimAmount=enabled?.08f:.18f;
        if(Build.VERSION.SDK_INT>=31)lp.setBlurBehindRadius(enabled?radius:0);
        window.setAttributes(lp);
    }
}
