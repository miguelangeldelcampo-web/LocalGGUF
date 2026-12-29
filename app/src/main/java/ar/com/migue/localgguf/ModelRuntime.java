package ar.com.migue.localgguf;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * One native model and one worker for the full chat and the floating assistant.
 * A cancellation belongs to its own request, not to another window.
 */
final class ModelRuntime {
    static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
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
    static String ensureLoaded(File file) throws Exception {
        if (file == null || !file.isFile()) throw new IllegalStateException("Importá y cargá un modelo GGUF primero.");
        String path = file.getCanonicalPath();
        if (path.equals(loadedPath) && loadedDescription != null) return loadedDescription;
        loadedPath = null;
        loadedDescription = null;
        String description = NativeEngine.load(path.getBytes(StandardCharsets.UTF_8));
        loadedPath = path;
        loadedDescription = description;
        return description;
    }

    // Worker only.
    static void unloadIf(File file) throws Exception {
        if (file != null && file.getCanonicalPath().equals(loadedPath)) {
            try { NativeEngine.unload(); }
            finally { loadedPath = null; loadedDescription = null; }
        }
    }

    // Worker only. Serializing native load/generate protects the global C++ model.
    static int generate(Request request, File file, String[] roles, byte[][] contents,
                        String template, int context, int maxTokens, int threads,
                        float temperature, NativeEngine.TokenListener listener) throws Exception {
        if (request.cancelled) return 1;
        ensureLoaded(file);
        synchronized (LOCK) {
            if (request.cancelled) return 1;
            NativeEngine.resetCancel();
            active = request;
        }
        try {
            return NativeEngine.generate(roles, contents, template, context, maxTokens, threads, temperature, listener);
        } finally {
            synchronized (LOCK) { if (active == request) active = null; }
        }
    }

    private ModelRuntime() { }
}
