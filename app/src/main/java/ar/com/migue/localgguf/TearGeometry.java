package ar.com.migue.localgguf;

/**
 * Allocation-free geometric model of a horizontal rip. Coordinate knots and
 * roughness are fixed for the whole gesture; only the tip and opening evolve.
 * Both lips meet precisely at the original touch and at the moving fingertip.
 */
final class TearGeometry {
    static final long REPAIR_NANOS=650_000_000L;
    static final int CAPACITY=196;
    private static final float COVERAGE=.59f;
    private static final float TAU=(float)(Math.PI*2);
    final float[] x=new float[CAPACITY], upper=new float[CAPACITY], lower=new float[CAPACITY];
    private final float[] knots=new float[CAPACITY], roughTop=new float[CAPACITY],
            roughBottom=new float[CAPACITY], roughSeam=new float[CAPACITY];
    private final float[] centers=new float[CAPACITY], topGaps=new float[CAPACITY], bottomGaps=new float[CAPACITY];
    int count, knotCount, direction;
    float width,height,originX,originY,extent,startRamp,area,targetArea;
    private float openingHeight;
    private float density;

    void begin(float width,float height,float startX,float startY,int direction,float density){
        this.width=Math.max(1,width);this.height=Math.max(1,height);
        this.originX=clamp(startX,0,this.width);this.originY=clamp(startY,0,this.height);
        this.direction=direction<0?-1:1;this.density=Math.max(.5f,density);
        extent=this.direction>0?this.width-originX:originX;
        // The mouth must expand along the horizontal tear, not flash as a tall curtain.
        // Bound its final depth to the remaining horizontal travel; this is
        // especially important on narrow portrait phones and near the edge.
        openingHeight=Math.min(this.height*.68f,extent*.66f);
        // Open the slit gently in the first few dp, then increase its depth
        // with the travelled distance all the way to the opposite edge.
        startRamp=Math.max(.01f,Math.min(extent*.20f,22*this.density));
        count=0;area=targetArea=0;
        // A mirrored gesture has the same irregularity pattern. Knots are in fixed
        // world coordinates, so no texture changes or new random points per frame.
        int seed=Float.floatToIntBits(this.direction>0?originX:this.width-originX)
                ^Integer.rotateLeft(Float.floatToIntBits(originY),15)^0x5eeda17;
        int segments=Math.max(80,Math.min(186,Math.round(extent/(2.8f*this.density))));
        knotCount=segments+1;
        knots[0]=0;
        float step=extent/(segments-1);
        knots[1]=Math.min(step*.35f,this.density*.7f);
        for(int i=2;i<segments;i++){
            float jitter=.24f*noise(seed,i*17+71);
            knots[i]=step*(i-1+jitter);
        }
        knots[segments]=extent;
        // Broad, smooth asymmetric undulations are the silhouette. The
        // frayed photographic rim adds the small scale irregularity separately.
        // The wavelengths and phases are fixed in world coordinates once per
        // gesture, so the same wave is never relocated as the fingertip advances.
        float wave=Math.max(.01f,extent*.31f);
        float p1=noise(seed,403)*2.1f,p2=noise(seed,509)*2.1f,p3=noise(seed,613)*2.1f;
        for(int i=0;i<=segments;i++){
            float u=knots[i]/wave;
            float swellTop=sin(u*TAU+p1);
            float swellBottom=sin(u*TAU*.86f+p2+1.05f);
            float rippleTop=sin(u*TAU*2.17f+p3+.4f);
            float rippleBottom=sin(u*TAU*1.91f-p1-1.4f);
            roughTop[i]=1+.29f*swellTop+.15f*rippleTop+.045f*coarse(seed,i,8,97,13)+.012f*noise(seed,i*31+11);
            roughBottom[i]=1+.33f*swellBottom+.165f*rippleBottom+.055f*coarse(seed,i,9,91,67)+.016f*noise(seed,i*37+29);
            roughSeam[i]=.68f*sin(u*TAU*.62f+p2)+.32f*sin(u*TAU*1.38f-p3);
        }
    }
    /** Mean lip separation grows with horizontal travel, not just the area. */
    float depthFor(float length){
        float progress=extent>0?clamp(length/extent,0,1):0;
        // Acceleration of separation toward the end of the drag, rather than
        // an even strip. Longer tears pull the fabric increasingly apart.
        float stretch=.30f*progress+.70f*(float)Math.pow(progress,1.58);
        return openingHeight*stretch*startEase(length);
    }
    float center(int column){return centers[column];}
    float lengthFor(float pointerX){return clamp(direction*(pointerX-originX),0,extent);}
    float clampY(float pointerY){return clamp(pointerY,0,height);}
    float startEase(float length){return smooth(length/startRamp);}
    static float repairFraction(long elapsedNanos){
        if(elapsedNanos<=0)return 1;
        if(elapsedNanos>=REPAIR_NANOS)return 0;
        return 1-smooth(elapsedNanos/(float)REPAIR_NANOS);
    }

    /** Populates a closed, non-self-intersecting polygon as two ordered lips. */
    int build(float length,float pointerY,float opening){
        count=0;area=0;targetArea=0;
        length=clamp(length,0,extent);
        pointerY=clampY(pointerY);
        opening=clamp(opening,0,1);
        if(length<=.0001f||opening<=0)return 0;
        float rootTaper=Math.max(.0001f,Math.min(length*.28f,Math.max(9*density,extent*.10f)));
        float tipTaper=Math.max(.0001f,Math.min(length*.39f,Math.max(15*density,extent*.22f)));
        // Requested v0.17: the tear grows in height as well as length. The
        // mean separation increases nonlinearly after the gentle startup.
        // Thus revealed area increases continuously as BOTH dimensions grow.
        float depth=depthFor(length);
        targetArea=COVERAGE*depth*length*opening;
        addEndpoint(0,originY);
        for(int i=1;i<knotCount&&knots[i]<length;i++){
            addKnot(knots[i],i,length,pointerY,rootTaper,tipTaper,depth);
        }
        if(count==1){
            // Subpixel final repair frames: an actual aperture, not a line jump.
            addKnot(length*.5f,1,length,pointerY,rootTaper,tipTaper,depth);
        }
        addEndpoint(length,pointerY);
        float raw=0,maxFactor=0;
        for(int i=0;i<count;i++){
            if(centers[i]>0)maxFactor=Math.max(maxFactor,topGaps[i]/centers[i]);
            if(centers[i]<height)maxFactor=Math.max(maxFactor,bottomGaps[i]/(height-centers[i]));
            if(i>0)raw+=Math.abs(x[i]-x[i-1])*.5f*(topGaps[i]+bottomGaps[i]+topGaps[i-1]+bottomGaps[i-1]);
        }
        if(raw<=0||maxFactor<=0){count=0;return 0;}
        float scale=targetArea/raw;
        // At a screen boundary one lip can saturate before the other. Solve
        // the clipped area, instead of shrinking the entire tear because of
        // a single near-edge knot.
        if(scale*maxFactor>.985f){
            float lo=scale,hi=Math.max(scale,2.5f);
            for(int iteration=0;iteration<13;iteration++){
                float mid=(lo+hi)*.5f;
                if(clippedArea(mid)<targetArea)lo=mid;else hi=mid;
            }
            scale=(lo+hi)*.5f;
        }
        for(int i=0;i<count;i++){
            upper[i]=clamp(centers[i]-scale*topGaps[i],0,height);
            lower[i]=clamp(centers[i]+scale*bottomGaps[i],0,height);
            if(i>0)area+=Math.abs(x[i]-x[i-1])*.5f*(lower[i]-upper[i]+lower[i-1]-upper[i-1]);
        }
        return count;
    }
    private float clippedArea(float scale){
        float result=0,previous=0;
        for(int i=0;i<count;i++){
            float gap=Math.min(centers[i],scale*topGaps[i])+Math.min(height-centers[i],scale*bottomGaps[i]);
            if(i>0)result+=Math.abs(x[i]-x[i-1])*.5f*(gap+previous);
            previous=gap;
        }
        return result;
    }
    private void addEndpoint(float distance,float y){
        x[count]=originX+direction*distance;centers[count]=y;topGaps[count]=bottomGaps[count]=0;count++;
    }
    private void addKnot(float distance,int knot,float length,float tipY,float rootTaper,float tipTaper,float depth){
        float t=distance/length;
        // Organic elongated lens, shallow rear lip and deeper front lip, as
        // seen in a fabric tear photographed slightly from above.
        float profile=(float)Math.pow(Math.max(0,Math.sin(Math.PI*t)),.76);
        // Asymmetric pull: sections closer to the progressing tear expand
        // differently from the original seam; short narrow folds between lobes.
        profile*=.77f+.36f*t+.10f*sin(TAU*t+.4f);
        profile*=.90f+.10f*smooth(distance/rootTaper)*smooth((length-distance)/tipTaper);
        float center=originY+(tipY-originY)*smooth(t);
        float seam=roughSeam[knot]*Math.min(24*density,depth*.145f)*profile;
        center=clamp(center+seam,0,height);
        x[count]=originX+direction*distance;centers[count]=center;
        // Shallow upper lip, fuller lower lip. Rebalance only where the
        // screen edge makes the requested natural shape impossible.
        float upperCapacity=Math.min(center,depth*.43f);
        float lowerCapacity=Math.min(height-center,depth-upperCapacity);
        upperCapacity=Math.min(center,depth-lowerCapacity);
        topGaps[count]=upperCapacity*profile*roughTop[knot];
        bottomGaps[count]=lowerCapacity*profile*roughBottom[knot];count++;
    }
    private static float sin(float x){return (float)Math.sin(x);}
    private static float coarse(int seed,int i,int span,int stride,int salt){
        int a=i/span;float t=smooth((i%span)/(float)span);
        float x=noise(seed,a*stride+salt);
        return x+(noise(seed,(a+1)*stride+salt)-x)*t;
    }
    private static float noise(int seed,int i){
        int v=seed+i*0x9e3779b9;
        v^=v>>>16;v*=0x7feb352d;v^=v>>>15;v*=0x846ca68b;v^=v>>>16;
        return ((v&0xffff)/32767.5f)-1;
    }
    private static float smooth(float a){float t=clamp(a,0,1);return t*t*(3-2*t);}
    private static float clamp(float v,float min,float max){return Math.max(min,Math.min(max,v));}
}
