package ar.com.migue.localgguf;
import java.util.Arrays;
import java.util.List;

public final class AppSearchTest {
    static void check(boolean ok,String m){if(!ok)throw new AssertionError(m);}
    static AppSearch.Entry entry(String name,String pkg){return new AppSearch.Entry(name,pkg,"Main");}
    static AppSearch.Entry target(List<AppSearch.Entry> apps,String query){return AppSearch.target(AppSearch.match(apps,query),query,"");}
    public static void main(String[] args){
        AppSearch.Entry whatsapp=entry("WhatsApp","com.example.whats"), maps=entry("Mapas","com.example.maps"),
                camera=entry("Cámara","com.example.camera"), calculator=entry("Calculadora","com.example.calc"),
                chrome=entry("Chrome","com.example.chrome"), photos=entry("Fotos","com.example.photos"),
                duplicate=entry("Fotos","com.example.gallery"), x=entry("X","com.example.x"), business=entry("WhatsApp Business","com.example.business");
        List<AppSearch.Entry> apps=AppSearch.sorted(Arrays.asList(whatsapp,maps,camera,calculator,chrome,photos,duplicate,x,business,whatsapp));
        check(apps.size()==9,"deduplicate same component");
        check(target(apps,"CHRO")==chrome,"case insensitive unique prefix");
        check(target(apps,"camara")==camera,"accent insensitive");
        check(target(apps,"wh")==null && AppSearch.match(apps,"wh").size()==2,"ambiguous prefix needs choice");
        check(target(apps,"whatsapp")==whatsapp,"exact beats prefix");
        check(target(apps,"Fotos")==null,"duplicate exact must be selected");
        check(AppSearch.target(AppSearch.match(apps,"Fotos"),"Fotos",duplicate.key)==duplicate,"explicit selection");
        check(target(apps,"x")==x,"one-character exact");
        check(target(apps,"c")==null,"one-character prefix not auto launched");
        check(target(apps,"¿Cómo funciona WhatsApp?")==null,"normal conversational prompt");
        check(AppSearch.match(apps,"/chat WhatsApp").isEmpty(),"forced chat bypasses matching");
        check(AppSearch.chatText("/chat WhatsApp").equals("WhatsApp"),"forced chat strips command");
        check(AppSearch.match(apps,"WhatsApp\n").isEmpty(),"multiline input not app query");
        check(AppSearch.match(apps,"   ").isEmpty(),"empty input");
        check(AppSearch.display(photos,AppSearch.match(apps,"Fotos")).contains(photos.pkg),"duplicate label distinguishable");
        System.out.println("PASS: lookup, autocomplete, case/accent folding, ambiguity, exact name, explicit selection, command override, duplicate labels.");
    }
}
