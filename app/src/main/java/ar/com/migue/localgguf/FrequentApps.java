package ar.com.migue.localgguf;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Top entries from positive usage scores, deduplicated by app package. */
final class FrequentApps {
    static List<AppSearch.Entry> top(List<AppSearch.Entry> apps,Map<String,Long> score,int limit) {
        LinkedHashMap<String,AppSearch.Entry> unique=new LinkedHashMap<>();
        for(AppSearch.Entry app:apps) if(score.getOrDefault(app.pkg,0L)>0)unique.putIfAbsent(app.pkg,app);
        ArrayList<AppSearch.Entry> result=new ArrayList<>(unique.values());
        result.sort(Comparator.<AppSearch.Entry>comparingLong(a->score.getOrDefault(a.pkg,0L)).reversed()
                .thenComparing(a->a.normalized).thenComparing(a->a.key));
        return new ArrayList<>(result.subList(0,Math.min(Math.max(0,limit),result.size())));
    }
    private FrequentApps(){}
}
