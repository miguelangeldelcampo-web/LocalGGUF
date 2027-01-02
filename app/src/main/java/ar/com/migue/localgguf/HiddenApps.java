package ar.com.migue.localgguf;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** Separate settings file, shared across launcher, assistant and freeform windows. */
final class HiddenApps {
    static final String KEY="packages";
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("localgguf_hidden_apps",Context.MODE_PRIVATE);}
    static Set<String> packages(Context c){return new HashSet<>(prefs(c).getStringSet(KEY,Collections.emptySet()));}
    static synchronized boolean set(Context c,String pkg,boolean hidden){
        Set<String> copy=packages(c);
        boolean changed=hidden?copy.add(pkg):copy.remove(pkg);
        if(changed)prefs(c).edit().putStringSet(KEY,copy).apply();
        return changed;
    }
    private HiddenApps(){}
}
