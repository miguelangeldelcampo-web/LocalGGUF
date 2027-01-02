package ar.com.migue.localgguf;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Hidden identity is package-wide; hiding never uninstalls or alters Android's app. */
final class AppVisibility {
    static List<AppSearch.Entry> filter(List<AppSearch.Entry> all,Set<String> hidden,boolean showHidden){
        ArrayList<AppSearch.Entry> result=new ArrayList<>();
        Set<String> seen=new LinkedHashSet<>();
        for(AppSearch.Entry e:all)
            if(hidden.contains(e.pkg)==showHidden&&(!showHidden||seen.add(e.pkg)))result.add(e);
        return result;
    }
    private AppVisibility(){}
}
