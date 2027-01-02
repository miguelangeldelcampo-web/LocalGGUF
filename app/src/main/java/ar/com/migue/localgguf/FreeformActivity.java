package ar.com.migue.localgguf;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

/** A separate resizable task; Android decides whether native freeform is supported. */
public final class FreeformActivity extends MainActivity {
    private boolean attempted;
    @Override protected boolean isWindow(){return true;}
    @Override protected void onPostResume(){
        super.onPostResume();
        if(attempted)return;attempted=true;
        new Handler(Looper.getMainLooper()).postDelayed(()->{
            if(!isFinishing()&&!isDestroyed()&&!isInMultiWindowMode()){
                WindowMode.fallback(this,currentDraft());finish();
            }
        },450);
    }
}
