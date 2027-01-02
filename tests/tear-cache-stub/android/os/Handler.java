package android.os;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
public class Handler {
 private static final LinkedBlockingQueue<Runnable> queue=new LinkedBlockingQueue<>();
 public Handler(Looper l){}
 public boolean post(Runnable r){queue.add(r);return true;}
 public static void drainOne()throws Exception{
   Runnable r=queue.poll(4,TimeUnit.SECONDS);
   if(r==null)throw new AssertionError("main-thread callback not received");
   r.run();
 }
}
