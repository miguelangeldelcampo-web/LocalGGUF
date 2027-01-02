package ar.com.migue.localgguf;
import android.content.Context;
import android.graphics.Bitmap;
import java.util.concurrent.atomic.AtomicInteger;
final class TearBackdrop {
 static final AtomicInteger loads=new AtomicInteger();
 static int revision;
 static volatile boolean custom=true;
 static boolean customized(Context c){return custom;}
 static int revision(){return revision;}
 static Bitmap load(Context c){return new Bitmap(loads.incrementAndGet());}
}
