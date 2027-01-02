package ar.com.migue.localgguf;

import android.graphics.Bitmap;

/** Small separable blur in a bounded bitmap; no full-resolution screen allocations. */
final class GlassBlur {
    static void blur(Bitmap bitmap){
        int w=bitmap.getWidth(),h=bitmap.getHeight(),n=w*h;
        int[] a=new int[n];
        bitmap.getPixels(a,0,w,0,0,w,h);
        blurPixels(a,w,h);
        bitmap.setPixels(a,0,w,0,0,w,h);
    }
    static void blurPixels(int[] a,int w,int h){
        if(w<1||h<1||a.length!=w*h)throw new IllegalArgumentException("Invalid bitmap");
        int[] b=new int[a.length];
        int r=Math.max(2,Math.min(8,Math.min(w,h)/18));
        // A three-box approximation gives a smooth Gaussian-like glass surface.
        for(int pass=0;pass<3;pass++){
            box(a,b,w,h,r,true);box(b,a,w,h,r,false);
        }
    }
    private static void box(int[] src,int[] dst,int w,int h,int radius,boolean horizontal){
        int lines=horizontal?h:w,span=horizontal?w:h,step=horizontal?1:w,div=radius*2+1;
        for(int line=0;line<lines;line++){
            int start=horizontal?line*w:line,aa=0,rr=0,gg=0,bb=0;
            for(int i=-radius;i<=radius;i++){
                int c=src[start+Math.max(0,Math.min(span-1,i))*step];
                aa+=c>>>24;rr+=(c>>>16)&255;gg+=(c>>>8)&255;bb+=c&255;
            }
            for(int pos=0;pos<span;pos++){
                dst[start+pos*step]=((aa/div)<<24)|((rr/div)<<16)|((gg/div)<<8)|(bb/div);
                int out=src[start+Math.max(0,pos-radius)*step];
                int in=src[start+Math.min(span-1,pos+radius+1)*step];
                aa+=(in>>>24)-(out>>>24);rr+=((in>>>16)&255)-((out>>>16)&255);
                gg+=((in>>>8)&255)-((out>>>8)&255);bb+=(in&255)-(out&255);
            }
        }
    }
    private GlassBlur(){}
}
