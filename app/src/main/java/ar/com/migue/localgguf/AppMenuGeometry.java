package ar.com.migue.localgguf;

/** Bounded, anchored floating list, independent of Android layout. */
final class AppMenuGeometry {
    static final class Placement {
        final int x,y,w,h;
        final boolean above;
        Placement(int x,int y,int w,int h,boolean above){this.x=x;this.y=y;this.w=w;this.h=h;this.above=above;}
    }
    static Placement place(int left,int top,int right,int bottom,int anchorX,int anchorY,int anchorH,int rows,float density){
        int margin=Math.max(1,Math.round(10*density)),gap=Math.max(1,Math.round(8*density));
        int availableW=Math.max(1,right-left),availableH=Math.max(1,bottom-top);
        int w=Math.max(1,Math.min(Math.round(356*density),Math.min(availableW-margin*2,Math.round(availableW*.88f))));
        int x=Math.max(left+Math.min(margin,availableW/4),Math.min(anchorX,right-w-margin));
        x=Math.max(left,Math.min(x,right-w));
        int up=Math.max(0,anchorY-top-gap-margin);
        int down=Math.max(0,bottom-(anchorY+anchorH)-gap-margin);
        boolean above=up>=Math.min(down,Math.round(200*density));
        int room=above?up:down;
        int cap=Math.max(1,Math.min(Math.round(485*density),Math.round(availableH*.66f)));
        int desired=Math.round((82+Math.max(1,Math.min(20,rows))*48)*density);
        int h=Math.max(1,Math.min(desired,Math.min(cap,room>0?room:availableH)));
        int y=above?anchorY-gap-h:anchorY+anchorH+gap;
        y=Math.max(top,Math.min(y,bottom-h));
        return new Placement(x,y,w,h,above);
    }
    static int itemWidth(int viewport,int margins){return Math.max(1,(viewport-6*margins)/3);}
    private AppMenuGeometry(){}
}
