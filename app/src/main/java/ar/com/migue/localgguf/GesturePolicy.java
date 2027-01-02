package ar.com.migue.localgguf;

/** Direction arbitration shared by launcher tear and app-properties gestures. */
final class GesturePolicy {
    static boolean horizontal(float dx,float dy,float slop){return Math.abs(dx)>slop&&Math.abs(dx)>1.35f*Math.abs(dy);}
    static boolean left(float dx,float dy,float slop){return dx<0&&horizontal(dx,dy,slop);}
    static int swipeDirection(float dx,float dy,float slop,boolean rightAllowed){
        if(!horizontal(dx,dy,slop))return 0;
        return dx<0?-1:rightAllowed?1:0;
    }
    // Vertical priority on ambiguous diagonals preserves chat scrolling.
    static boolean vertical(float dx,float dy,float slop){return Math.abs(dy)>slop&&Math.abs(dx)<=1.35f*Math.abs(dy);}
    private GesturePolicy(){}
}
