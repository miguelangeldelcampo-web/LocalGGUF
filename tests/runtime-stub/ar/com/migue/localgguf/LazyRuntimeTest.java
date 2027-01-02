package ar.com.migue.localgguf;
import java.io.File;
import java.util.concurrent.TimeUnit;
import android.os.SystemClock;

public class LazyRuntimeTest {
    static void check(boolean passed,String why){if(!passed)throw new AssertionError(why);}
    static int generate(ModelRuntime.Request request,File f)throws Exception{
        return ModelRuntime.generate(request,f,new String[]{"user"},new byte[][]{{65}},"auto",512,64,1,.5f,x->{});
    }
    static int ask(ModelRuntime.Request request,File f)throws Exception{
        int result=ModelRuntime.WORKER.submit(()->generate(request,f)).get(10,TimeUnit.SECONDS);
        drain();return result;
    }
    static void drain()throws Exception{ModelRuntime.WORKER.submit(()->{}).get(10,TimeUnit.SECONDS);}
    static void advance(long ms)throws Exception{SystemClock.advance(ms);ModelRuntime.checkExpiry();drain();}
    public static void main(String[] args)throws Exception{
        long m=ModelResidencyPolicy.MINUTE_MS;
        File model=File.createTempFile("localgguf-lazy",".gguf");
        try{
            final long[] alarm={Long.MAX_VALUE};
            ModelRuntime.setDeadlineListener(value->alarm[0]=value);
            ModelRuntime.configureIdleMinutes(1);ModelRuntime.powerConnected(false);drain();
            check(!ModelRuntime.isLoaded()&&NativeEngine.loads==0&&NativeEngine.unloads==0,"Launcher starts without loading");
            ModelRuntime.Request cancelled=new ModelRuntime.Request();cancelled.cancel();
            check(ask(cancelled,model)==1&&NativeEngine.loads==0,"Cancelled before first query");
            check(ask(new ModelRuntime.Request(),model)==0&&ModelRuntime.isLoaded()&&NativeEngine.loads==1,"Lazy first load");
            advance(m-1000);
            check(NativeEngine.unloads==0,"Before idle deadline");
            ask(new ModelRuntime.Request(),model);
            check(NativeEngine.loads==1&&NativeEngine.generations==2,"Cache reused and idle reset");
            advance(m-1000);check(NativeEngine.unloads==0,"Idle reset after query");
            advance(2000);check(!ModelRuntime.isLoaded()&&NativeEngine.unloads==1,"Configured idle expiry");
            ask(new ModelRuntime.Request(),model);check(ModelRuntime.isLoaded()&&NativeEngine.loads==2,"Automatically reloaded");
            ModelRuntime.configureIdleMinutes(120);ModelRuntime.powerConnected(true);drain();
            advance(9*m);check(NativeEngine.unloads==1,"Below charge threshold");
            ModelRuntime.powerConnected(false);ModelRuntime.powerConnected(true);drain();
            advance(9*m);check(NativeEngine.unloads==1,"Reconnect resets threshold");
            advance(m+1000);check(!ModelRuntime.isLoaded()&&NativeEngine.unloads==2,"Charging expiry");
            check(model.isFile(),"GGUF preserved");
            // A logical query and its retry must run with the same load even as power deadline passes.
            ModelRuntime.WORKER.submit(()->{
                ModelRuntime.Request job=new ModelRuntime.Request();
                generate(job,model);
                check(NativeEngine.loads==3&&NativeEngine.unloads==2,"Reload after charging expiry");
                generate(job,model);
                check(NativeEngine.loads==3&&NativeEngine.unloads==2,"Retry protected");
                return null;
            }).get(10,TimeUnit.SECONDS);drain();
            check(!ModelRuntime.isLoaded()&&NativeEngine.unloads==3,"Release after query while charging");
            ModelRuntime.powerConnected(false);drain();
            ask(new ModelRuntime.Request(),model);check(NativeEngine.loads==4,"Reload after unplug");
            advance(3*m);ModelRuntime.configureIdleMinutes(2);drain();
            check(NativeEngine.unloads==4,"Reducing idle limit releases immediately");
            // Reproduce the reported five-minute issue: elapsed time advances
            // while the relative worker scheduler has not run, then a UI tick
            // checks the absolute deadline. No lifecycle navigation needed.
            ModelRuntime.configureIdleMinutes(5);
            ask(new ModelRuntime.Request(),model);
            long fiveMinuteDeadline=alarm[0];
            check(fiveMinuteDeadline-SystemClock.elapsedRealtime()>=5*m-1000,"absolute 5-minute deadline published");
            SystemClock.advance(4*m);
            for(int i=0;i<100;i++)ModelRuntime.checkDue();
            drain();
            check(ModelRuntime.isLoaded()&&alarm[0]==fiveMinuteDeadline,"resource ticks do not extend expiry");
            check(ModelRuntime.memoryStatus().startsWith("Liberación automática en"),"countdown shows actual deadline");
            SystemClock.advance(m+1000);
            for(int i=0;i<100;i++)ModelRuntime.checkDue();
            drain();
            check(!ModelRuntime.isLoaded()&&NativeEngine.unloads==5&&alarm[0]==Long.MAX_VALUE,"watchdog unloads after elapsed sleep");
            check(ModelRuntime.memoryStatus().contains("Inactividad"),"unload reason recorded");
            // Never show M— when native release did not succeed.
            ask(new ModelRuntime.Request(),model);
            NativeEngine.failNextUnload=true;
            SystemClock.advance(5*m+1000);
            ModelRuntime.checkDue();drain();
            check(ModelRuntime.isLoaded()&&NativeEngine.unloads==5&&ModelRuntime.memoryStatus().contains("Error"),"failed unload preserves M");
            long retry=alarm[0];
            check(retry>SystemClock.elapsedRealtime(),"failed unload schedules retry");
            SystemClock.advance(6000);
            ModelRuntime.checkDue();drain();
            check(!ModelRuntime.isLoaded()&&NativeEngine.unloads==6,"retry actually releases model");
            check(model.isFile(),"model file still present");
            ask(new ModelRuntime.Request(),model);
            check(ModelRuntime.isLoaded()&&NativeEngine.loads==7,"automatic reloading after watchdog");
            java.util.concurrent.CompletableFuture<Boolean> released=new java.util.concurrent.CompletableFuture<>();
            ModelRuntime.releaseManually(released::complete);
            check(released.get(10,TimeUnit.SECONDS)&&!ModelRuntime.isLoaded(),"manual release");
            check(model.isFile()&&NativeEngine.unloads==7,"manual release preserves GGUF");
            check(ModelRuntime.memoryStatus().contains("manualmente"),"manual reason");
            ask(new ModelRuntime.Request(),model);
            check(ModelRuntime.isLoaded()&&NativeEngine.loads==8,"lazy reload after manual release");
            System.out.println("PASS: lazy load, cancel, cache, idle, power, reconnect, retry, file retention, 5-minute elapsed deadline during suspend, watchdog, non-resetting ticks, failure retry, manual RAM release and automatic reload.");
        }finally{ModelRuntime.releaseWhenIdle();drain();ModelRuntime.WORKER.shutdownNow();model.delete();}
    }
}
