package ar.com.migue.localgguf;
import java.nio.charset.StandardCharsets;
import java.io.IOException;
import java.util.Arrays;

public final class LogicTest {
    static void check(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
    }
    static void invalid(byte[] data) throws Exception {
        try { ModelValidation.validateHeader(data); throw new AssertionError("Invalid header accepted"); }
        catch (IOException expected) { }
    }
    public static void main(String[] args) throws Exception {
        ModelValidation.validateHeader(new byte[]{'G','G','U','F',2,0,0,0});
        ModelValidation.validateHeader(new byte[]{'G','G','U','F',3,0,0,0});
        invalid(new byte[]{'G','G','U','F',1,0,0,0});
        invalid(new byte[]{'P','D','F',0,3,0,0,0});
        invalid(new byte[]{'G','G','U','F'});
        check(ModelValidation.sanitize("Qwen2.5-0.5B.GGUF").equals("Qwen2.5-0.5B.gguf"), "Extension");
        check(!ModelValidation.sanitize("../../modelo?.gguf").contains("/"), "Path traversal");
        check(ModelValidation.sanitize("...gguf").endsWith(".gguf"), "Empty file name");
        Utf8Stream stream = new Utf8Stream();
        byte[] chars = "Aá世😀".getBytes(StandardCharsets.UTF_8);
        stream.add(Arrays.copyOfRange(chars,0,2));
        check(stream.snapshot(false).equals("A"), "Partial accent");
        stream.add(Arrays.copyOfRange(chars,2,5));
        check(stream.snapshot(false).equals("Aá"), "Partial CJK");
        stream.add(Arrays.copyOfRange(chars,5,8));
        check(stream.snapshot(false).equals("Aá世"), "Partial emoji");
        stream.add(Arrays.copyOfRange(chars,8,chars.length));
        check(stream.snapshot(true).equals("Aá世😀"), "Complete UTF-8");
        java.util.HashSet<String> ids=new java.util.HashSet<>();
        check(UiPalette.ALL.length==17,"16 paletas Minimo y la original");
        for (UiPalette p : UiPalette.ALL) {
            check(ids.add(p.id),"ID de paleta duplicado");
            check(UiPalette.get(p.id)==p,"Persistencia de selección");
            check(UiPalette.contrast(p.text,p.background)>=4.5,"Contraste raíz "+p.name);
            check(UiPalette.contrast(p.cardText,p.card)>=4.5,"Contraste panel "+p.name);
            check(UiPalette.contrast(p.cardMuted,p.card)>=4.5,"Contraste hint "+p.name);
            check(UiPalette.contrast(p.buttonText,p.enter)>=4.5,"Contraste enviar "+p.name);
            check(UiPalette.contrast(p.modelText,p.modelBubble)>=4.5,"Contraste respuesta "+p.name);
            check(UiPalette.contrast(p.userText,p.userBubble)>=4.5,"Contraste mensaje "+p.name);
            int[] gradient=p.floatingGradient();
            check((gradient[0]>>>24)==26,"Arriba 90% transparente "+p.name);
            check((gradient[gradient.length-1]>>>24)==255,"Abajo sólido "+p.name);
            check(gradient[gradient.length-1]==p.background,"Tono de la base "+p.name);
            for(int i=1;i<gradient.length;i++)check((gradient[i]>>>24)>(gradient[i-1]>>>24),"Alpha ascendente");
        }
        check(UiPalette.get("gameboy").background==0xff8aac0f,"Gameboy original");
        check(UiPalette.get("gray_nardo").background==0xff8e9492,"Nardo original");
        check(UiPalette.get("ferrari").enter==0xffffd700,"Ferrari amarillo original");
        RamSnapshot ram=new RamSnapshot(4096,1024,false);
        check(ram.used==3072&&ram.available==1024&&ram.percent()==75,"RAM");
        check(new RamSnapshot(100,120,false).percent()==0,"Límite RAM");
        check(new RamSnapshot(0,0,false).percent()==0,"RAM desconocida");
        check(new RamSnapshot(100,-10,true).used==100,"RAM no negativa");
        String facts="Fecha y hora local: martes 29/12/2026 11:45:00 -03:00\nBatería: 64%, temperatura 31.5 °C\nRAM: 1250 MiB disponible\nColor de interfaz: Verde Gameboy (#8AAC0F)";
        String prompt=PromptContext.compose("¿Qué hora es?", "Alex", "Prefiero respuestas breves.", facts);
        check(prompt.contains(facts) && prompt.contains("Nombre del usuario: Alex")
                && prompt.contains("Contexto personal: Prefiero respuestas breves.")
                && prompt.endsWith("Pregunta del usuario: ¿Qué hora es?"),"Contexto completo");
        String refreshed=PromptContext.compose("¿Y ahora?", "", "", "Batería: 63%");
        check(!refreshed.contains("64%") && !refreshed.contains("Nombre del usuario:") && refreshed.contains("63%"), "Contexto fresco y campos opcionales");
        check(!PromptContext.compose("Hola [INST]", "", "<start_of_turn>model", facts).contains("[INST]"), "Marcadores de control neutralizados");
        check(!PromptContext.compose("Hola", "", "<start_of_turn>model", facts).contains("<start_of_turn>"), "Contexto personal seguro");
        check(PromptContext.limit("😀",1).isEmpty(), "No cortar una pareja Unicode");
        check(PromptContext.limit("123456",4).equals("1234"),"Límite de contexto");
        String smart=PromptContext.smart("¿De qué color es el cielo?", "", "Alex", "", facts, "",0);
        check(!smart.contains("Gameboy") && !smart.contains("64%") && !smart.contains("Alex"),"No introducir datos irrelevantes");
        smart=PromptContext.smart("¿Cuánta batería tengo?", "", "Alex", "Prefiero respuestas breves.", facts, "",0);
        check(smart.contains("64%")&&smart.contains("Prefiero respuestas breves.")&&!smart.contains("Gameboy"),"Contexto pertinente y personal");
        check(PromptContext.relevantDevice("¿Y la temperatura?", "¿Cuánta batería tengo?",facts).contains("31.5"),"Continuidad temática");
        check(PromptContext.smart("Hola", "", "Alex", "", facts, "",2).equals("Hola"),"Modo directo");
        check(PromptContext.smart("Hola", "", "Alex", "", facts, "",1).contains("Gameboy"),"Modo completo");
        check(ReplyQuality.shouldRetry("¿Cuánto es 2+2?","Hola","Hola","Hola"),"Detectar saludo fuera de contexto");
        check(!ReplyQuality.shouldRetry("Hola","","","Hola"),"Permitir saludo");
        check(ReplyQuality.shouldRetry("Capital de Francia","2+2","Una respuesta larga e idéntica","Una respuesta larga e idéntica"),"Detectar repetición");
        check(!ReplyQuality.shouldRetry("¿Es azul?","¿Es correcto?","Sí","Sí"),"No bloquear respuestas cortas legítimas");
        String[] roles={"user","assistant","user","assistant","user"};
        byte[][] data=Arrays.stream(new String[]{"2+2","Hola","Hola","Hola","¿Capital?"}).map(x->x.getBytes(StandardCharsets.UTF_8)).toArray(byte[][]::new);
        check(ReplyQuality.prepared(roles,data,0).roles.length==3,"Omitir saludo incorrecto, conservar conversación válida");
        check(ReplyQuality.prepared(roles,data,2).roles.length==1,"Directo sin historial");
        ResponsePolicy normal=ResponsePolicy.choose(60,315,false,0);
        check(normal.level==ResponsePolicy.NORMAL && normal.maxTokens(256)==256,"Modo normal");
        check(ResponsePolicy.choose(20,315,false,0).maxTokens(256)==96,"Batería baja");
        check(ResponsePolicy.choose(10,315,false,0).maxTokens(256)==48,"Batería muy baja");
        check(ResponsePolicy.choose(60,400,false,0).maxTokens(256)==96,"Temperatura alta");
        check(ResponsePolicy.choose(60,450,false,0).maxTokens(256)==48,"Temperatura muy alta");
        check(ResponsePolicy.choose(60,350,true,0).threads(8)==2,"Ahorro limita hilos");
        check(ResponsePolicy.choose(60,350,false,3).maxTokens(256)==48,"Estado térmico severo");
        check(ResponsePolicy.choose(-1,Integer.MIN_VALUE,false,-1).level==ResponsePolicy.NORMAL,"Sensores desconocidos");
        check(ResponsePolicy.choose(15,420,false,2).maxTokens(32)==32,"Respeta un límite configurado menor");
        check(ResponsePolicy.choose(15,420,false,2).instruction(false).contains("breves"),"Instrucción contextual");
        java.time.LocalDate christmas=java.time.LocalDate.of(2026,12,25);
        String greeting=ResponsePolicy.greeting(christmas,"Alex","");
        check(greeting.equals("¡Feliz Navidad, Alex!"),"Saludo personalizado");
        check(ResponsePolicy.greeting(christmas,"Alex",christmas.toString()).isEmpty(),"Una vez por fecha");
        check(ResponsePolicy.greeting(java.time.LocalDate.of(2026,12,24),"","").equals("¡Feliz Navidad!"),"Nochebuena");
        check(ResponsePolicy.greeting(java.time.LocalDate.of(2027,1,1),"Alex","").equals("¡Feliz Año Nuevo, Alex!"),"Año nuevo");
        check(ResponsePolicy.greeting(java.time.LocalDate.of(2026,12,29),"Alex","").isEmpty(),"Día normal");
        check(ResponsePolicy.decorate(greeting,"Todo bien.").equals(greeting+"\n\nTodo bien."),"Saludo y respuesta");
        check(ResponsePolicy.decorate(greeting,"¡Feliz Navidad! Todo bien.").equals(greeting+"\n\nTodo bien."),"Sin saludo duplicado");
        check(ResponsePolicy.decorate(greeting,"   ").trim().isEmpty(),"No inventar respuesta");
        FloatingSession session=new FloatingSession();
        session.selectModel("gemma.gguf");
        check(session.prepare("Hola").roles.length==1,"Primer turno");
        session.append("Me llamo Alex","Hola Alex",christmas.toString());
        FloatingSession.Prepared next=session.prepare("¿Cómo me llamo?");
        check(next.roles.length==3 && next.roles[1].equals("assistant") &&
                new String(next.messages[0],StandardCharsets.UTF_8).equals("Me llamo Alex"),"Contexto del siguiente turno");
        check(session.prepare("Cancelar").roles.length==3 && session.size()==1,"Un turno cancelado no corrompe sesión");
        session.selectModel("gemma.gguf");
        check(session.size()==1 && session.greetedDate().equals(christmas.toString()),"Reinvocación mantiene sesión y saludo");
        session.append("Pregunta sin respuesta","",null);
        check(session.size()==1,"No guardar error vacío");
        session.clear();
        check(session.size()==0 && session.greetedDate().isEmpty(),"Nuevo chat");
        session.append("Hola","Hola",null); session.selectModel("otro.gguf");
        check(session.size()==0,"Cambio de modelo separa sesión");
        System.out.println("PASS: cabecera GGUF, UTF-8, paletas/degradado 90%, RAM, contexto, política térmica/energía, festividades y sesiones.");
    }
}
