package ar.com.migue.localgguf;

/** Layout in pixels, independent of views and of streamed response length. */
final class PinnedGeometry {
    static final class Placement {
        final int replyTop,replyBottom,widgetTop,widgetHeight;
        Placement(int rt,int rb,int wt,int wh){
            replyTop=rt;replyBottom=rb;widgetTop=wt;widgetHeight=wh;
        }
    }
    static Placement place(int top,int bottom,int headerBottom,int footerTop,
                           int wanted,int minReply,int minWidget,int gap){
        int start=Math.max(top,Math.min(bottom,headerBottom));
        int end=Math.max(start,Math.min(bottom,footerTop));
        int room=end-start;
        if(wanted<=0||room<=0)return new Placement(start,end,end,0);
        int reserve=Math.min(Math.max(0,minReply),room/2);
        int minHeight=Math.min(wanted,Math.max(1,minWidget));
        int spacing=Math.max(0,gap);
        // Anchor the widget immediately below the header, above the transcript.
        // Preserve its configured height when possible, reserving space
        // for the fixed response viewport and bottom composer.
        int available=Math.max(0,room-reserve-2*spacing);
        int height=Math.min(wanted,available);
        if(height<minHeight)return new Placement(start,end,end,0);
        int widgetTop=start+spacing;
        int replyTop=widgetTop+height+spacing;
        return new Placement(replyTop,end,widgetTop,height);
    }
    private PinnedGeometry(){}
}
