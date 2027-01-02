package ar.com.migue.localgguf;
/** Test double only; never included in the Android app or APK. */
final class NativeEngine {
    static int loads,unloads,generations;
    static boolean failNextUnload;
    interface TokenListener{void onToken(byte[] bytes);}
    static String load(byte[] path){loads++;return "mock";}
    static void unload(){if(failNextUnload){failNextUnload=false;throw new IllegalStateException("mock unload failure");}unloads++;}
    static void resetCancel(){}
    static void cancel(){}
    static int generate(String[] roles,byte[][] content,String template,int context,int max,int threads,float temp,TokenListener listener){
        generations++;return 0;
    }
}
