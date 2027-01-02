package ar.com.migue.localgguf;

import android.content.SharedPreferences;
import java.io.File;

/** Model identity is persisted separately from native residency. */
final class ModelSelection {
    static File resolve(ModelStore store,SharedPreferences prefs){
        File selected=store.get(prefs.getString("selected",""));
        if(selected!=null)return selected;
        File last=store.get(prefs.getString("last_used_model",""));
        if(last!=null)prefs.edit().putString("selected",last.getName()).apply();
        return last;
    }
    static void markUsed(SharedPreferences prefs,File file){
        prefs.edit().putString("last_used_model",file.getName()).apply();
    }
    static void forget(SharedPreferences prefs,File file){
        if(file.getName().equals(prefs.getString("last_used_model","")))
            prefs.edit().remove("last_used_model").apply();
    }
    private ModelSelection(){}
}
