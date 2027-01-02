package ar.com.migue.localgguf;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Collections;
import java.util.Set;

public class AppMenuTest {
    static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    public static void main(String[] args){
        ArrayList<AppSearch.Entry> all=new ArrayList<>();
        HashMap<String,Long> scores=new HashMap<>();
        for(int i=0;i<15;i++){
            String pkg="app."+i;all.add(new AppSearch.Entry("App "+i,pkg,"Main"));scores.put(pkg,(long)i+1);
        }
        all.add(new AppSearch.Entry("App 14 bis","app.14","Extra"));
        Set<String> hidden=new HashSet<>(Arrays.asList("app.14","app.6"));
        List<AppSearch.Entry> visible=AppVisibility.filter(all,hidden,false);
        check(visible.size()==12+1,"both activities of hidden package removed");
        List<AppSearch.Entry> restored=AppVisibility.filter(all,hidden,true);
        check(restored.size()==2,"hidden list package deduplication");
        check(AppSearch.match(visible,"App 14").isEmpty(),"hidden not in autocomplete");
        List<AppSearch.Entry> ranked=FrequentApps.top(visible,scores,10);
        check(ranked.size()==10&&ranked.get(0).pkg.equals("app.13")&&ranked.get(1).pkg.equals("app.12")&&ranked.get(2).pkg.equals("app.11"),"top ten usage, first three ranked");
        check(ranked.stream().noneMatch(x->hidden.contains(x.pkg)),"hidden not in frequent");
        hidden.remove("app.14");check(AppVisibility.filter(all,hidden,false).size()==15,"restoring brings package activities back");
        Random r=new Random(1800);
        for(int i=0;i<10000;i++){
            int w=100+r.nextInt(1600),h=100+r.nextInt(2400),l=r.nextInt(100),t=r.nextInt(100);
            int ax=l+r.nextInt(w),ay=t+r.nextInt(h);
            float density=.75f+r.nextFloat()*3f;
            AppMenuGeometry.Placement p=AppMenuGeometry.place(l,t,l+w,t+h,ax,ay,Math.min(48,h),1+r.nextInt(80),density);
            check(p.x>=l&&p.y>=t&&p.x+p.w<=l+w&&p.y+p.h<=t+h,"floating panel within viewport");
            check(p.w>0&&p.h>0&&p.w<=Math.round(w*.88f)&&p.h<=Math.round(h*.66f),"not full screen");
        }
        AppMenuGeometry.Placement phone=AppMenuGeometry.place(0,0,360,740,14,660,48,40,1);
        check(phone.above&&phone.y+phone.h<660&&phone.w<360,"anchored above button");
        check(AppMenuGeometry.itemWidth(336,2)*3+12==336,"exactly three frequent cells initially visible");
        int[] constant=new int[30*40];Arrays.fill(constant,0xff343434);GlassBlur.blurPixels(constant,30,40);
        for(int c:constant)check(c==0xff343434,"constant blur preserved");
        int[] split=new int[80*50];for(int y=0;y<50;y++)for(int x=0;x<80;x++)split[y*80+x]=x<40?0xff000000:0xffffffff;
        GlassBlur.blurPixels(split,80,50);
        check(split[25*80+39]>0xff000000&&split[25*80+39]<0xffffffff,"blur softens abrupt edge");
        check(split[25*80+3]==0xff000000&&split[25*80+77]==0xffffffff,"blur is local");
        System.out.println("PASS: hidden package filtering, autocomplete, ranking 10, restore, bounded anchored popup, 3 visible chips, local glass blur.");
    }
}
