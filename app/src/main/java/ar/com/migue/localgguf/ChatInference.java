package ar.com.migue.localgguf;

import java.io.File;
import java.nio.charset.StandardCharsets;

/** A single recovery attempt for obviously unrelated greetings or repeated answers. */
final class ChatInference {
    interface Progress { void onText(String text, boolean retry); }
    static final class Result {
        String raw=""; int code=-1; boolean retried;
        String failure;
    }
    private static Result attempt(ModelRuntime.Request request,File file,String[] roles,byte[][] data,
                                  String template,int ctx,int max,int threads,float temp,Progress progress,boolean retry) {
        Result r=new Result(); Utf8Stream stream=new Utf8Stream();
        long[] last={0};
        try {
            r.code=ModelRuntime.generate(request,file,roles,data,template,ctx,max,threads,temp,bytes->{
                stream.add(bytes);
                long now=System.nanoTime();
                if(now-last[0]>=80_000_000L) { last[0]=now; progress.onText(stream.snapshot(false),retry); }
            });
            if(r.code<0) r.failure="La generación terminó con un error.";
        } catch(Exception | LinkageError ex) {
            android.util.Log.e("LocalGGUF","Error generando respuesta",ex);
            r.failure=ex.getMessage()==null?ex.getClass().getSimpleName():ex.getMessage();
        }
        r.raw=stream.snapshot(true);
        return r;
    }
    static Result generate(ModelRuntime.Request request,File file,String[] roles,byte[][] data,
                           String template,int ctx,int max,int threads,float temp,int mode,
                           String question,String priorQuestion,String priorAnswer,String recovery,Progress progress) {
        FloatingSession.Prepared prepared=ReplyQuality.prepared(roles,data,mode);
        Result first=attempt(request,file,prepared.roles,prepared.messages,template,ctx,max,threads,temp,progress,false);
        if(request.cancelled || first.code==1 || first.failure!=null
                || !ReplyQuality.shouldRetry(question,priorQuestion,priorAnswer,first.raw)) return first;
        progress.onText("",true);
        // A follow-up needs its valid previous turn even when the profile is removed.
        String[] retryRoles=new String[]{"user"};
        byte[][] retryData=new byte[][]{recovery.getBytes(StandardCharsets.UTF_8)};
        String q=PromptContext.normalized(question);
        if(mode!=2 && prepared.roles.length>=3 &&
                (PromptContext.followup(question)||PromptContext.containsWord(q,
                  "te dije|te conte|te pregunte|te pedi|recuerdas|recordas|lo que dije|lo que hablamos|mi gato|mi perro|mi nombre|la anterior|el anterior"))) {
            int n=prepared.roles.length;
            retryRoles=new String[]{"user","assistant","user"};
            retryData=new byte[][]{prepared.messages[n-3],prepared.messages[n-2],retryData[0]};
        }
        Result second=attempt(request,file,retryRoles,retryData,
                template,ctx,max,threads,temp,progress,true);
        second.retried=true;
        if(request.cancelled || second.code==1) { second.code=1; return second; }
        if(second.failure==null && !second.raw.trim().isEmpty()
                && !ReplyQuality.shouldRetry(question,priorQuestion,priorAnswer,second.raw)) return second;
        // Never invent a replacement answer or silently present a failed retry as success.
        first.code=4; first.retried=true;
        return first;
    }
    private ChatInference() {}
}
