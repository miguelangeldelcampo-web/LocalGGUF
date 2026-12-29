package ar.com.migue.localgguf;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Pure prompt construction, shared by both chat surfaces. No data is persisted here. */
final class PromptContext {
    static final int MAX_NAME = 60;
    static final int MAX_PERSONAL = 600;
    private static final String[] CONTROLS = {
        "[INST]", "[/INST]", "<start_of_turn>", "<end_of_turn>", "<|im_start|>",
        "<|im_end|>", "<|eot_id|>", "<|start_header_id|>", "<|end_header_id|>",
        "<|assistant|>", "<|user|>", "<|system|>", "<|end|>", "<|endoftext|>",
        "<|end_of_text|>", "<bos>", "<eos>", "<s>", "</s>"
    };
    static String limit(String value, int max) {
        String clean = value == null ? "" : value.replace("\u0000", "").trim();
        if (clean.length() <= max) return clean;
        int end = max;
        if (Character.isHighSurrogate(clean.charAt(end - 1))) end--;
        return clean.substring(0, end);
    }
    /** Prevent embedded role delimiters in user-configured data from opening another turn. */
    static String safe(String value) {
        String result = value == null ? "" : value.replace("\u0000", "");
        for (String marker : CONTROLS) {
            String escaped = marker.replace('<', '＜').replace('>', '＞')
                    .replace('[', '［').replace(']', '］');
            result = result.replace(marker, escaped);
        }
        return result;
    }
    static String compose(String question, String name, String profile, String device) {
        return compose(question, name, profile, device, "");
    }
    static String compose(String question, String name, String profile, String device, String instruction) {
        StringBuilder b = new StringBuilder("Contexto real del dispositivo y del usuario (usá solo si es relevante; no inventes datos):\n");
        b.append(safe(device)).append('\n');
        String n = limit(name, MAX_NAME), p = limit(profile, MAX_PERSONAL);
        if (!n.isEmpty()) b.append("Nombre del usuario: ").append(safe(n)).append('\n');
        if (!p.isEmpty()) b.append("Contexto personal: ").append(safe(p)).append('\n');
        if (instruction != null && !instruction.isEmpty()) b.append("Cómo responder: ").append(safe(instruction)).append('\n');
        return b.append("\nPregunta del usuario: ").append(safe(question)).toString();
    }
    static String normalized(String text) {
        if (text == null) return "";
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }
    static boolean containsWord(String normalized, String pattern) {
        return Pattern.compile("(?:^| )(?:" + pattern + ")(?: |$)").matcher(normalized).find();
    }
    static boolean social(String question) {
        String q = normalized(question);
        return q.matches("(hola|holi|hello|hey|hi|buen dia|buenos dias|buenas tardes|buenas noches|que onda|como va|como estas|como andas|todo bien)( (hola|que onda|como va|como va todo|como estas|como andas|todo bien|buen dia|buenos dias|buenas tardes|buenas noches|gracias|todo|bien|y vos|y tu))*");
    }
    static boolean followup(String question) {
        String q=normalized(question);
        return q.matches("(y |ahora |entonces |eso |esa |ese |lo anterior |mas |continua |continua con ).*")
                || q.matches("y|ahora|entonces|continua|segui|sigue|y ahora|y hoy|y cuanto|y cual");
    }
    static boolean asksOwnName(String question) {
        String q = normalized(question);
        return containsWord(q,"como me llamo|cual es mi nombre|mi nombre|como me llamas|recuerdas mi nombre|recordas mi nombre");
    }
    private static int categories(String q) {
        int mask=0;
        if (containsWord(q,"hora|fecha|dia de hoy|hoy|ayer|manana|dia es|mes|ano|calendario|navidad|ano nuevo|zona horaria|horario")) mask|=1;
        if (containsWord(q,"bateria|carga|cargando|descargando|porcentaje de carga|autonomia|baterias")) mask|=2;
        if (containsWord(q,"temperatura de la bateria|temperatura del telefono|temperatura del dispositivo|temperatura del celular|temperatura de mi|se calienta|esta caliente|sobrecalentamiento|estado termico|termico|caliente el telefono")) mask|=2|8;
        if (containsWord(q,"ram|memoria ram|memoria disponible|memoria libre|memoria utilizada|memoria del telefono|memoria de mi|memoria del dispositivo")) mask|=4;
        if (containsWord(q,"ahorro de energia|ahorro de bateria|ahorro activo|modo ahorro|estado termico|termico")) mask|=8;
        if (containsWord(q,"modelo de telefono|modelo del telefono|modelo de mi telefono|modelo de mi celular|marca del|marca de mi|que telefono|que celular|version de android|version android|idioma del telefono|idioma del dispositivo")) mask|=16;
        if (containsWord(q,"color de la interfaz|color de interfaz|color de mi interfaz|color de la aplicacion|color de la app|tema de la interfaz|tema visual|tema seleccionado|tema tengo|color seleccionado|paleta seleccionada|paleta de colores|color tengo seleccionado|color tengo puesto|color de fondo")) mask|=32;
        if (containsWord(q,"estado del dispositivo|estado de mi dispositivo|estado del telefono|estado de mi telefono|estado del celular|contexto del dispositivo|datos del dispositivo|datos de mi telefono|informacion de mi telefono|contexto del telefono|parametros del dispositivo|informacion del dispositivo")) mask|=63;
        return mask;
    }
    /** Select only relevant captured facts. Never let an unrelated color, date or percentage
     * become the answer to a general question. A short follow-up can reuse its prior topic. */
    static String relevantDevice(String question, String previousQuestion, String facts) {
        String q = normalized(question);
        int mask=categories(q);
        if (followup(question)) {
            int previous=categories(normalized(previousQuestion));
            // "¿y la temperatura?" after a battery question is about battery, not weather.
            if (containsWord(q,"temperatura|caliente") && (previous&2)!=0) mask|=2|8;
            if (mask==0 || q.matches("y (ahora|hoy|cuanto|cual|que|como)( .*)?")) mask|=previous;
        }
        if(mask==0 || facts==null) return "";
        StringBuilder out=new StringBuilder();
        for(String line:facts.split("\n")) {
            int flag=line.startsWith("Fecha y hora local:")?1:line.startsWith("Batería:")?2:
                    line.startsWith("RAM:")?4:line.startsWith("Ahorro de batería:")||line.startsWith("Estado térmico Android:")?8:
                    line.startsWith("Dispositivo:")?16:line.startsWith("Color de interfaz:")?32:0;
            if((flag&mask)!=0) {
                if(out.length()>0) out.append('\n');
                out.append(line);
            }
        }
        return out.toString();
    }
    // A lean instruction, with the current question as the final and most important text.
    static String smart(String question, String previousQuestion, String name, String profile,
                        String facts, String instruction, int mode) {
        String current=safe(question).trim();
        if(mode==2) return current;
        String data=mode==1 ? facts : relevantDevice(question,previousQuestion,facts);
        StringBuilder b=new StringBuilder();
        String n=limit(name,MAX_NAME), p=limit(profile,MAX_PERSONAL);
        if(!n.isEmpty() && (mode==1 || social(question) || asksOwnName(question) ||
                containsWord(normalized(question),"sobre mi|quien soy|mi perfil|mi informacion|mis datos")))
            b.append("Nombre del usuario: ").append(safe(n)).append(".\n");
        if(!p.isEmpty()) b.append("Contexto personal (si es relevante): ").append(safe(p)).append('\n');
        if(data!=null&&!data.isEmpty()) b.append("Datos actuales del teléfono:\n").append(safe(data)).append('\n');
        if(instruction!=null&&!instruction.isEmpty()) b.append(safe(instruction)).append('\n');
        if(b.length()==0) return current;
        return b.append("\n").append(current).toString();
    }
    /** Retry strips irrelevant personal text and prior turns; facts still follow explicit queries. */
    static String recovery(String question,String previousQuestion,String name,String facts,String instruction,int mode) {
        return smart(question,previousQuestion,asksOwnName(question)?name:"","",facts,instruction,
                mode==2?2:0);
    }
    private PromptContext() {}
}
