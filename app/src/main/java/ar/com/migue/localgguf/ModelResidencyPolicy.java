package ar.com.migue.localgguf;

/** Pure policy; timestamps use elapsed realtime (including device sleep). */
final class ModelResidencyPolicy {
    static final int DEFAULT_MINUTES=5, MIN_MINUTES=1, MAX_MINUTES=120;
    static final long MINUTE_MS=60_000L, CHARGING_MS=10*MINUTE_MS;
    static int clampMinutes(int n){return Math.max(MIN_MINUTES,Math.min(MAX_MINUTES,n));}
    static int parseMinutes(String text,int fallback){
        try{return clampMinutes(Integer.parseInt(text.trim()));}
        catch(NumberFormatException ex){return clampMinutes(fallback);}
    }
    static long chargingSince(boolean connected,long previous,long now){
        return !connected?-1:previous<0?now:previous;
    }
    static long nextDelay(long now,long lastUse,long connectedSince,int minutes){
        if(lastUse<0)return Long.MAX_VALUE;
        long delay=clampMinutes(minutes)*MINUTE_MS-(now-lastUse);
        if(connectedSince>=0)delay=Math.min(delay,CHARGING_MS-(now-connectedSince));
        return Math.max(0,delay);
    }
    private ModelResidencyPolicy(){}
}
