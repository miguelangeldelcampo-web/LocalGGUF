package ar.com.migue.localgguf;

import java.io.File;
import android.os.SystemClock;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * One native model and one worker for the full chat and the floating assistant.
 * A cancellation belongs to its own request, not to another window.
 */
final class ModelRuntime {
    static final ScheduledExecutorService WORKER=Executors.newSingleThreadScheduledExecutor();
    private static ScheduledFuture<?> expiry;
    private static volatile int idleMinutes=ModelResidencyPolicy.DEFAULT_MINUTES;
    private static volatile long connectedSince=-1;
    private static volatile boolean cached;
    // The executor uses a relative monotonic delay, which may stop advancing
    // during deep sleep. Keep an absolute elapsedRealtime deadline as authority.
    private static final long NO_DEADLINE=Long.MAX_VALUE;
    private static final long RETRY_RELEASE_MS=5_000L;
    private static volatile long deadline=NO_DEADLINE;
    private static volatile boolean inUse;
    private static volatile boolean releaseFailed;
    private static String pendingReleaseReason; // worker only
    private static volatile String lastRelease="Todavía no se utilizó";
    private static final AtomicBoolean checkQueued=new AtomicBoolean();
    interface DeadlineListener { void changed(long elapsedDeadline); }
    private static volatile DeadlineListener deadlineListener;
    static void setDeadlineListener(DeadlineListener listener){deadlineListener=listener;}
    private static long lastUse=-1; // worker only
    private static Request previousRequest; // same logical query may retry once
    private static final Object LOCK = new Object();
    private static String loadedPath, loadedDescription;
    private static Request active;

    static final class Request {
        volatile boolean cancelled;
        void cancel() {
            synchronized (LOCK) {
                cancelled = true;
                if (active == this) {
                    try { NativeEngine.cancel(); } catch (LinkageError ignored) { }
                }
            }
        }
    }

    // Worker only.
    private static String ensureLoaded(File file) throws Exception {
        if (file == null || !file.isFile()) throw new IllegalStateException("Importá y cargá un modelo GGUF primero.");
        String path = file.getCanonicalPath();
        if (path.equals(loadedPath) && loadedDescription != null) return loadedDescription;
        clearCacheState();
        String description = NativeEngine.load(path.getBytes(StandardCharsets.UTF_8));
        loadedPath = path;
        loadedDescription = description;
        cached = true;
        return description;
    }

    // Worker only.
    static void unloadIf(File file) throws Exception {
        if (file != null && file.getCanonicalPath().equals(loadedPath)) {
            // Only report M— after native unload succeeds.
            NativeEngine.unload();
            cancelExpiry(); clearCacheState();
            lastRelease="Liberado manualmente";
        }
    }

    private static void publishDeadline(long value){
        if(deadline==value)return;
        deadline=value;
        DeadlineListener listener=deadlineListener;
        if(listener!=null)listener.changed(value);
    }
    private static void clearCacheState(){
        loadedPath=null;loadedDescription=null;cached=false;lastUse=-1;previousRequest=null;
        releaseFailed=false;pendingReleaseReason=null;publishDeadline(NO_DEADLINE);
    }

    // All native operations, including expiry, stay on the same serial worker.
    private static void cancelExpiry(){if(expiry!=null){expiry.cancel(false);expiry=null;}}
    private static void scheduleExpiry(long remaining){
        cancelExpiry();
        long now=SystemClock.elapsedRealtime();
        publishDeadline(now+Math.max(0,remaining));
        expiry=WORKER.schedule(ModelRuntime::replanExpiry,Math.max(0,remaining),TimeUnit.MILLISECONDS);
    }
    private static void releaseCached(String reason){
        cancelExpiry();
        if(loadedPath==null){clearCacheState();return;}
        try{
            NativeEngine.unload();
            clearCacheState();
            lastRelease=reason;
            android.util.Log.i("LocalGGUF","Modelo liberado: "+reason);
        }catch(LinkageError | RuntimeException ex){
            // Do not falsely report a release when native unload failed.
            releaseFailed=true;pendingReleaseReason=reason;
            android.util.Log.w("LocalGGUF","No se pudo liberar el modelo; reintento programado",ex);
            scheduleExpiry(RETRY_RELEASE_MS);
        }
    }
    static void releaseWhenIdle(){WORKER.execute(()->releaseCached("Liberado al cambiar de modelo"));}
    /** User-triggered release, queued behind any in-flight logical query. */
    static void releaseManually(java.util.function.Consumer<Boolean> complete){
        WORKER.execute(()->{
            releaseCached("Liberado manualmente");
            complete.accept(!cached);
        });
    }
    static void configureIdleMinutes(int minutes){
        int next=ModelResidencyPolicy.clampMinutes(minutes);
        if(idleMinutes!=next){idleMinutes=next;checkExpiry();}
    }
    static synchronized void powerConnected(boolean connected){
        long next=ModelResidencyPolicy.chargingSince(connected,connectedSince,SystemClock.elapsedRealtime());
        if(next!=connectedSince){connectedSince=next;checkExpiry();}
    }
    /** True only after a native load succeeds and until native unload completes. */
    static boolean isLoaded(){return cached;}
    /** Foreground tick / screen wake watchdog. It never resets inactivity. */
    static void checkDue(){
        if(cached&&!inUse&&deadline!=NO_DEADLINE&&SystemClock.elapsedRealtime()>=deadline)
            checkExpiry();
    }
    /** On lifecycle/power/settings changes, re-evaluate the actual elapsed time. */
    static void checkExpiry(){
        if(cached&&checkQueued.compareAndSet(false,true))
            WORKER.execute(()->{
                checkQueued.set(false);
                replanExpiry();
            });
    }
    static String memoryStatus(){
        if(!cached)return lastRelease;
        if(inUse)return "En uso · el plazo empieza al terminar la respuesta";
        if(releaseFailed)return "Error al liberar · reintentando";
        long due=deadline;
        if(due==NO_DEADLINE)return "Preparando plazo de liberación";
        long ms=Math.max(0,due-SystemClock.elapsedRealtime());
        if(ms==0)return "Liberación automática pendiente";
        long seconds=(ms+999)/1000;
        return String.format(java.util.Locale.ROOT,"Liberación automática en %02d:%02d",seconds/60,seconds%60);
    }
    private static long delay(){
        return ModelResidencyPolicy.nextDelay(SystemClock.elapsedRealtime(),lastUse,connectedSince,idleMinutes);
    }
    private static String expiryReason(){
        long now=SystemClock.elapsedRealtime();
        return connectedSince>=0&&now-connectedSince>=ModelResidencyPolicy.CHARGING_MS
                ?"10 minutos conectado al cargador":"Inactividad del modelo ("+idleMinutes+" min)";
    }
    private static void replanExpiry(){
        if(!cached||lastUse<0){cancelExpiry();publishDeadline(NO_DEADLINE);return;}
        // If an earlier native-release attempt failed, respect its short retry
        // delay; screen/power callbacks must not spin on the native operation.
        if(releaseFailed){
            long left=deadline-SystemClock.elapsedRealtime();
            if(left>0&&deadline!=NO_DEADLINE){scheduleExpiry(left);return;}
            releaseCached(pendingReleaseReason==null?expiryReason():pendingReleaseReason);return;
        }
        long remaining=delay();
        if(remaining==0)releaseCached(expiryReason());
        else scheduleExpiry(remaining);
    }
    private static void expireAfterQuery(){
        cancelExpiry();
        if(cached){
            releaseFailed=false;pendingReleaseReason=null;
            lastUse=SystemClock.elapsedRealtime();
            // A zero-delay expiry is queued after the entire logical query,
            // including its retry. The old deadline never carries over.
            scheduleExpiry(delay());
            android.util.Log.i("LocalGGUF","Plazo de liberación armado: "+delay()+" ms");
        }else publishDeadline(NO_DEADLINE);
    }
    // Worker only. The first actual generation request is the only path that loads weights.
    static int generate(Request request, File file, String[] roles, byte[][] contents,
                        String template, int context, int maxTokens, int threads,
                        float temperature, NativeEngine.TokenListener listener) throws Exception {
        if(request.cancelled)return 1;
        if(cached&&lastUse>=0&&request!=previousRequest&&delay()==0)releaseCached(expiryReason());
        cancelExpiry();
        inUse=true;publishDeadline(NO_DEADLINE);
        try{
            ensureLoaded(file);
            previousRequest=request;
            synchronized(LOCK){
                if(request.cancelled)return 1;
                NativeEngine.resetCancel();active=request;
            }
            return NativeEngine.generate(roles,contents,template,context,maxTokens,threads,temperature,listener);
        }finally{
            synchronized(LOCK){if(active==request)active=null;}
            expireAfterQuery();
            inUse=false;
        }
    }

    private ModelRuntime() { }
}
