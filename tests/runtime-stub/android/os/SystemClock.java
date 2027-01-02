package android.os;
public final class SystemClock {
    private static volatile long offset=0;
    public static long elapsedRealtime(){return System.nanoTime()/1_000_000L+offset;}
    public static void advance(long millis){offset+=millis;}
}
