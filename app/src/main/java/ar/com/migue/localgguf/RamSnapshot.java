package ar.com.migue.localgguf;

/** RAM figures from Android's totalMem/availMem; used is an estimate. */
final class RamSnapshot {
    final long total, used, available;
    final boolean low;
    RamSnapshot(long total, long available, boolean low) {
        this.total=Math.max(0,total);
        this.available=Math.max(0,Math.min(this.total,available));
        this.used=this.total-this.available;
        this.low=low;
    }
    int percent() { return total==0?0:(int)Math.round(100.0*used/total); }
}
