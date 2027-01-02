package ar.com.migue.localgguf;

/** Minimo Keyboard v1.66 colors; surfaces are adapted for readable chat text. */
final class UiPalette {
    static final int WHITE = 0xffffffff, BLACK = 0xff000000;
    static final String DEFAULT_ID = "local";
    static final UiPalette[] ALL = {
        p("local", "Local GGUF AMOLED", 0x000000,0x121715,0xedf3ef,0x95e6be,0x95e6be,0x95e6be),
        p("black", "Black AMOLED", 0x000000,0x111111,0xffffff,0xff0000,0xff0000,0x000000),
        p("cloud", "Blanco Nube", 0xf5f5f0,0xffffff,0x191919,0x787878,0x787878,0xf5f5f0),
        p("yellow", "Amarillo Pastel", 0xfff2a6,0xf4d35e,0x372d0a,0xd2a500,0xd2a500,0xfff2a6),
        p("sky", "Azul Cielo", 0x87ceeb,0x5dade2,0x0f232d,0x00bfff,0x00bfff,0x87ceeb),
        p("bubblegum", "Rosa Bubblegum", 0xffb7d5,0xf48fb1,0x2d141e,0xff69a0,0xff69a0,0xffb7d5),
        p("waifu", "Rosa Waifu", 0xff7eb9,0xffa8cd,0x46142d,0xff50a0,0xff50a0,0xff7eb9),
        p("eva", "E.V.A.", 0x6738a0,0x532a87,0xffffff,0xaa64eb,0x6eff50,0x6738a0),
        p("nezuko", "Nezuko", 0x37121c,0xf591be,0x37141e,0xe6465f,0xe6465f,0xf591be),
        p("pumpkin", "Pumpkin", 0xff7518,0xe8520a,0xffffff,0xffaa3c,0xffaa3c,0xff7518),
        p("gray_nardo", "Gray Nardo", 0x8e9492,0x737977,0xffffff,0xb9bfbd,0xb9bfbd,0x8e9492),
        p("olive", "Verde Aceituna", 0x6b7d32,0x556b2f,0xffffff,0xaac350,0xaac350,0x6b7d32),
        p("gameboy", "Verde Gameboy", 0x8aac0f,0x73910c,0x141c05,0xbedc2d,0xbedc2d,0x8aac0f),
        p("xmas", "XMAS", 0x124c2a,0x1c703a,0xffffff,0x37914e,0xd21c2d,0x186937),
        p("ferrari", "Rojo Ferrari", 0xff2800,0xd91e00,0xffffff,0xff694b,0xffd700,0xff2800),
        // For a normal full-screen activity, use opaque equivalents of the IME's
        // translucent surfaces; the floating assistant always fades to transparent.
        p("transparent", "Transparente", 0x141414,0x202020,0xffffff,0xff4646,0xff4646,0x2d2d2d),
        p("blur", "Gradiente", 0x000000,0x191919,0xffffff,0x69beff,0x69beff,0x0c0c0c)
    };
    final String id, name;
    final int background, card, sourceText, accent, enter, swatch;
    final int text, cardText, muted, cardMuted, border, title, error,
            buttonText, stop, stopText, userBubble, userText, modelBubble, modelText;
    private UiPalette(String id, String name, int background, int card, int sourceText,
                      int accent, int enter, int swatch) {
        this.id=id; this.name=name;
        this.background=background; this.card=card; this.sourceText=sourceText;
        this.accent=accent; this.enter=enter; this.swatch=swatch;
        text=legible(sourceText,background);
        cardText=legible(sourceText,card);
        muted=legible(blend(text,background,0.24),background);
        cardMuted=legible(blend(cardText,card,0.23),card);
        border=blend(card,cardText,0.25);
        title=legible(accent,background);
        error=legible(dark(background)?0xffffa59e:0xff8e1111,background);
        buttonText=legible(sourceText,enter);
        stop=dark(background)?0xffffa59e:0xffad1f25;
        stopText=legible(sourceText,stop);
        if (id.equals(DEFAULT_ID)) {
            userBubble=0xff214234; modelBubble=0xff1b2622;
        } else {
            userBubble=blend(card,enter,0.23);
            modelBubble=blend(card,background,0.13);
        }
        userText=legible(sourceText,userBubble);
        modelText=legible(sourceText,modelBubble);
    }
    private static UiPalette p(String id, String name, int bg, int key, int fg, int accent, int enter, int swatch) {
        return new UiPalette(id,name,opaque(bg),opaque(key),opaque(fg),opaque(accent),opaque(enter),opaque(swatch));
    }
    static int opaque(int color) { return color | 0xff000000; }
    static UiPalette get(String id) {
        for (UiPalette p : ALL) if (p.id.equals(id)) return p;
        return ALL[0];
    }
    static int index(String id) {
        for (int i=0;i<ALL.length;i++) if(ALL[i].id.equals(id)) return i;
        return 0;
    }
    static int alpha(int color, int value) { return (color & 0x00ffffff) | (Math.max(0,Math.min(255,value)) << 24); }
    static int blend(int a,int b,double fraction) {
        int r=(int)Math.round(((a>>16)&255)*(1-fraction)+((b>>16)&255)*fraction);
        int g=(int)Math.round(((a>>8)&255)*(1-fraction)+((b>>8)&255)*fraction);
        int bl=(int)Math.round((a&255)*(1-fraction)+(b&255)*fraction);
        return 0xff000000 | (r<<16) | (g<<8) | bl;
    }
    private static double linear(int channel) {
        double v=channel/255.0;
        return v<=0.04045?v/12.92:Math.pow((v+0.055)/1.055,2.4);
    }
    static double luminance(int c) {
        return 0.2126*linear((c>>16)&255)+0.7152*linear((c>>8)&255)+0.0722*linear(c&255);
    }
    static double contrast(int a,int b) {
        double x=luminance(a), y=luminance(b);
        return (Math.max(x,y)+0.05)/(Math.min(x,y)+0.05);
    }
    static boolean dark(int c) { return contrast(WHITE,c)>=contrast(BLACK,c); }
    static int legible(int preferred,int surface) {
        if (contrast(preferred,surface)>=4.5) return preferred;
        return dark(surface)?WHITE:BLACK;
    }
    /** Minimum requested opacity that still keeps text legible over arbitrary wallpaper. */
    static int readableAlpha(int surface,int desired,int... foregrounds){
        for(int a=Math.max(26,Math.min(255,desired));a<=255;a++){
            int darkBase=blend(surface,BLACK,(255-a)/255.0);
            int lightBase=blend(surface,WHITE,(255-a)/255.0);
            boolean readable=true;
            for(int fg:foregrounds){
                if(contrast(fg,darkBase)<4.5 || contrast(fg,lightBase)<4.5 ||
                        (luminance(fg)>luminance(darkBase)&&luminance(fg)<luminance(lightBase))){
                    readable=false;break;
                }
            }
            if(readable)return alpha(surface,a);
        }
        return opaque(surface);
    }
    int[] floatingGradient() {
        // TOP_BOTTOM: 80% transparent (alpha 51/255) to fully opaque.
        return new int[] {alpha(background,51),alpha(background,129),alpha(background,222),alpha(background,255)};
    }
}
