package ar.com.migue.localgguf;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Text, bounded feed and left-to-right animation regressions. */
public final class TickerTest {
    static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    static TickerText.Line line(String key,String pkg,String title,String body,long time){
        return new TickerText.Line(key,pkg,pkg,title,body,time);
    }
    public static void main(String[] args){
        TickerText.Line a=line("a","Mensajes","Lucía","Hola\n¿Todo bien?",1);
        TickerText.Line b=line("b","Correo","Nuevo correo","",2);
        TickerText.Line c=line("c","Correo","Reunión","Reunión",3);
        TickerText.Line d=line("d","Calendario","","",4);
        check(a.display().equals("Mensajes · Lucía — Hola ¿Todo bien?"),"Readable single-line preview");
        check(TickerText.separator(a,b).equals("|"),"Pipe between distinct applications");
        check(TickerText.separator(b,c).equals("·"),"Distinct notices from the same application");
        check(c.display().equals("Correo · Reunión"),"Do not repeat identical title and text");
        check(d.display().equals("Calendario · Notificación"),"No-preview mode is generic");
        check(TickerText.clean(" x|y\n\r  z\u202e",20).equals("x¦y z"),"Only separators use a real pipe; controls removed");
        String unicode=TickerText.clean("a🙂b",2);
        check(unicode.equals("a🙂…")&&unicode.codePointCount(0,unicode.length())==3,"Do not split surrogate pairs");
        check(TickerText.newest(Arrays.asList(a,b,c,d,a)).get(0).key.equals("d"),"Newest first");
        check(TickerText.newest(Arrays.asList(a,b,c,d,a)).size()==4,"Duplicate keys removed");
        ArrayList<TickerText.Line> many=new ArrayList<>();
        for(int i=0;i<100;i++)many.add(line("n"+i,"a","Title","Body",i));
        List<TickerText.Line> bounded=TickerText.newest(many);
        check(bounded.size()==32&&bounded.get(0).posted==99&&bounded.get(31).posted==68,"Bounded most recent active notices");
        check(TickerText.advance(10,3,100)==13,"Motion increases x (left to right)");
        check(TickerText.advance(98,4,100)==2,"Loop wraps continuously");
        check(TickerText.advance(10,-4,100)==10,"No backward motion from negative delta");
        check(TickerText.period(75,360,24)==180,"Three strips cover viewport for short text");
        check(TickerText.period(660,360,24)==684,"Long texts don't overlap their repeated copy");
        for(int width=1;width<=1400;width+=7)for(int content=1;content<=2000;content+=17){
            int cycle=TickerText.period(content,width,24);
            check(cycle>=content&&2*cycle>=width,"Gapless repeat track, no overlap");
        }
        System.out.println("PASS: notification preview, per-app | separator, recency, bounded feed, positive ticker motion and loop sizing.");
    }
}
