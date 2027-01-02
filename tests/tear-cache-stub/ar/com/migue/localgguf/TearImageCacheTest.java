package ar.com.migue.localgguf;
import android.content.Context;
import android.graphics.Bitmap;
import android.os.Handler;
import java.util.ArrayList;
public class TearImageCacheTest {
 static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
 public static void main(String[] args)throws Exception{
   Context c=new Context();ArrayList<Bitmap> results=new ArrayList<>();
   for(int i=0;i<100;i++)TearImageCache.request(c,results::add);
   check(results.isEmpty(),"deferred asynchronous completion");
   Handler.drainOne();
   check(results.size()==100&&TearBackdrop.loads.get()==1,"one decode for concurrent requests");
   Bitmap first=results.get(0);
   for(Bitmap b:results)check(b==first,"shared bitmap");
   for(int i=0;i<500;i++)TearImageCache.request(c,results::add);
   check(results.size()==600&&TearBackdrop.loads.get()==1,"reused across 500 layout requests");
   TearBackdrop.revision++;
   TearImageCache.request(c,results::add);
   Handler.drainOne();
   check(results.size()==601&&TearBackdrop.loads.get()==2&&results.get(600)!=first,"reload only changed source");
   TearImageCache.invalidate();
   TearImageCache.request(c,results::add);
   TearBackdrop.revision++;
   TearBackdrop.custom=false;
   TearImageCache.request(c,results::add);
   Handler.drainOne(); // stale request must be discarded
   Handler.drainOne(); // current result uses default image, no bitmap
   check(results.size()==602&&results.get(601)==null,"stale decode never replaces current background");
   int count=TearBackdrop.loads.get();
   for(int i=0;i<100;i++)TearImageCache.request(c,results::add);
   check(TearBackdrop.loads.get()==count,"default image never decoded repeatedly");
   System.out.println("PASS: asynchronous one-time decode, 500 cached requests, source changes and stale results.");
 }
}
