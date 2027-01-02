package ar.com.migue.localgguf;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.HashMap;

public final class LauncherFeaturesTest {
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    public static void main(String[] args){
        AppSearch.Entry a=new AppSearch.Entry("App A","p.a","One"),
            a2=new AppSearch.Entry("App A Second","p.a","Two"),
            b=new AppSearch.Entry("App B","p.b","One"),
            c=new AppSearch.Entry("App C","p.c","One"),
            d=new AppSearch.Entry("App D","p.d","One");
        List<AppSearch.Entry> all=AppSearch.sorted(Arrays.asList(a,a2,b,c,d));
        Map<String,Long> scores=new HashMap<>();
        check(FrequentApps.top(all,scores,3).isEmpty(),"No invented history");
        scores.put("p.a",8L);scores.put("p.b",20L);scores.put("p.c",2L);scores.put("p.d",9L);scores.put("removed",99L);
        List<AppSearch.Entry> top=FrequentApps.top(all,scores,3);
        check(top.size()==3&&top.get(0).pkg.equals("p.b")&&top.get(1).pkg.equals("p.d")&&top.get(2).pkg.equals("p.a"),"Rank, limit, filter and deduplication");
        for(UiPalette p:UiPalette.ALL){
            for(int[] test:new int[][]{{p.background,p.text},{p.background,p.muted},{p.card,p.cardText},{p.card,p.cardMuted},{p.enter,p.buttonText}}){
                int semi=UiPalette.readableAlpha(test[0],184,test[1]);int alpha=semi>>>24;
                check(alpha>=184&&alpha<=255,"Alpha bounds");
                int dark=UiPalette.blend(test[0],UiPalette.BLACK,(255-alpha)/255.0);
                int light=UiPalette.blend(test[0],UiPalette.WHITE,(255-alpha)/255.0);
                check(UiPalette.contrast(test[1],dark)>=4.5&&UiPalette.contrast(test[1],light)>=4.5,"Palette readable on black and white wallpaper: "+p.id);
            }
        }
        check((UiPalette.readableAlpha(UiPalette.BLACK,184,UiPalette.WHITE)>>>24)==184,"Real translucency when safe");
        System.out.println("PASS: three distinct frequent apps, no fabricated usage, safe translucency across all 17 palettes.");
    }
}
