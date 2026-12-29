package ar.com.migue.localgguf;

/** Model and inference methods are confined to the worker thread; cancel is thread-safe. */
final class NativeEngine {
    static { System.loadLibrary("localgguf"); }
    interface TokenListener { void onToken(byte[] bytes); }
    static native String load(byte[] path);
    static native void unload();
    static native void resetCancel();
    static native void cancel();
    // 0 = EOS/limit, 1 = cancelled, 2 = older turns removed, 3 = generation guard stopped repetition/role leakage
    static native int generate(String[] roles, byte[][] messages, String template,
                               int context, int maxTokens, int threads, float temperature,
                               TokenListener listener);
    private NativeEngine() {}
}
