package ar.com.migue.localgguf;

import java.util.Random;

/** Model-level verification of gesture geometry, area, continuity and repair timing. */
public final class TearGeometryTest {
    static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    static void near(float actual,float expected,float tolerance,String reason){
        check(Math.abs(actual-expected)<=tolerance,reason+": "+actual+" != "+expected);
    }
    static void shape(TearGeometry g,float length,float y,float opening){
        int n=g.build(length,y,opening);
        if(length<=0||opening<=0){check(n==0,"empty opening");return;}
        check(n>=3&&n<=TearGeometry.CAPACITY,"bounded vertex count");
        near(g.x[0],g.originX,.002f,"starts exactly at touch x");
        near(g.upper[0],g.originY,.002f,"starts exactly at touch y");
        near(g.lower[0],g.originY,.002f,"closed original point");
        near(g.x[n-1],g.originX+g.direction*length,.003f,"tip follows x");
        near(g.upper[n-1],y,.003f,"tip follows y");
        near(g.lower[n-1],y,.003f,"tip closed");
        float measured=0;
        for(int i=0;i<n;i++){
            check(g.x[i]>=-.003f&&g.x[i]<=g.width+.003f,"horizontal bounds");
            check(g.upper[i]>=0&&g.lower[i]<=g.height&&g.upper[i]<=g.lower[i],"ordered bounded edges");
            if(i>0){
                check((g.x[i]-g.x[i-1])*g.direction>=-.001f,"monotone knots; no self intersection");
                measured+=Math.abs(g.x[i]-g.x[i-1])*.5f*(g.lower[i]-g.upper[i]+g.lower[i-1]-g.upper[i-1]);
            }
        }
        near(measured,g.area,Math.max(.002f,g.area*.0001f),"polygon area matches");
        check(g.area>=0&&g.area<=g.height*length+.02f,"physical area bounds");
        near(g.area,g.targetArea,Math.max(.08f,g.targetArea*.018f),"area tracks progressive depth and length [length="+length+", extent="+g.extent+", ramp="+g.startRamp+", count="+n+", viewport="+g.width+"x"+g.height+"]");
    }
    public static void main(String[] args){
        TearGeometry g=new TearGeometry();
        Random r=new Random(1400);
        int tested=0;
        for(int k=0;k<1000;k++){
            float w=150+r.nextFloat()*1500,h=180+r.nextFloat()*2100;
            float x=w*(.03f+.94f*r.nextFloat()),y=h*r.nextFloat();
            int direction=k%2==0?1:-1;
            g.begin(w,h,x,y,direction,1+r.nextFloat()*3);
            float previous=0,previousGap=0;
            for(int step=1;step<=35;step++){
                float length=g.extent*step/35f;
                float tipY=y; // monotonic area with horizontal drag at a fixed y.
                shape(g,length,tipY,1);
                check(g.area+Math.max(.10f,previous*.002f)>=previous,"monotonic area");
                float meanGap=g.area/length;
                check(meanGap+Math.max(.025f,previousGap*.002f)>=previousGap,"opening widens with fingertip travel");
                previousGap=meanGap;
                previous=g.area;
                float area=g.area,upper=g.upper[Math.min(1,g.count-1)];
                shape(g,length,tipY,1);
                near(g.area,area,0,"deterministic area");
                near(g.upper[Math.min(1,g.count-1)],upper,0,"unchanged roughness");
                tested++;
            }
            // Exact tip follows slight diagonal deviation, still clipped within screen.
            float tipY=h*r.nextFloat();
            shape(g,g.extent*.78f,tipY,1);
            near(g.lengthFor(x+direction*g.extent*2),g.extent,.002f,"edge clamp");
            near(g.lengthFor(x-direction*20),0,.002f,"reverse to origin");
            // Animated closure is strictly finite and returns to exactly zero.
            float initial=g.extent*.78f,from=tipY,last=Float.MAX_VALUE;
            for(int ms=0;ms<=650;ms+=10){
                float f=TearGeometry.repairFraction(ms*1_000_000L);
                if(f>0){float healing=(float)Math.sqrt(f);shape(g,initial*healing,y+(from-y)*healing,healing);
                    check(g.area<=last+.15f,"repair area decreases");
                    last=g.area;
                }else check(g.build(0,y,0)==0,"fully repaired");
            }
        }
        near(TearGeometry.repairFraction(0),1,0,"repair begins immediately");
        check(TearGeometry.repairFraction(325_000_000)>0,"repair in progress");
        check(TearGeometry.repairFraction(649_000_000)>0,"not before 650ms");
        near(TearGeometry.repairFraction(650_000_000),0,0,"terminates at exactly 650ms");
        near(TearGeometry.repairFraction(800_000_000),0,0,"no reopening");
        // Stable mirrored geometry, deliberately identical in left/right directions.
        TearGeometry left=new TearGeometry(),right=new TearGeometry();
        left.begin(360,700,30,290,1,1);right.begin(360,700,330,290,-1,1);
        left.build(260,313,1);right.build(260,313,1);
        check(left.count==right.count,"mirrored samples");
        for(int i=0;i<left.count;i++){
            near(left.x[i]+right.x[i],360,.001f,"mirrored x");
            near(left.upper[i],right.upper[i],.001f,"mirrored upper");
            near(left.lower[i],right.lower[i],.001f,"mirrored lower");
        }
        // A realistic portrait gesture: the material must form wide, smooth
        // undulations, not a smooth ellipse nor high-frequency serrations.
        TearGeometry wave=new TearGeometry();
        wave.begin(1080,1920,120,950,1,3);
        float early=0,late=0;
        int topBends=0,bottomBends=0;
        for(int pct=20;pct<=100;pct+=20){
            float length=wave.extent*pct/100f;
            shape(wave,length,950,1);
            float mean=wave.area/length;
            if(pct==20)early=mean;
            if(pct==100)late=mean;
        }
        check(late>early*5.0f,"late aperture visibly wider than early aperture");
        float quarter=wave.depthFor(wave.extent*.25f),half=wave.depthFor(wave.extent*.5f),three=wave.depthFor(wave.extent*.75f);
        check(three-half>half-quarter,"nonuniform accelerating opening");
        // Count sign changes in smoothed edge slopes over the middle 70%.
        // Multiple broad lobes distinguish the new seam from a simple oval.
        float lastTop=0,lastBottom=0;
        int stride=Math.max(2,wave.count/35);
        for(int i=wave.count/7+stride;i<wave.count*6/7;i+=stride){
            float a=wave.upper[i]-wave.upper[i-stride],b=wave.lower[i]-wave.lower[i-stride];
            if(lastTop*a<0)topBends++;
            if(lastBottom*b<0)bottomBends++;
            lastTop=a;lastBottom=b;
        }
        check(topBends>=2&&bottomBends>=2,"both lips contain multiple broad organic waves");
        System.out.println("PASS: "+tested+" drag states, matching finger and initial point, bounds, proportional/monotonic area, stable sinusoidal edges, growing mean opening, mirrored directions and 650-ms automatic repair.");
    }
}
