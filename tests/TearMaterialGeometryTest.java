package ar.com.migue.localgguf;

import java.util.Random;

/** Verify bounded, continuous front/back material meshes, exact lip attachment,
 * UVs, reuse of all buffers and the elastic settling independent of aperture. */
public final class TearMaterialGeometryTest {
    static void check(boolean value,String why){if(!value)throw new AssertionError(why);}
    static void near(float a,float b,float tol,String why){check(Math.abs(a-b)<=tol,why+" ("+a+" vs "+b+")");}
    static void scan(TearGeometry g,TearMaterialGeometry.Mesh m,boolean top,boolean outside,float tx,float ty){
        check(m.columns==g.count,"same columns as stable seam");
        check(m.vertices==g.count*m.rows,"vertex count");
        check(m.indices==(g.count-1)*(m.rows-1)*6,"triangle count");
        float[] boundary=top?g.upper:g.lower;
        for(int i=0;i<m.columns;i++){
            float last=boundary[i];
            for(int j=0;j<m.rows;j++){
                int k=(i*m.rows+j)*2;
                float x=m.xy[k],y=m.xy[k+1];
                near(x,g.x[i],.003f,"x attached to tear");
                check(y>=-.003f&&y<=g.height+.003f,"y bounded");
                if(j==0)near(y,boundary[i],.003f,"lip attached");
                if(outside){
                    check(top?y<=last+.003f:y>=last-.003f,"front does not cover revealed background");
                    check(m.uv[k]>=-.003f&&m.uv[k]<=g.width*tx+.003f,"u bounded");
                    check(m.uv[k+1]>=-.003f&&m.uv[k+1]<=g.height*ty+.003f,"v bounded");
                }else{
                    check(y>=g.upper[i]-.003f&&y<=g.lower[i]+.003f,"shadow/section stays in aperture");
                    check(top?y>=last-.003f:y<=last+.003f,"inward direction");
                }
                if(i==0||i==m.columns-1)near(y,boundary[i],.003f,"no floating ends");
                last=y;
            }
        }
        for(int i=0;i<m.indices;i++)check(m.triangles[i]>=0&&m.triangles[i]<m.vertices,"valid indices");
    }
    static void scanRim(TearGeometry g,TearMaterialGeometry.Mesh m,boolean top){
        check(m.rows==7&&m.columns==g.count,"photo rim mesh");
        float sign=top?-1:1;
        float[] boundary=top?g.upper:g.lower;
        float priorU=-1;
        for(int i=0;i<m.columns;i++){
            float edge=boundary[i],previous=(top?0:g.height);
            for(int j=0;j<m.rows;j++){
                int k=(i*m.rows+j)*2;
                float x=m.xy[k],y=m.xy[k+1],u=m.uv[k],v=m.uv[k+1];
                near(x,g.x[i],.003f,"rim attached to seam");
                check(y>=0&&y<=g.height,"rim inside screen");
                check((y-previous)*-sign>=-.003f,"rim crosses edge continuously");
                if(j==3)near(y,edge,.003f,"photo seam in center");
                check(v>=0&&v<=47,"rim atlas UV bounds");
                if(j==0){check(u>=priorU-.003f,"stable atlas travel");priorU=u;}
                if(i==0||i==m.columns-1){
                    near(y,edge,.003f,"rim invisible at endpoints");
                    check(m.texture[k/2]>>>24==0,"zero endpoint opacity");
                }
                previous=y;
            }
        }
    }
    public static void main(String[] args){
        TearGeometry g=new TearGeometry();TearMaterialGeometry material=new TearMaterialGeometry();
        float[] originalBuffer=material.top.cloth.xy;
        Random r=new Random(1500);
        int frames=0;
        long start=System.nanoTime();
        for(int k=0;k<500;k++){
            float w=200+r.nextFloat()*1600,h=280+r.nextFloat()*2100,d=.8f+r.nextFloat()*3.2f;
            float x=w*(.04f+.92f*r.nextFloat()),y=h*r.nextFloat(),tip=h*r.nextFloat();
            g.begin(w,h,x,y,k%2==0?1:-1,d);
            for(int i=1;i<=24;i++){
                float v=i/24f;
                if(g.build(g.extent*v,y+(tip-y)*v,1)<3)continue;
                material.build(g,d,.92f+v*.32f,.55f,.55f,0xff121922);
                for(int side=0;side<2;side++){
                    boolean top=side==0;TearMaterialGeometry.Lip lip=top?material.top:material.bottom;
                    scan(g,lip.cloth,top,true,.55f,.55f);
                    scan(g,lip.shadow,top,false,0,0);
                    scan(g,lip.section,top,false,0,0);
                    scanRim(g,lip.rim,top);
                    check(lip.fiberCount%4==0&&lip.fiberCount<=lip.fiberLines.length,"fiber range");
                    check(lip.fineCount%4==0&&lip.fineCount<=lip.fineLines.length,"fine fiber range");
                    for(int c=0;c<g.count;c++){
                        int a=c*lip.cloth.rows+lip.cloth.rows-1;
                        check((lip.cloth.texture[a]>>>24)==0,"crease fades seamlessly into live interface");
                    }
                }
                check(material.top.cloth.xy==originalBuffer,"same mesh buffer, no reallocation");
                frames++;
            }
            for(int ms=0;ms<=300;ms+=10){
                long elapsed=ms*1_000_000L;float f=TearGeometry.repairFraction(elapsed);
                float tension=TearMaterialGeometry.releaseTension(1.27f,f,elapsed);
                check(tension>=.72f&&tension<=1.36f,"bounded damped elasticity");
                if(ms==300){near(tension,1,0,"neutral material after repair");near(f,0,0,"aperture closed");}
            }
        }
        double ms=(System.nanoTime()-start)/1_000_000d;
        System.out.printf(java.util.Locale.ROOT,"PASS: %,d material frames, clipped shadows/section, fixed attachments, UVs, buffer reuse, smooth fade, 300-ms settling (desktop verification %.0f ms).%n",frames,ms);
    }
}
