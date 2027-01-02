package ar.com.migue.localgguf;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;

/** Pure, deterministic app label matching. No model output can trigger a launch. */
final class AppSearch {
    static final String CHAT_PREFIX="/chat ";
    static final class Entry {
        final String label, pkg, cls, key, normalized;
        Entry(String label,String pkg,String cls) {
            this.label=label; this.pkg=pkg; this.cls=cls;
            key=pkg+"/"+cls; normalized=normalize(label);
        }
    }
    static String normalize(String s) {
        if(s==null) return "";
        return Normalizer.normalize(s,Normalizer.Form.NFD)
                .replaceAll("\\p{M}+","").trim().toLowerCase(Locale.ROOT).replaceAll("\\s+"," ");
    }
    static boolean forceChat(String value) {
        return value!=null && value.trim().toLowerCase(Locale.ROOT).startsWith(CHAT_PREFIX);
    }
    static String chatText(String value) {
        String clean=value==null?"":value.trim();
        return forceChat(clean)?clean.substring(CHAT_PREFIX.length()).trim():clean;
    }
    static List<Entry> sorted(List<Entry> entries) {
        LinkedHashMap<String,Entry> unique=new LinkedHashMap<>();
        for(Entry e:entries) if(!e.normalized.isEmpty()) unique.put(e.key,e);
        ArrayList<Entry> result=new ArrayList<>(unique.values());
        result.sort(Comparator.comparing((Entry e)->e.normalized).thenComparing(e->e.key));
        return Collections.unmodifiableList(result);
    }
    static List<Entry> match(List<Entry> entries,String raw) {
        String q=normalize(raw);
        if(q.isEmpty()||forceChat(raw)||raw.contains("\n")||raw.contains("\r")||q.length()>120) return Collections.emptyList();
        ArrayList<Entry> exact=new ArrayList<>(), prefix=new ArrayList<>();
        for(Entry e:entries) {
            if(e.normalized.equals(q)) exact.add(e);
            else if(e.normalized.startsWith(q)) prefix.add(e);
        }
        exact.addAll(prefix);
        return exact;
    }
    /** Exact label beats a prefix. Ambiguous matches must be selected explicitly. */
    static Entry target(List<Entry> matches,String raw,String selectedKey) {
        String q=normalize(raw);
        Entry exact=null; int count=0;
        for(Entry e:matches) {
            if(e.key.equals(selectedKey)) return e;
            if(e.normalized.equals(q)){exact=e; count++;}
        }
        if(count==1) return exact;
        if(count>1) return null;
        return matches.size()==1 && q.codePointCount(0,q.length())>=2?matches.get(0):null;
    }
    static String display(Entry e,List<Entry> matches) {
        int duplicates=0;
        for(Entry x:matches) if(x.normalized.equals(e.normalized)) duplicates++;
        return duplicates>1?e.label+" · "+e.pkg:e.label;
    }
    private AppSearch(){}
}
