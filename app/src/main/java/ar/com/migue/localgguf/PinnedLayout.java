package ar.com.migue.localgguf;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/** Top-pinned widget, fixed independent conversation viewport, and bottom controls. */
final class PinnedLayout extends ViewGroup {
    private final View header,reply,footer;
    private final WidgetShelf shelf;
    private final View widget;
    private PinnedGeometry.Placement placement;
    PinnedLayout(Context context,View header,View reply,WidgetShelf shelf,View footer){
        super(context);
        this.header=header;this.reply=reply;this.shelf=shelf;this.footer=footer;
        widget=shelf==null?null:shelf.view();
        addView(header);
        if(widget!=null)addView(widget);
        addView(reply);addView(footer);
        setClipChildren(true);
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private int exact(int n){return MeasureSpec.makeMeasureSpec(Math.max(0,n),MeasureSpec.EXACTLY);}
    private int atMost(int n){return MeasureSpec.makeMeasureSpec(Math.max(0,n),MeasureSpec.AT_MOST);}
    @Override protected LayoutParams generateDefaultLayoutParams(){return new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT);}
    @Override protected void onMeasure(int ws,int hs){
        int width=MeasureSpec.getSize(ws),height=MeasureSpec.getSize(hs);
        int availableWidth=Math.max(0,width-getPaddingLeft()-getPaddingRight());
        int top=getPaddingTop(),bottom=Math.max(top,height-getPaddingBottom());
        header.measure(exact(availableWidth),atMost(bottom-top));
        int headerBottom=top+header.getMeasuredHeight();
        footer.measure(exact(availableWidth),atMost(Math.max(0,bottom-headerBottom)));
        int footerTop=bottom-footer.getMeasuredHeight();
        int wanted=widget!=null&&widget.getVisibility()!=GONE?shelf.preferredHeight():0;
        placement=PinnedGeometry.place(top,bottom,headerBottom,footerTop,wanted,dp(116),dp(76),dp(7));
        reply.measure(exact(availableWidth),exact(placement.replyBottom-placement.replyTop));
        if(widget!=null&&widget.getVisibility()!=GONE){
            shelf.fitSize(availableWidth,placement.widgetHeight);
            widget.measure(exact(availableWidth),exact(placement.widgetHeight));
        }
        setMeasuredDimension(width,height);
    }
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
        if(placement==null)return;
        int left=getPaddingLeft(),right=getWidth()-getPaddingRight(),top=getPaddingTop(),bottom=getHeight()-getPaddingBottom();
        header.layout(left,top,right,top+header.getMeasuredHeight());
        if(widget!=null&&widget.getVisibility()!=GONE){
            widget.layout(left,placement.widgetTop,right,placement.widgetTop+placement.widgetHeight);
        }
        reply.layout(left,placement.replyTop,right,placement.replyBottom);
        footer.layout(left,bottom-footer.getMeasuredHeight(),right,bottom);
    }
}
