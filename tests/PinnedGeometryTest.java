package ar.com.migue.localgguf;

import java.util.Random;

/** Regression checks for the separate transcript, widget and prompt geometry. */
public final class PinnedGeometryTest {
    private static void check(boolean ok,String description){if(!ok)throw new AssertionError(description);}
    public static void main(String[] args){
        PinnedGeometry.Placement normal=PinnedGeometry.place(8,592,52,468,180,116,76,7);
        check(normal.widgetHeight==180,"Keep configured widget size when space allows");
        check(normal.widgetTop==59,"Widget anchored below header");
        check(normal.replyTop==246&&normal.replyBottom==468,"Fixed transcript region below widget");
        PinnedGeometry.Placement footerChanged=PinnedGeometry.place(8,592,52,438,180,116,76,7);
        check(footerChanged.widgetTop==normal.widgetTop&&footerChanged.widgetHeight==normal.widgetHeight,"Widget stays fixed when bottom controls change within available room");
        // Removing the two-row header returns its height to the widget/reply area.
        PinnedGeometry.Placement oldHeader=PinnedGeometry.place(8,592,100,468,180,116,76,7);
        PinnedGeometry.Placement compactHeader=PinnedGeometry.place(8,592,56,468,180,116,76,7);
        check(compactHeader.widgetTop==63&&compactHeader.widgetHeight==180,"Widget below one-row header");
        check(compactHeader.replyBottom-compactHeader.replyTop>oldHeader.replyBottom-oldHeader.replyTop,
                "Compact header leaves more room for answers");
        PinnedGeometry.Placement noWidget=PinnedGeometry.place(8,592,52,468,0,116,76,7);
        check(noWidget.widgetHeight==0&&noWidget.replyBottom==468,"Use whole reply viewport without widgets");
        PinnedGeometry.Placement keyboard=PinnedGeometry.place(8,262,52,132,180,116,76,7);
        check(keyboard.widgetHeight==0&&keyboard.replyBottom==132,"Protect prompt and response in very compact layouts");
        PinnedGeometry.Placement large=PinnedGeometry.place(8,592,52,468,340,116,76,7);
        check(large.widgetHeight<340&&large.widgetTop==59&&large.replyBottom-large.replyTop>=116,"Fit tall widgets while retaining top anchor and response space");
        Random r=new Random(9010);
        for(int i=0;i<20_000;i++){
            int bottom=40+r.nextInt(1500),start=8+r.nextInt(bottom-7);
            int end=start+r.nextInt(bottom-start+1),wanted=r.nextInt(500);
            PinnedGeometry.Placement p=PinnedGeometry.place(8,bottom,start,end,wanted,116,76,7);
            check(p.replyTop>=start&&p.replyTop<=p.replyBottom&&p.replyBottom==end,"Reply bounds");
            check(p.widgetHeight>=0&&p.widgetHeight<=wanted,"Widget size");
            if(p.widgetHeight>0){
                check(p.widgetTop==start+7,"Widget pinned immediately below header");
                check(p.widgetTop+p.widgetHeight+7==p.replyTop,"Widget above reply, separated by gap");
                check(p.replyBottom-p.replyTop>=Math.min(116,(end-start)/2),"Space reserved for response");
            }else check(p.replyTop==start&&p.replyBottom==end,"Full reply when widget hidden");
        }
        System.out.println("PASS: top-pinned widgets, fixed reply region below, compact IME layouts and 20,000 bounded layouts.");
    }
}
