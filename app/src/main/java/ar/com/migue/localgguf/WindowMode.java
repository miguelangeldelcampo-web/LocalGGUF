package ar.com.migue.localgguf;

import android.app.Activity;
import android.app.ActivityOptions;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.util.DisplayMetrics;

/** Public Android window bounds API; local chat has its own translucent fallback. */
final class WindowMode {
    static final String DRAFT="ar.com.migue.localgguf.DRAFT";
    static boolean supported(Activity from){
        return from.getPackageManager().hasSystemFeature(PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT);
    }
    static ActivityOptions options(Activity from){
        DisplayMetrics m=new DisplayMetrics();from.getWindowManager().getDefaultDisplay().getRealMetrics(m);
        int width=Math.round(m.widthPixels*.88f),height=Math.round(m.heightPixels*.72f);
        Rect bounds=new Rect((m.widthPixels-width)/2,(m.heightPixels-height)/2,
                (m.widthPixels+width)/2,(m.heightPixels+height)/2);
        return ActivityOptions.makeBasic().setLaunchBounds(bounds);
    }
    static void open(Activity from){open(from,"");}
    static void open(Activity from,String draft){
        if(supported(from)){
            try{
                Intent i=new Intent(from,FreeformActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
                i.putExtra(DRAFT,draft);
                from.startActivity(i,options(from).toBundle());return;
            }catch(RuntimeException ex){android.util.Log.w("LocalGGUF","Freeform nativo no disponible",ex);}
        }
        fallback(from,draft);
    }
    static void fallback(Activity from,String draft){
        from.startActivity(new Intent(from,FloatingChatActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra(DRAFT,draft));
    }
    private WindowMode(){}
}
