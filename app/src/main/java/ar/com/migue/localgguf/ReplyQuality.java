package ar.com.migue.localgguf;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

/** Detect obviously unrelated greetings, not factual correctness. */
final class ReplyQuality {
    static boolean genericGreeting(String answer) {
        String a=PromptContext.normalized(answer);
        if(a.equals("hola") || a.matches("(hola|buen dia|buenos dias|buenas tardes|buenas noches|hello|hi|que onda)( [\\p{L}]+)?")) return true;
        return a.matches("(hola( [\\p{L}]+)? |buenos dias |buenas tardes |buenas noches )?(como estas|como andas|como va|como puedo ayudarte|en que puedo ayudarte|en que te puedo ayudar|en que puedo ayudar|como te puedo ayudar|que tal)( hoy)?");
    }
    static boolean badGreeting(String question,String answer) {
        return !PromptContext.social(question) && !PromptContext.asksOwnName(question) && genericGreeting(answer);
    }
    static boolean shouldRetry(String question,String previousQuestion,String previousAnswer,String answer) {
        if (badGreeting(question,answer)) return true;
        String current=PromptContext.normalized(answer), prior=PromptContext.normalized(previousAnswer);
        String q=PromptContext.normalized(question);
        return current.length()>=20 && current.equals(prior)
                && !q.equals(PromptContext.normalized(previousQuestion)) && !PromptContext.social(question)
                && !PromptContext.followup(question) && !PromptContext.containsWord(q,"repite|repeti|repetir|otra vez|lo mismo");
    }
    static String prior(byte[][] contents,int offset) {
        int i=contents.length+offset;
        return i>=0 && i<contents.length ? new String(contents[i],StandardCharsets.UTF_8) : "";
    }
    static FloatingSession.Prepared prepared(String[] roles,byte[][] contents,int mode) {
        int last=roles.length-1;
        ArrayList<String> r=new ArrayList<>();
        ArrayList<byte[]> c=new ArrayList<>();
        if(mode!=2) {
            for(int i=0;i+1<last;i+=2) {
                String q=new String(contents[i],StandardCharsets.UTF_8);
                String a=new String(contents[i+1],StandardCharsets.UTF_8);
                if(badGreeting(q,a)) continue;
                r.add(roles[i]); c.add(contents[i]); r.add(roles[i+1]); c.add(contents[i+1]);
            }
        }
        r.add(roles[last]); c.add(contents[last]);
        return new FloatingSession.Prepared(r.toArray(new String[0]),c.toArray(new byte[0][]));
    }
    private ReplyQuality() {}
}
