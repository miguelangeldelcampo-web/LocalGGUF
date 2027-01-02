package ar.com.migue.localgguf;

/** Photographic textile meshes. No per-frame allocations or random texture jumps. */
final class TearMaterialGeometry {
    static final int MAX_COLUMNS=TearGeometry.CAPACITY;
    private static final float[] CLOTH_POS={0f,.12f,.30f,.52f,.76f,1f};
    private static final float[] CLOTH_SOURCE={0f,.07f,.22f,.47f,.76f,1f};
    private static final float[] CLOTH_SHADE={.40f,.75f,1f,.78f,.87f,1f};
    private static final int[] CLOTH_ALPHA={250,245,223,177,94,0};
    private static final float[] SHADOW_POS={0f,.09f,.24f,.47f,.73f,1f};
    private static final float[] SHADOW_ALPHA={1f,.91f,.69f,.33f,.10f,0f};
    private static final float[] SECTION_POS={0f,.25f,.7f,1f};
    private static final float[] RIM_POS={-1f,-.65f,-.25f,0f,.32f,.68f,1f};
    // Atlas row mapping: edge landmark is at 66% of the rectified photo strip.
    private static final float[] RIM_UV={0f,.23f,.46f,.66f,.77f,.89f,1f};
    static final class Mesh {
        final int rows;
        final float[] xy,uv;
        final int[] texture,lighting,fallback;
        final short[] triangles;
        int columns,vertices,indices;
        Mesh(int rows){
            this.rows=rows;
            xy=new float[MAX_COLUMNS*rows*2];uv=new float[xy.length];
            texture=new int[MAX_COLUMNS*rows];lighting=new int[texture.length];fallback=new int[texture.length];
            triangles=new short[(MAX_COLUMNS-1)*(rows-1)*6];
            int a=0;
            for(int i=0;i<MAX_COLUMNS-1;i++)for(int j=0;j<rows-1;j++){
                short p=(short)(i*rows+j),q=(short)((i+1)*rows+j);
                triangles[a++]=p;triangles[a++]=q;triangles[a++]=(short)(p+1);
                triangles[a++]=(short)(p+1);triangles[a++]=q;triangles[a++]=(short)(q+1);
            }
        }
        void begin(int n){columns=n;vertices=n*rows;indices=Math.max(0,(n-1)*(rows-1)*6);}
        void set(int col,int row,float x,float y,float sx,float sy,int tex,int light,int base){
            int k=col*rows+row;
            xy[k*2]=x;xy[k*2+1]=y;uv[k*2]=sx;uv[k*2+1]=sy;
            texture[k]=tex;lighting[k]=light;fallback[k]=base;
        }
    }
    static final class Lip {
        final Mesh cloth=new Mesh(CLOTH_POS.length),shadow=new Mesh(SHADOW_POS.length),
                section=new Mesh(SECTION_POS.length),rim=new Mesh(RIM_POS.length);
        final float[] fiberLines=new float[MAX_COLUMNS*16],fineLines=new float[MAX_COLUMNS*12];
        int fiberCount,fineCount;
        float colorStrength;
    }
    final Lip top=new Lip(),bottom=new Lip();
    void build(TearGeometry seam,float density,float tension,float texScaleX,float texScaleY,int surfaceColor){
        buildLip(top,seam,true,density,tension,texScaleX,texScaleY);
        buildLip(bottom,seam,false,density,tension,texScaleX,texScaleY);
    }
    private void buildLip(Lip lip,TearGeometry g,boolean upper,float d,float tension,float tx,float ty){
        int n=g.count;float h=g.height;
        float[] edge=upper?g.upper:g.lower;float sign=upper?-1:1;
        lip.cloth.begin(n);lip.shadow.begin(n);lip.section.begin(n);lip.rim.begin(n);
        lip.fiberCount=lip.fineCount=0;lip.colorStrength=0;
        for(int i=0;i<n;i++){
            float x=g.x[i],e=edge[i],center=g.center(i),gap=Math.abs(e-center);
            float mouth=Math.max(0,g.lower[i]-g.upper[i]);
            float force=clamp(mouth/(13*d),0,1);
            float prev=edge[Math.max(0,i-1)],next=edge[Math.min(n-1,i+1)];
            float dx=g.x[Math.min(n-1,i+1)]-g.x[Math.max(0,i-1)],dy=next-prev;
            float slope=dy/(float)Math.sqrt(Math.max(1,dx*dx+dy*dy));
            float facing=clamp(.90f+sign*.14f*slope+(dx<0?-.025f:.025f),.66f,1f);
            float grain=.78f+.22f*hash(i*71+(upper?11:39));
            float stableFold=.67f+.33f*smoothHash(i,12,upper?7:23);
            // Wide, soft matte collar instead of a thin shiny repeated outline.
            float band=Math.min(43*d,(gap*.35f+16*d*force)*tension*stableFold);
            float anchor=clamp(e+sign*band,0,h);band=Math.abs(anchor-e);
            float strength=force*clamp(band/(3*d),0,1);
            lip.colorStrength=Math.max(lip.colorStrength,strength);
            for(int r=0;r<CLOTH_POS.length;r++){
                float y=e+(anchor-e)*CLOTH_POS[r],source=center+(anchor-center)*CLOTH_SOURCE[r];
                float light=CLOTH_SHADE[r]*(.88f+.12f*facing);
                if(!upper)light*=.88f;
                int a=Math.round(CLOTH_ALPHA[r]*strength),gray=Math.round(light*255);
                int tex=argb(a,gray,gray,gray);
                // Fallback is charcoal cloth, never a metal/chrome lip.
                int v=Math.round(23*light+5*smoothHash(i,7,upper?4:44));
                int base=argb(a,v,v,v);
                lip.cloth.set(i,r,x,y,x*tx,clamp(source,0,h)*ty,tex,base,base);
            }
            // The lifted upper lip casts a very deep undercut, like the
            // reference. The lower lip receives a softer local occlusion.
            float shadowWidth=Math.min(mouth*(upper?.64f:.34f),Math.min((upper?46:24)*d,
                    (gap*(upper?.83f:.40f)+5*d*force)*tension));
            float shadowPower=(upper?.97f:.69f)*force*(.94f+.06f*facing);
            for(int r=0;r<SHADOW_POS.length;r++){
                float y=clamp(e-sign*shadowWidth*SHADOW_POS[r],g.upper[i],g.lower[i]);
                int a=Math.round(255*shadowPower*SHADOW_ALPHA[r]);
                int c=argb(a,0,0,0);
                lip.shadow.set(i,r,x,y,0,0,c,c,c);
            }
            float thickness=Math.min(mouth*.11f,Math.min(3.4f*d,(.4f*d+gap*.035f)*force*grain));
            for(int r=0;r<SECTION_POS.length;r++){
                float y=clamp(e-sign*thickness*SECTION_POS[r],g.upper[i],g.lower[i]);
                int v=r==1?34:r==0?18:4;
                int c=argb(Math.round(170*force*(1-SECTION_POS[r])),v,v,v);
                lip.section.set(i,r,x,y,0,0,c,c,c);
            }
            // Rectified photographic fibers span the lip itself. U is stable
            // distance along the tear, V crosses the real photo's dark edge.
            float outer=Math.min(band,Math.min(7.8f*d,(2.2f*d+gap*.07f)*force*grain));
            float inner=Math.min(mouth*.19f,Math.min(5.5f*d,(1.1f*d+gap*.06f)*force));
            float u=Math.abs(x-g.originX)/d*1.75f+(upper?18:71);
            for(int r=0;r<RIM_POS.length;r++){
                float p=RIM_POS[r],y=clamp(e-sign*(p<0?outer:inner)*p,0,h);
                int a=Math.round(255*strength);
                int shade=Math.round((upper?.94f:.90f)*255*(.93f+.07f*facing));
                int tex=argb(a,shade,shade,shade);
                float fade=r==0||r==RIM_POS.length-1?0:r==1?.54f:r==5?.46f:1f;
                int v=r==2?45:r==3?25:r==4?11:20;
                int matte=argb(Math.round(200*strength*fade),v,v,v);
                lip.rim.set(i,r,x,y,u,RIM_UV[r]*47f,tex,matte,matte);
            }
            // Tiny stable black/gray hairs resolve the torn cloth silhouette
            // at different scales. No straight bright continuous line.
            if(i>0&&i<n-1&&mouth>1.8f*d&&force>.08f){
                int hairs=1+(hash(i*93+(upper?17:67))>.42f?1:0);
                for(int a=0;a<hairs;a++){
                    int seed=i*71+a*17+(upper?733:337);
                    float len=Math.min(mouth*.13f,(.5f+3.9f*hash(seed))*d*force);
                    float ang=(hash(seed+19)-.52f)*len*1.55f;
                    float y0=e+sign*thickness*.20f;
                    float y1=clamp(y0-sign*len,g.upper[i],g.lower[i]);
                    float x1=clamp(x+ang,0,g.width);
                    lip.fiberLines[lip.fiberCount++]=x;lip.fiberLines[lip.fiberCount++]=y0;
                    lip.fiberLines[lip.fiberCount++]=x1;lip.fiberLines[lip.fiberCount++]=y1;
                    if(hash(seed+53)>.76f){
                        lip.fineLines[lip.fineCount++]=clamp(x+sign*d*.15f,0,g.width);lip.fineLines[lip.fineCount++]=y0;
                        lip.fineLines[lip.fineCount++]=clamp(x1+sign*d*.3f,0,g.width);
                        lip.fineLines[lip.fineCount++]=clamp(y1-sign*d*.4f,g.upper[i],g.lower[i]);
                    }
                }
            }
        }
    }
    static float releaseTension(float initial,float fraction,long elapsedNanos){
        float t=clamp(elapsedNanos/(float)TearGeometry.REPAIR_NANOS,0,1);
        return clamp(1+(initial-1)*fraction+.12f*(float)Math.sin(t*Math.PI*3)*fraction,.72f,1.36f);
    }
    static int scaleAlpha(int c,float v){return (c&0xffffff)|(Math.round(((c>>>24)&255)*clamp(v,0,1))<<24);}
    private static int argb(int a,int r,int g,int b){return (a<<24)|(r<<16)|(g<<8)|b;}
    private static float smoothHash(int i,int span,int seed){int n=i/span;float f=(i%span)/(float)span;f=f*f*(3-2*f);float a=hash(n*61+seed);return a+(hash((n+1)*61+seed)-a)*f;}
    private static float hash(int v){v^=v>>>16;v*=0x7feb352d;v^=v>>>15;v*=0x846ca68b;v^=v>>>16;return (v&0xffff)/65535f;}
    private static float clamp(float x,float lo,float hi){return Math.max(lo,Math.min(hi,x));}
}
