package ar.com.migue.localgguf;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Bounded, plain text notification presentation. No Android or model dependency. */
final class TickerText {
    static final int LIMIT=32;
    static final class Line {
        final String key,pkg,app,title,body;
        final long posted;
        Line(String key,String pkg,String app,String title,String body,long posted){
            this.key=key;this.pkg=pkg;this.posted=posted;
            this.app=clean(app,48);this.title=clean(title,80);this.body=clean(body,130);
        }
        String display(){
            String label=app.isEmpty()?pkg:app;
            if(title.isEmpty()&&body.isEmpty())return label+" · Notificación";
            if(title.isEmpty())return label+" · "+body;
            if(body.isEmpty()||title.equalsIgnoreCase(body))return label+" · "+title;
            return label+" · "+title+" — "+body;
        }
    }
    static String clean(CharSequence value,int max){
        if(value==null||max<=0)return "";
        StringBuilder out=new StringBuilder();
        boolean space=false,cut=false;
        int count=0;
        for(int i=0;i<value.length();){
            int cp=Character.codePointAt(value,i);i+=Character.charCount(cp);
            if(Character.isWhitespace(cp)||Character.isSpaceChar(cp)||Character.isISOControl(cp)){
                if(count>0)space=true;
                continue;
            }
            // Prevent direction-control characters from obscuring the app label or separator.
            if((cp>=0x202a&&cp<=0x202e)||(cp>=0x2066&&cp<=0x2069)||cp==0x200e||cp==0x200f)continue;
            if(space&&count>0){if(count>=max){cut=true;break;}out.append(' ');count++;space=false;}
            if(count>=max){cut=true;break;}
            out.appendCodePoint(cp=='|'?0x00a6:cp);count++;
        }
        String text=out.toString().trim();
        return cut?text+"…":text;
    }
    static String separator(Line left,Line right){
        return left.pkg.equals(right.pkg)?"·":"|";
    }
    static List<Line> newest(List<Line> source){
        ArrayList<Line> sorted=new ArrayList<>(source);
        sorted.sort(Comparator.comparingLong((Line l)->l.posted).reversed().thenComparing(l->l.key));
        Set<String> seen=new HashSet<>();ArrayList<Line> result=new ArrayList<>();
        for(Line line:sorted){
            if(seen.add(line.key))result.add(line);
            if(result.size()>=LIMIT)break;
        }
        return Collections.unmodifiableList(result);
    }
    static int period(int content,int viewport,int gap){
        return Math.max(1,Math.max(Math.max(0,content)+Math.max(0,gap),(Math.max(0,viewport)+1)/2));
    }
    static double advance(double phase,double distance,int period){
        if(period<=0)return 0;
        double value=(phase+Math.max(0,distance))%period;
        return value<0?value+period:value;
    }
    private TickerText(){}
}
