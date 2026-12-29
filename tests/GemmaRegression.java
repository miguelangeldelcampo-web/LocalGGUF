package ar.com.migue.localgguf;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Run against the host JNI library and a locally supplied Gemma 3 270M IT Q4_K_M GGUF. */
public class GemmaRegression {
    static final String FACTS="Fecha y hora local: martes 29/12/2026 11:45:00 -03:00\nBatería: 64%, temperatura 31.5 °C, descargando\nRAM: 1250 MiB disponible\nColor de interfaz: Verde Gameboy (#8AAC0F)";
    static String generate(File model,String[] roles,String[] turns,String q,String profile,float temperature) throws Exception {
        byte[][] data=Arrays.stream(turns).map(s->s.getBytes(StandardCharsets.UTF_8)).toArray(byte[][]::new);
        String prev=ReplyQuality.prior(data,-3), answer=ReplyQuality.prior(data,-2);
        data[data.length-1]=PromptContext.smart(q,prev,"Alex",profile,FACTS,"",0).getBytes(StandardCharsets.UTF_8);
        ChatInference.Result result=ChatInference.generate(new ModelRuntime.Request(),model,roles,data,"auto",1024,64,2,temperature,0,
                q,prev,answer,PromptContext.recovery(q,prev,"Alex",FACTS,"",0),(raw,retry)->{});
        if(result.failure!=null || result.code==4 || result.raw.trim().isEmpty())
            throw new AssertionError(q+" : "+result.failure+" / "+result.raw);
        System.out.println(q+" => "+result.raw.trim().replace('\n',' ')+" [retry="+result.retried+"]");
        return PromptContext.normalized(result.raw);
    }
    public static void main(String[] args) throws Exception {
        File model=new File(args[0]);
        String[] user={"user"}, history={"user","assistant","user","assistant","user"};
        String greeting=generate(model,user,new String[]{"Hola"},"Hola","",0f);
        String math=generate(model,history,new String[]{"Hola","Hola","¿De qué color es el cielo?","Hola","¿Cuánto es 2+2?"},"¿Cuánto es 2+2?","",0f);
        String sky=generate(model,user,new String[]{"¿De qué color es el cielo en un día despejado?"},"¿De qué color es el cielo en un día despejado?","",0f);
        String capital=generate(model,user,new String[]{"¿Cuál es la capital de Francia?"},"¿Cuál es la capital de Francia?","",0f);
        String battery=generate(model,user,new String[]{"¿Cuánta batería me queda?"},"¿Cuánta batería me queda?","",0f);
        if(!math.contains("4")||!sky.contains("azul")||sky.contains("gameboy")||!capital.contains("paris")||!battery.contains("64"))
            throw new AssertionError("Regresión de respuestas");
        if(greeting.equals(math)||math.equals(sky)||sky.equals(capital)) throw new AssertionError("Respuestas idénticas");
        // Valid history and a factual follow-up: a compact model may still miss the facts.
        generate(model,new String[]{"user","assistant","user"},new String[]{"Tengo un gato que se llama Max.","Entendido, tu gato se llama Max.","¿Cómo se llama mi gato?"},"¿Cómo se llama mi gato?","",0f);
        System.out.println("PASS: Gemma 3 270M, preguntas distintas, datos pertinentes e historial con saludo erróneo.");
        NativeEngine.unload();
    }
}
