package ar.com.migue.localgguf;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.app.role.RoleManager;
import android.text.InputFilter;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import org.json.*;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int PICK_MODEL = 10, PICK_HOME = 11, PICK_TEAR_IMAGE=76;
    private UiPalette palette = UiPalette.get(UiPalette.DEFAULT_ID);
    private int BG, CARD, BORDER, TEXT, MUTED, ACCENT, ERROR;
    private TextView ramDetail, resourceChip;
    private AppComposer appComposer;
    private boolean resumed, started, homeMode;
    private WidgetShelf widgets;
    private TearLayout tear;
    private static final ExecutorService IMAGE_WORKER=Executors.newSingleThreadExecutor();
    private boolean importingTear;
    private NotificationTicker ticker;
    private LinearLayout frequentRow;
    private HorizontalScrollView frequentStrip;
    private FrameLayout shortcutSlot;
    private boolean statusError;
    private final Runnable ramTick = new Runnable() {
        @Override public void run() {
            if (destroyed || resourceChip == null) return;
            updateRam();
            ui.postDelayed(this, 2000);
        }
    };
    private static final int HISTORY_LIMIT = 100;
    private static final ExecutorService WORKER = ModelRuntime.WORKER;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ArrayList<Message> messages = new ArrayList<>();
    private SharedPreferences prefs;
    private ModelStore store;
    private ChatSettings settings;
    private File selected;
    private boolean modelSelected, busy, generating, destroyed;
    private ModelRuntime.Request activeRequest;
    private TextView status, send, settingsButton;
    private ProgressBar progress;
    private TailScrollView scroll;
    private LinearLayout chat;
    private EditText input;

    static final class Message {
        final String role;
        String text;
        Message(String role, String text) { this.role = role; this.text = text; }
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("localgguf", MODE_PRIVATE);
        settings = new ChatSettings(prefs);
        store = new ModelStore(this);
        if (isAssist(getIntent())) {
            // Compatibility with installations that still point at the old component.
            launchFloatingAssistant();
            finish();
            return;
        }
        homeMode=isHomeIntent(getIntent());
        applyPalette(UiPalette.get(settings.palette));
        buildUi();
        File last = ModelSelection.resolve(store,prefs);
        if (last != null) activate(last);
        else setStatus("", false);
        if(isWindow())acceptDraft(getIntent());
        showHomeContent();
    }

    protected boolean isWindow(){return false;}
    protected String currentDraft(){return input==null?"":input.getText().toString();}
    private void acceptDraft(Intent intent){
        if(intent==null||input==null||generating||!intent.hasExtra(WindowMode.DRAFT))return;
        String draft=intent.getStringExtra(WindowMode.DRAFT);
        if(draft!=null&&!draft.isEmpty()){input.setText(draft);input.setSelection(input.length());}
    }
    protected boolean hasCustomDragHandle(){return false;}
    protected void configureWindowHeader(View handle){}
    private void showHomeContent(){if(scroll!=null)scroll.followLatest();}

    private boolean isAssist(Intent i) {
        return i != null && Intent.ACTION_ASSIST.equals(i.getAction());
    }

    private void launchFloatingAssistant() {
        Intent intent = new Intent(this, AssistActivity.class).setAction(Intent.ACTION_ASSIST)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(intent);
        overridePendingTransition(0, 0);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (isAssist(intent)) {
            launchFloatingAssistant();
        } else {
            homeMode=isHomeIntent(intent);
            if(isWindow())acceptDraft(intent);
            setIntent(new Intent(this, getClass()).setAction(Intent.ACTION_MAIN)
                    .addCategory(homeMode?Intent.CATEGORY_HOME:Intent.CATEGORY_LAUNCHER));
            if(homeMode&&!generating)showHomeContent();
        }
    }

    private boolean isHomeIntent(Intent i) {
        return i!=null && i.hasCategory(Intent.CATEGORY_HOME);
    }
    private boolean isDefaultHome() {
        try {
            if(Build.VERSION.SDK_INT>=29) {
                RoleManager rm=getSystemService(RoleManager.class);
                if(rm!=null&&rm.isRoleAvailable(RoleManager.ROLE_HOME))return rm.isRoleHeld(RoleManager.ROLE_HOME);
            }
            android.content.pm.ResolveInfo ri=getPackageManager().resolveActivity(
                    new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                    android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
            return ri!=null&&ri.activityInfo!=null&&getPackageName().equals(ri.activityInfo.packageName);
        }catch(RuntimeException ex){return false;}
    }
    private void chooseDefaultHome(){
        if(Build.VERSION.SDK_INT>=29&&!isDefaultHome()){
            try{
                RoleManager rm=getSystemService(RoleManager.class);
                if(rm!=null&&rm.isRoleAvailable(RoleManager.ROLE_HOME)){
                    startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME),PICK_HOME);
                    return;
                }
            }catch(RuntimeException ignored){}
        }
        for(String action:new String[]{Settings.ACTION_HOME_SETTINGS,Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS,Settings.ACTION_SETTINGS}){
            try{startActivity(new Intent(action));return;}
            catch(ActivityNotFoundException|SecurityException ignored){}
        }
        RoundedMenus.builder(this,palette).setTitle("Launcher de Android")
                .setMessage("Abrí Ajustes > Aplicaciones predeterminadas > Aplicación de inicio y elegí Local GGUF.")
                .setPositiveButton("Cerrar",null).show();
    }
    private String assistantStatus() {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                RoleManager role = getSystemService(RoleManager.class);
                String name = "android.app.role.ASSISTANT";
                if (role != null && role.isRoleAvailable(name) && role.isRoleHeld(name)) {
                    return "Local GGUF es tu asistente predeterminado.";
                }
            } catch (RuntimeException ignored) { }
        }
        return "Elegí Local GGUF en las aplicaciones predeterminadas de Android.";
    }

    private void openAssistantSettings() {
        // Assistant role is managed by Settings (it is not requestable via RoleManager
        // on AOSP). Ask the user to select it; never change secure settings directly.
        for (String action : new String[]{
                Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS,
                Settings.ACTION_VOICE_INPUT_SETTINGS,
                Settings.ACTION_SETTINGS}) {
            try { startActivity(new Intent(action)); return; }
            catch (ActivityNotFoundException | SecurityException ignored) { }
        }
        RoundedMenus.builder(this,palette).setTitle("Asistente de Android")
                .setMessage("Abrí Ajustes > Aplicaciones > Aplicaciones predeterminadas > Asistente digital y seleccioná Local GGUF.")
                .setPositiveButton("Cerrar", null).show();
    }

    private void showAssistantSettings() {
        RoundedMenus.builder(this,palette).setTitle("Asistente de Android")
                .setMessage(assistantStatus() + "\n\nRuta habitual: Ajustes > Aplicaciones > Aplicaciones predeterminadas > Asistente digital. "
                    + "Luego invocalo con el gesto o botón de asistencia de tu teléfono. Aparecerá un campo de texto flotante que se expande al enviar. Si actualizaste desde 0.2.0, volvé a elegir Local GGUF como asistente. No accede al contenido de otras aplicaciones.")
                .setPositiveButton("Abrir configuración", (d,w) -> openAssistantSettings())
                .setNeutralButton("Probar", (d,w) -> launchFloatingAssistant())
                .setNegativeButton("Cerrar", null).show();
    }

    private String version() {
        try {
            String value = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            return value == null ? "0.18.0" : value;
        } catch (Exception ignored) { return "0.18.0"; }
    }

    private void applyPalette(UiPalette chosen) {
        palette=chosen; BG=chosen.background; CARD=chosen.card; BORDER=chosen.border;
        TEXT=chosen.text; MUTED=chosen.muted; ACCENT=chosen.enter; ERROR=chosen.error;
        if(!isWindow())getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        getWindow().setStatusBarColor(UiPalette.readableAlpha(BG,220,TEXT));
        getWindow().setNavigationBarColor(UiPalette.readableAlpha(BG,220,TEXT));
        int flags=getWindow().getDecorView().getSystemUiVisibility();
        int light=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        getWindow().getDecorView().setSystemUiVisibility(UiPalette.dark(BG)?flags&~light:flags|light);
    }

    private void applyPaletteToExistingChat() {
        String state=status.getText().toString(), draft=input.getText().toString();
        boolean error=statusError;
        applyPalette(UiPalette.get(settings.palette));
        buildUi();
        input.setText(draft); input.setSelection(draft.length());
        setStatus(state,error); updateRam();
    }

    private void updateRam() {
        if(resourceChip==null)return;
        ResourceMeter.Reading reading=ResourceMeter.read(this);
        ResourceMeter.show(resourceChip,reading);
        if(ramDetail==null)return;
        RamSnapshot m=reading.ram;
        if(m.total<=0){ramDetail.setText("RAM no disponible");return;}
        ramDetail.setText("RAM total: "+ModelStore.prettySize(m.total)
                +"\nRAM usada (estimada): "+ModelStore.prettySize(m.used)+" ("+m.percent()+"%)"
                +"\nRAM disponible: "+ModelStore.prettySize(m.available)
                +"\nModelo en RAM: "+(reading.modelLoaded?"Cargado (M)":"No cargado (M—)")
                +"\n"+ModelRuntime.memoryStatus()
                +"\nTemperatura de batería: "+ResourceMeter.temperature(reading.batteryTenths)
                +"\nAlmacenamiento interno libre: "+ResourceMeter.size(reading.diskAvailable)
                +(m.low?"\nAndroid indica memoria baja.":""));
    }

    private int dp(float n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private GradientDrawable shape(int fill, int radius, int stroke) {
        GradientDrawable d = new GradientDrawable();
        int translucent;
        if(fill==CARD)translucent=UiPalette.readableAlpha(fill,210,palette.cardText,palette.cardMuted);
        else if(fill==BG)translucent=UiPalette.readableAlpha(fill,190,TEXT,MUTED,palette.title,ERROR);
        else translucent=UiPalette.readableAlpha(fill,214,fill==palette.enter?palette.buttonText:UiPalette.legible(palette.sourceText,fill));
        d.setColor(translucent); d.setCornerRadius(dp(radius));
        if (stroke != 0) d.setStroke(dp(1), stroke);
        return d;
    }
    private TextView text(String value, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value); t.setTextSize(sp); t.setTextColor(color);
        t.setFontFeatureSettings("kern");
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }
    private TextView button(String label, boolean primary, Runnable click) {
        TextView b = text(label, 14, primary ? palette.buttonText : palette.cardText, true);
        b.setGravity(Gravity.CENTER); b.setMinHeight(dp(48));
        b.setPadding(dp(12), dp(8), dp(12), dp(8));
        b.setBackground(shape(primary ? ACCENT : CARD, 14, primary ? 0 : BORDER));
        b.setClickable(true); b.setFocusable(true); b.setOnClickListener(v -> click.run());
        return b;
    }
    private LinearLayout vertical() {
        LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); return v;
    }
    private LinearLayout horizontal() {
        LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.HORIZONTAL);
        v.setGravity(Gravity.CENTER_VERTICAL); return v;
    }
    private void addSpace(LinearLayout parent, int amount) {
        View v = new View(this);
        parent.addView(v, parent.getOrientation() == LinearLayout.VERTICAL ?
                new LinearLayout.LayoutParams(1, dp(amount)) : new LinearLayout.LayoutParams(dp(amount), 1));
    }
    private void buildUi() {
        if(tear!=null){tear.reset();tear=null;}
        if(appComposer!=null){appComposer.close();appComposer=null;}
        if(widgets!=null){widgets.close();widgets=null;}
        if(ticker!=null){ticker.close();ticker=null;}
        shortcutSlot=null;frequentRow=null;frequentStrip=null;
        GradientDrawable gradient=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,palette.floatingGradient());
        if(isWindow())gradient.setCornerRadius(dp(22));
        // Single minimal header: ticker occupies the former title slot.
        LinearLayout heading=horizontal();
        FrameLayout leading=new FrameLayout(this);
        leading.setMinimumHeight(dp(48));
        if(!isWindow()){
            ticker=new NotificationTicker(this,palette);
            leading.addView(ticker,new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER_VERTICAL));
        }else if(hasCustomDragHandle()){
            // Keep the fallback floating window draggable without showing a title.
            View grip=new View(this);
            GradientDrawable handle=new GradientDrawable();
            handle.setCornerRadius(dp(3));
            handle.setColor(UiPalette.alpha(TEXT,180));
            grip.setBackground(handle);
            leading.addView(grip,new FrameLayout.LayoutParams(dp(38),dp(4),Gravity.CENTER));
            configureWindowHeader(leading);
        }
        heading.addView(leading,new LinearLayout.LayoutParams(0,-2,1f));
        if(isWindow()){
            TextView close=button("×",false,this::finish);
            close.setContentDescription("Cerrar ventana");
            close.setTextSize(22);close.setPadding(0,0,0,0);
            heading.addView(close,new LinearLayout.LayoutParams(dp(44),dp(44)));
            addSpace(heading,3);
        }
        // A borderless vertical ellipsis has a discreet visual footprint but
        // retains an accessible 48 dp touch target and subtle press feedback.
        settingsButton=text("⋮",26,TEXT,true);
        settingsButton.setGravity(Gravity.CENTER);
        settingsButton.setIncludeFontPadding(false);
        settingsButton.setPadding(0,0,0,0);
        settingsButton.setShadowLayer(dp(2),0,dp(.5f),UiPalette.dark(BG)?Color.BLACK:Color.WHITE);
        GradientDrawable touchMask=new GradientDrawable();
        touchMask.setColor(Color.WHITE);touchMask.setCornerRadius(dp(24));
        settingsButton.setBackground(new android.graphics.drawable.RippleDrawable(
                ColorStateList.valueOf(UiPalette.alpha(TEXT,38)),null,touchMask));
        settingsButton.setClickable(true);settingsButton.setFocusable(true);
        settingsButton.setContentDescription("Ajustes y herramientas");
        settingsButton.setOnClickListener(v->showQuickMenu());
        if(!isWindow()){
            settingsButton.setOnLongClickListener(v->{WindowMode.open(this,currentDraft());return true;});
            settingsButton.setContentDescription("Ajustes y herramientas; mantené pulsado para abrir una ventana de chat");
        }
        heading.addView(settingsButton,new LinearLayout.LayoutParams(dp(48),dp(48)));
        LinearLayout replyPane=vertical();
        scroll=new TailScrollView(this);
        scroll.setFillViewport(false);scroll.setVerticalScrollBarEnabled(true);
        chat=vertical();chat.setPadding(0,dp(6),0,dp(5));
        scroll.addView(chat,new ScrollView.LayoutParams(-1,-2));
        replyPane.addView(scroll,new LinearLayout.LayoutParams(-1,0,1f));
        if(!isWindow()){
            widgets=new WidgetShelf(this,palette);
            if(started)widgets.start();
        }
        status=text("",12,TEXT,false);status.setMaxLines(3);status.setVisibility(View.GONE);
        status.setShadowLayer(dp(2),0,dp(.5f),UiPalette.dark(BG)?Color.BLACK:Color.WHITE);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);progress.setIndeterminateTintList(ColorStateList.valueOf(ACCENT));
        progress.setVisibility(View.GONE);
        replyPane.addView(status,new LinearLayout.LayoutParams(-1,-2));
        replyPane.addView(progress,new LinearLayout.LayoutParams(-1,dp(3)));
        renderHistory();

        LinearLayout footer=vertical();
        // Readings sit just above the prompt, independent of the model.
        resourceChip=text("",11,palette.cardText,true);
        resourceChip.setGravity(Gravity.CENTER);resourceChip.setPadding(dp(10),dp(4),dp(10),dp(4));
        resourceChip.setMaxLines(2);resourceChip.setBackground(shape(CARD,13,BORDER));
        LinearLayout.LayoutParams resourceLp=new LinearLayout.LayoutParams(-2,-2);
        resourceLp.gravity=Gravity.END;resourceLp.bottomMargin=dp(3);footer.addView(resourceChip,resourceLp);
        shortcutSlot=new FrameLayout(this);
        if(!isWindow()){
            frequentStrip=new HorizontalScrollView(this);
            frequentStrip.setHorizontalScrollBarEnabled(false);frequentStrip.setFillViewport(false);
            frequentStrip.setOverScrollMode(View.OVER_SCROLL_NEVER);
            frequentRow=horizontal();frequentRow.setGravity(Gravity.CENTER_VERTICAL);
            frequentStrip.addView(frequentRow,new FrameLayout.LayoutParams(-2,-1));
            shortcutSlot.addView(frequentStrip,new FrameLayout.LayoutParams(-1,-1));
            frequentStrip.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if(r-l!=or-ol)sizeFrequent();});
        }
        LinearLayout composer = horizontal();
        composer.setBackground(shape(CARD, 18, BORDER)); composer.setPadding(dp(8), dp(5), dp(5), dp(5));
        input = new EditText(this);
        input.setTextColor(palette.cardText); input.setHintTextColor(palette.cardMuted); input.setTextSize(16);
        input.setHint("App o mensaje…"); input.setBackgroundColor(Color.TRANSPARENT);
        input.setPadding(dp(8), dp(8), dp(8), dp(8)); input.setMinHeight(dp(48));
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEND);
        input.setOnEditorActionListener((v, action, event) -> {
            if (action == android.view.inputmethod.EditorInfo.IME_ACTION_SEND ||
                    (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER && event.getAction() == KeyEvent.ACTION_DOWN && !event.isShiftPressed())) {
                sendOrStop(); return true;
            }
            return false;
        });
        input.setHorizontallyScrolling(false); input.setMaxLines(4); input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(16000)});
        input.setOnKeyListener((v,key,event)->{
            if((key!=KeyEvent.KEYCODE_ENTER&&key!=KeyEvent.KEYCODE_NUMPAD_ENTER)||event.isShiftPressed()) return false;
            if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)sendOrStop();
            return true;
        });
        TextView appsButton=button("⋯",false,()->{if(!generating&&appComposer!=null)appComposer.choose(false);});
        appsButton.setContentDescription("Ver aplicaciones instaladas");appsButton.setTextSize(22);appsButton.setMinWidth(dp(44));appsButton.setPadding(dp(7),0,dp(7),0);
        composer.addView(appsButton,new LinearLayout.LayoutParams(-2,-2));
        composer.addView(input, new LinearLayout.LayoutParams(0, -2, 1f));
        send = button("↑", true, this::sendOrStop);
        send.setTextSize(23);send.setPadding(0,0,0,0);
        send.setMinWidth(dp(48));
        send.setOnLongClickListener(v->{openFloatingFromComposer();return true;});
        composer.addView(send, new LinearLayout.LayoutParams(-2, -2));
        appComposer=new AppComposer(this,input,palette,this::updateComposerControls);
        appComposer.setMenuAnchor(appsButton);
        appComposer.setFloatingOpened(()->{
            if(!generating){input.setText("");hideComposerKeyboard();setStatus("",false);}
        });
        if(frequentRow!=null)appComposer.setRankingChanged(this::showFrequent);
        shortcutSlot.addView(appComposer.view(),new FrameLayout.LayoutParams(-1,-1));
        footer.addView(shortcutSlot,new LinearLayout.LayoutParams(-1,dp(40)));
        footer.addView(composer);
        PinnedLayout root=new PinnedLayout(this,heading,replyPane,widgets,footer);
        root.setBackground(gradient);
        root.setPadding(dp(12),dp(8),dp(12),dp(8));
        if(isWindow())setContentView(root);
        else {
            tear=new TearLayout(this,root,replyPane,heading,footer,BG);
            setContentView(tear);
        }
        root.setFocusableInTouchMode(true);root.requestFocus();
        syncShortcuts();
        if(resumed){appComposer.resume();if(ticker!=null)ticker.resume();}
        updateControls(); updateRam();
    }

    private void showFrequent(){
        if(frequentRow==null)return;
        frequentRow.removeAllViews();
        AppUsage.Ranking ranking=appComposer==null?new AppUsage.Ranking(Collections.emptyList(),false):appComposer.ranking();
        for(AppSearch.Entry e:ranking.apps){
            TextView name=text(e.label,13,palette.cardText,true);
            name.setGravity(Gravity.CENTER);name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            name.setPadding(dp(8),0,dp(8),0);
            name.setBackground(shape(CARD,18,BORDER));
            name.setContentDescription("Abrir "+e.label+"; mantené pulsado para ventana flotante");
            name.setClickable(true);name.setFocusable(true);
            name.setOnClickListener(v->{if(appComposer!=null&&appComposer.launch(e)){if(!generating){input.setText("");hideComposerKeyboard();setStatus("",false);}}else setStatus("No se pudo abrir "+e.label,true);});
            name.setOnLongClickListener(v->{if(appComposer!=null)appComposer.launchFloating(e);return true;});
            // Horizontal gestures here belong to the scroll strip, not to row actions.
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(100),dp(34));
            lp.leftMargin=dp(2);lp.rightMargin=dp(2);frequentRow.addView(name,lp);
        }
        sizeFrequent();if(frequentStrip!=null)frequentStrip.scrollTo(0,0);
        syncShortcuts();
    }
    private void sizeFrequent(){
        if(frequentRow==null||frequentStrip==null)return;
        int width=frequentStrip.getWidth()>0?frequentStrip.getWidth():Math.max(dp(90),getResources().getDisplayMetrics().widthPixels-dp(24));
        int cell=AppMenuGeometry.itemWidth(width,dp(2));
        for(int i=0;i<frequentRow.getChildCount();i++){
            View child=frequentRow.getChildAt(i);ViewGroup.LayoutParams lp=child.getLayoutParams();
            if(lp.width!=cell){lp.width=cell;child.setLayoutParams(lp);}
        }
    }
    private void syncShortcuts(){
        if(shortcutSlot==null)return;
        boolean matches=appComposer!=null&&appComposer.visible();
        boolean frequent=frequentRow!=null&&frequentRow.getChildCount()>0;
        if(frequentStrip!=null)frequentStrip.setVisibility(!matches&&frequent?View.VISIBLE:View.GONE);
        shortcutSlot.setVisibility(matches||frequent?View.VISIBLE:View.GONE);
    }
    private void showUsageSettings(){
        RoundedMenus.builder(this,palette).setTitle("Aplicaciones más usadas")
                .setMessage("Android puede conceder a Local GGUF acceso a estadísticas de uso. Se utiliza localmente para ordenar las apps por tiempo en primer plano durante los últimos siete días. Sin permiso, se cuentan solo las aperturas desde Local GGUF. No se envían datos al modelo ni a Internet.")
                .setPositiveButton("Abrir ajustes",(d,w)->AppUsage.openSettings(this)).setNegativeButton("Cancelar",null).show();
    }

    private void post(Runnable action) { ui.post(() -> { if (!destroyed) action.run(); }); }
    private void setStatus(String value, boolean error) {
        statusError=error; status.setText(value); status.setTextColor(error ? ERROR : TEXT);
        status.setVisibility(value.isEmpty()?View.GONE:View.VISIBLE);
    }
    private void enabled(TextView v, boolean value) { v.setEnabled(value); v.setAlpha(value ? 1f : .45f); }
    private void updateControls() {
        enabled(settingsButton,!busy);
        updateComposerControls();
        progress.setVisibility(busy ? View.VISIBLE : View.GONE);
    }
    private void updateComposerControls(){
        if(send==null||input==null)return;
        AppSearch.Entry app=appComposer==null?null:appComposer.target();
        boolean matches=appComposer!=null&&appComposer.hasMatches();
        enabled(send,true);
        send.setText(generating?"■":app!=null?"↗":matches?"…":"↑");
        send.setContentDescription((generating?"Detener":app!=null?"Abrir "+app.label:matches?"Elegir aplicación":"Enviar mensaje")+"; mantené pulsado para ventana flotante");
        send.setBackground(shape(generating ? palette.stop : ACCENT, 14, 0));
        send.setTextColor(generating ? palette.stopText : palette.buttonText);
        input.setEnabled(!generating);
        syncShortcuts();
    }
    private void hideComposerKeyboard(){
        ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(input.getWindowToken(),0);
        input.clearFocus();
    }

    private void openFloatingFromComposer(){
        if(generating){Toast.makeText(this,"Esperá a que termine la respuesta.",Toast.LENGTH_SHORT).show();return;}
        AppSearch.Entry target=appComposer==null?null:appComposer.target();
        if(target!=null){appComposer.launchFloating(target);return;}
        if(appComposer!=null&&appComposer.hasMatches()){appComposer.choose(true,true);return;}
        if(appComposer!=null&&appComposer.isLoading()&&!currentDraft().trim().isEmpty()&&!AppSearch.forceChat(currentDraft())){
            Toast.makeText(this,"Buscando aplicaciones…",Toast.LENGTH_SHORT).show();return;
        }
        if(!isWindow()){hideComposerKeyboard();WindowMode.open(this,currentDraft());}
        else Toast.makeText(this,"Ya estás en una ventana.",Toast.LENGTH_SHORT).show();
    }

    private void showQuickMenu(){
        if(busy)return;
        ArrayList<String> labels=new ArrayList<>();
        ArrayList<Runnable> actions=new ArrayList<>();
        labels.add(selected==null?"Modelos GGUF":"Modelos GGUF · "+selected.getName());actions.add(this::showModels);
        labels.add("Nuevo chat");actions.add(this::clearChat);
        if(widgets!=null){labels.add("Widgets");actions.add(widgets::showMenu);}
        if(!isWindow()){labels.add(NotificationFeed.granted(this)?"Notificaciones":"Notificaciones · Autorizar acceso");actions.add(this::showNotificationSettings);}
        if(!isWindow()){labels.add("Imagen del rasgado");actions.add(this::showTearSettings);}
        if(!isWindow()){labels.add("Abrir ventana flotante");actions.add(()->WindowMode.open(this,currentDraft()));}
        labels.add("Aplicaciones ocultas");actions.add(()->{if(appComposer!=null)ui.post(()->{if(appComposer!=null)appComposer.showHidden();});});
        labels.add("Ajustes avanzados");actions.add(this::showSettings);
        RoundedMenus.builder(this,palette).setTitle("Ajustes")
                .setItems(labels.toArray(new String[0]),(d,i)->actions.get(i).run())
                .setNegativeButton("Cerrar",null).show();
    }

    private void showNotificationSettings(){
        LinearLayout box=vertical();
        box.setPadding(dp(22),dp(8),dp(22),dp(8));
        TextView explanation=text("El ticker muestra notificaciones activas sobre los widgets. Requiere autorizar el acceso en Android. Los avisos no se guardan ni se envían al modelo.",14,palette.cardText,false);
        box.addView(explanation);
        addSpace(box,12);
        Switch visible=new Switch(this);
        visible.setText("Mostrar ticker");visible.setTextColor(palette.cardText);
        visible.setChecked(NotificationFeed.enabled(this));
        box.addView(visible,new LinearLayout.LayoutParams(-1,dp(48)));
        Switch previews=new Switch(this);
        previews.setText("Mostrar texto de las notificaciones");previews.setTextColor(palette.cardText);
        previews.setChecked(NotificationFeed.previews(this));
        box.addView(previews,new LinearLayout.LayoutParams(-1,dp(52)));
        box.addView(text(NotificationFeed.granted(this)?(NotificationTickerService.isConnected()?"Acceso autorizado y servicio conectado.":"Acceso autorizado; esperando al servicio de Android."):"Acceso todavía no autorizado.",12,palette.cardMuted,false));
        RoundedMenus.builder(this,palette).setTitle("Notificaciones")
                .setView(box)
                .setNegativeButton("Cancelar",null)
                .setNeutralButton(NotificationFeed.granted(this)?"Gestionar acceso":"Autorizar acceso",(d,w)->{
                    NotificationFeed.settings(this,visible.isChecked(),previews.isChecked());
                    NotificationFeed.openAccess(this);
                })
                .setPositiveButton("Guardar",(d,w)->{
                    NotificationFeed.settings(this,visible.isChecked(),previews.isChecked());
                    if(ticker!=null)ticker.refresh();
                }).show();
    }

    private void showTearSettings(){
        if(isWindow()||importingTear)return;
        RoundedMenus.builder(this,palette).setTitle("Imagen del rasgado")
                .setMessage((TearBackdrop.customized(this)?"Imagen personalizada":"Paisaje integrado")+
                        "\nDeslizá horizontalmente en el área de conversación de la pantalla principal. La abertura sigue tu dedo y se repara al soltarlo en 650 ms.")
                .setPositiveButton("Cambiar imagen",(d,w)->pickTearImage())
                .setNeutralButton("Restaurar",(d,w)->{
                    TearBackdrop.reset(this);
                    if(tear!=null)tear.invalidateImage();
                    Toast.makeText(this,"Imagen original restaurada",Toast.LENGTH_SHORT).show();
                }).setNegativeButton("Cerrar",null).show();
    }
    private void pickTearImage(){
        Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*")
                .addCategory(Intent.CATEGORY_OPENABLE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{startActivityForResult(pick,PICK_TEAR_IMAGE);}
        catch(ActivityNotFoundException ex){Toast.makeText(this,"No hay selector de imágenes",Toast.LENGTH_SHORT).show();}
    }
    private void importTear(Uri uri){
        if(importingTear)return;importingTear=true;
        Toast.makeText(this,"Guardando imagen…",Toast.LENGTH_SHORT).show();
        final android.content.Context context=getApplicationContext();
        IMAGE_WORKER.execute(()->{
            try{
                TearBackdrop.importImage(context,uri);
                post(()->{importingTear=false;if(tear!=null)tear.invalidateImage();
                    Toast.makeText(this,"Imagen del rasgado guardada",Toast.LENGTH_SHORT).show();});
            }catch(Exception ex){
                android.util.Log.w("LocalGGUF","Error importando fondo del rasgado",ex);
                post(()->{importingTear=false;Toast.makeText(this,message(ex),Toast.LENGTH_LONG).show();});
            }
        });
    }
    private void pickModel() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        pick.setType("*/*"); pick.addCategory(Intent.CATEGORY_OPENABLE);
        try { startActivityForResult(pick, PICK_MODEL); }
        catch (ActivityNotFoundException ex) { setStatus("No hay selector de archivos instalado.", true); }
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if(request==PICK_TEAR_IMAGE){
            if(result==RESULT_OK&&data!=null&&data.getData()!=null)importTear(data.getData());
            return;
        }
        if(widgets!=null&&widgets.result(request,result,data))return;
        if(request==PICK_HOME){setStatus(isDefaultHome()?"Local GGUF es tu launcher predeterminado":"Launcher sin cambios",false);return;}
        if (request != PICK_MODEL || result != RESULT_OK || data == null || data.getData() == null || busy) return;
        Uri uri = data.getData();
        busy = true; updateControls(); setStatus("Importando GGUF…", false);
        WORKER.execute(() -> {
            try {
                File file = store.importFile(uri, label -> post(() -> setStatus(label, false)));
                post(() -> activate(file));
            } catch (Exception ex) {
                android.util.Log.e("LocalGGUF", "Error importando modelo", ex);
                post(() -> { busy = false; setStatus(message(ex), true); updateControls(); });
            }
        });
    }

    /** Select metadata only: do not load native weights while acting as HOME. */
    private void activate(File file) {
        if(modelSelected&&selected!=null){saveHistory();if(!selected.equals(file))ModelRuntime.releaseWhenIdle();}
        selected=file;modelSelected=true;busy=false;generating=false;
        prefs.edit().putString("selected",file.getName()).apply();
        FloatingSession.INSTANCE.selectModel(file.getName());
        loadHistory();scroll.followLatest();renderHistory();
        setStatus("",false);updateControls();
    }

    private void showModels() {
        File[] files = store.list();
        if (files.length == 0) {
            RoundedMenus.builder(this,palette).setTitle("Modelos locales").setMessage("Todavía no hay archivos importados.")
                    .setPositiveButton("Importar", (d,w) -> pickModel()).setNegativeButton("Cerrar", null).show();
            return;
        }
        String[] labels = new String[files.length];
        for (int i=0; i<files.length; i++) labels[i] = files[i].getName() + "\n" + ModelStore.prettySize(files[i].length());
        RoundedMenus.builder(this,palette).setTitle("Modelos locales")
                .setItems(labels, (dialog, which) -> {
                    File file = files[which];
                    RoundedMenus.builder(this,palette).setTitle(file.getName()).setItems(new String[]{"Seleccionar", "Eliminar del dispositivo"},
                        (d, action) -> { if (action == 0) activate(file); else confirmDelete(file); }).show();
                }).setPositiveButton("Importar", (d,w) -> pickModel())
                .setNegativeButton("Cerrar", null).show();
    }

    private void confirmDelete(File file) {
        RoundedMenus.builder(this,palette).setTitle("¿Eliminar modelo?")
                .setMessage("Se eliminará la copia importada y su conversación. El archivo original no se modifica.")
                .setNegativeButton("Cancelar", null).setPositiveButton("Eliminar", (d,w) -> {
                    boolean active = file.equals(selected);
                    busy = true; updateControls();
                    WORKER.execute(() -> {
                        try {
                            ModelRuntime.unloadIf(file);
                            boolean ok = file.delete();
                            post(() -> {
                                busy = false;
                                if (active && ok) {
                                    modelSelected = false; selected = null; messages.clear(); renderHistory();
                                    prefs.edit().remove("selected").apply();
                                }
                                if (ok) {
                                    ModelSelection.forget(prefs,file);
                                    prefs.edit().remove("chat_"+file.getName()).remove("holiday_"+file.getName()).remove("window_chat_"+file.getName()).remove("window_holiday_"+file.getName()).apply();
                                    FloatingSession.INSTANCE.clearIfModel(file.getName());
                                }
                                setStatus(ok ? "Modelo eliminado" : "No se pudo eliminar el archivo.", !ok);
                                updateControls();
                            });
                        } catch (Throwable e) {
                            post(() -> { busy = false; setStatus(message(e), true); updateControls(); });
                        }
                    });
                }).show();
    }

    private void sendOrStop() {
        if (generating) {
            if (activeRequest != null) activeRequest.cancel();
            setStatus("Deteniendo generación…", false);
            return;
        }
        String draftText=input.getText().toString().trim().replace("\u0000","");
        if(draftText.isEmpty())return;
        if(appComposer!=null) {
            AppSearch.Entry app=appComposer.target();
            if(app!=null){
                if(appComposer.launch(app)){
                    input.setText("");hideComposerKeyboard();setStatus("",false);
                }else setStatus("No se pudo abrir "+app.label+". Probá de nuevo.",true);
                return;
            }
            if(appComposer.hasMatches()){appComposer.choose(true);return;}
            if(appComposer.isLoading()&&!AppSearch.forceChat(draftText)){setStatus("Buscando apps… Volvé a enviar en un instante.",false);return;}
        }
        String prompt=AppSearch.chatText(draftText);
        if(prompt.isEmpty())return;
        if(busy){setStatus("El modelo todavía se está preparando.",false);return;}
        File current=ModelSelection.resolve(store,prefs);
        if(current!=null&&!current.equals(selected))activate(current);
        if(!modelSelected||selected==null||!selected.isFile()){setStatus("No hay una app coincidente. Importá un modelo GGUF para chatear.",false);return;}
        // Cap persisted history by removing complete old turns.
        while (messages.size() >= HISTORY_LIMIT) { messages.remove(0); messages.remove(0); }
        messages.add(new Message("user", prompt));
        String[] roles = new String[messages.size()];
        byte[][] content = new byte[messages.size()][];
        for (int i = 0; i < messages.size(); i++) {
            Message m = messages.get(i);
            roles[i] = m.role;
            content[i] = (m.role.equals("user") ? PromptContext.safe(m.text) : m.text).getBytes(StandardCharsets.UTF_8);
        }
        // Enrich only the latest user turn; live device facts are never added to saved chat history.
        final DeviceContext.Reading device = DeviceContext.read(this, settings.palette);
        final ResponsePolicy policy = device.policy;
        final String greeting = ResponsePolicy.greeting(device.date, settings.userName,
                prefs.getString(holidayKey(selected), ""));
        final String priorQuestion = ReplyQuality.prior(content,-3), priorAnswer = ReplyQuality.prior(content,-2);
        final String recovery = device.recovery(settings,prompt,priorQuestion,!greeting.isEmpty());
        final int mode = settings.contextMode;
        content[content.length - 1] = device.enrich(settings, prompt, priorQuestion, !greeting.isEmpty()).getBytes(StandardCharsets.UTF_8);
        Message answer = new Message("assistant", "");
        messages.add(answer);
        scroll.followLatest();
        renderHistory();
        TextView answerView = (TextView) chat.getChildAt(chat.getChildCount()-1).findViewWithTag("body");
        answerView.setText("Preparando respuesta…");
        input.setText(""); input.clearFocus();
        ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(input.getWindowToken(), 0);
        final ModelRuntime.Request request = new ModelRuntime.Request();
        final File modelFile = selected;
        activeRequest = request;
        generating = true; busy = true; updateControls();
        setStatus(policy.level == ResponsePolicy.NORMAL ? "Preparando modelo y consulta…" : policy.label()+" · Procesando", false);
        final int ctx=settings.context, max=policy.maxTokens(settings.maxTokens), threads=policy.threads(settings.threads);
        final float temp=settings.temperature; final String tmpl=settings.template;
        WORKER.execute(() -> {
            ChatInference.Result result = ChatInference.generate(request,modelFile,roles,content,tmpl,ctx,max,threads,temp,
                    mode,prompt,priorQuestion,priorAnswer,recovery,(raw,retry)->{
                String snapshot=ResponsePolicy.decorate(greeting,raw);
                post(()->{
                    if (retry && raw.isEmpty()) {
                        answer.text=""; answerView.setText("Reformulando consulta…");
                        setStatus("Respuesta repetida · Reformulando",false);
                    } else if(!snapshot.trim().isEmpty()) {
                        answer.text=snapshot; answerView.setText(snapshot);
                        answerView.setTextColor(palette.modelText); scrollBottom();
                        setStatus(retry?"Generando consulta reformulada…":
                                policy.level==ResponsePolicy.NORMAL?"Generando respuesta…":policy.label()+" · Generando",false);
                    }
                });
            });
            if(result.failure==null&&result.code>=0&&!result.raw.trim().isEmpty())ModelSelection.markUsed(prefs,modelFile);
            final String output=ResponsePolicy.decorate(greeting,result.raw);
            final int code=result.code; final String error=result.failure;
            post(() -> {
                busy = false; generating = false; activeRequest = null;
                answer.text = output;
                boolean empty = output.trim().isEmpty();
                if (empty) {
                    messages.remove(messages.size()-1); messages.remove(messages.size()-1);
                    input.setText(prompt);
                }
                if (!empty && !greeting.isEmpty())
                    prefs.edit().putString(holidayKey(modelFile), device.date.toString()).apply();
                saveHistory(); renderHistory(); updateControls();
                if (error != null) {
                    setStatus(error, true);
                    if (empty) showChatNotice(prompt, error);
                } else if (code == 1) {
                    setStatus("Generación detenida", false);
                    if (empty) showChatNotice(prompt, "Generación detenida antes de recibir texto.");
                } else if (empty) {
                    String msg = "El modelo no produjo texto. Iniciá un chat nuevo y verificá que sea un modelo IT/Instruct y la plantilla Automática.";
                    setStatus(msg, true); showChatNotice(prompt, msg);
                } else if (code == 4) setStatus("El modelo repitió la respuesta · Probá modo Directo", true);
                else setStatus("",false);
            });
        });
    }

    private TextView addMessageRow(String role, String value, boolean notice) {
        boolean mine = role.equals("user");
        LinearLayout line = vertical();
        line.setPadding(dp(12),dp(10),dp(12),dp(10));
        // Deliberately separate response contrast from the AMOLED background.
        int surface = mine ? palette.userBubble : palette.modelBubble;
        int bodyColor = mine ? palette.userText : palette.modelText;
        int nameColor=UiPalette.legible(notice ? palette.error : palette.accent,surface);
        GradientDrawable bubble=new GradientDrawable();bubble.setCornerRadius(dp(16));
        bubble.setColor(UiPalette.readableAlpha(surface,212,bodyColor,nameColor));
        bubble.setStroke(dp(1),UiPalette.alpha(UiPalette.blend(surface,bodyColor,.22),160));
        line.setBackground(bubble);
        TextView name = text(mine ? "Vos" : notice ? "Aviso del modelo" : "Modelo", 12, nameColor, true);
        TextView body = text(value.isEmpty() ? "Preparando respuesta…" : value, 16, bodyColor, false);
        body.setTextIsSelectable(true);
        body.setTextColor(bodyColor);
        body.setTag("body");
        body.setGravity(Gravity.TOP | Gravity.START);
        body.setLineSpacing(dp(3), 1.10f);
        body.setMinHeight(dp(24));
        body.setHorizontallyScrolling(false);
        if(notice){line.addView(name,new LinearLayout.LayoutParams(-1,-2));addSpace(line,4);}
        line.addView(body, new LinearLayout.LayoutParams(-1,-2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(mine ? dp(24) : 0, 0, mine ? 0 : dp(10), dp(10));
        chat.addView(line, lp);
        return body;
    }

    private void renderHistory() {
        chat.removeAllViews();
        for(Message message:messages)addMessageRow(message.role,message.text,false);
        scrollBottom();
    }

    private void showChatNotice(String prompt, String reason) {
        if (messages.isEmpty()) chat.removeAllViews();
        addMessageRow("user", prompt, false);
        addMessageRow("assistant", reason, true);
        scrollBottom();
    }

    private void scrollBottom() {
        if(scroll!=null&&!destroyed)scroll.requestTail();
    }

    private void clearChat() {
        RoundedMenus.builder(this,palette).setTitle("¿Empezar un nuevo chat?")
                .setMessage("Se borrará la conversación actual del modelo.")
                .setNegativeButton("Cancelar", null).setPositiveButton("Nuevo chat", (d,w) -> {
                    messages.clear();
                    if (selected != null) prefs.edit().remove(holidayKey(selected)).apply();
                    saveHistory(); renderHistory(); updateControls();
                    setStatus("",false);
                }).show();
    }
    private String historyKey(File file) { return (isWindow()?"window_chat_":"chat_") + file.getName(); }
    private String holidayKey(File file) { return (isWindow()?"window_holiday_":"holiday_") + file.getName(); }
    private void saveHistory() {
        if (selected == null) return;
        JSONArray list = new JSONArray();
        try {
            for (int i=0; i+1<messages.size(); i+=2) {
                Message u=messages.get(i), a=messages.get(i+1);
                if (a.text.trim().isEmpty()) break;
                list.put(new JSONObject().put("user", u.text).put("assistant", a.text));
            }
            prefs.edit().putString(historyKey(selected), list.toString()).apply();
        } catch (JSONException ex) { android.util.Log.w("LocalGGUF", "No se pudo guardar historial", ex); }
    }
    private void loadHistory() {
        messages.clear();
        if (selected == null) return;
        try {
            JSONArray list = new JSONArray(prefs.getString(historyKey(selected), "[]"));
            for (int i=Math.max(0,list.length()-HISTORY_LIMIT/2); i<list.length(); i++) {
                JSONObject item = list.getJSONObject(i);
                messages.add(new Message("user", item.getString("user")));
                messages.add(new Message("assistant", item.getString("assistant")));
            }
        } catch (JSONException ex) { messages.clear(); }
    }
    private Spinner selector(LinearLayout box, String title, String[] values, int index) {
        addSpace(box, 12); box.addView(text(title,14,TEXT,true));
        Spinner spin = new Spinner(this,Spinner.MODE_DROPDOWN);
        RoundedMenus.dropdown(spin,palette);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, values) {
            private View row(int pos,boolean dropdown) {
                TextView v=text(getItem(pos),14,palette.cardText,false);
                v.setGravity(Gravity.CENTER_VERTICAL); v.setPadding(dp(12),dp(8),dp(10),dp(8));
                v.setMinHeight(dp(44)); v.setBackgroundColor(dropdown?Color.TRANSPARENT:CARD); return v;
            }
            @Override public View getView(int pos,View v,android.view.ViewGroup parent) { return row(pos,false); }
            @Override public View getDropDownView(int pos,View v,android.view.ViewGroup parent) { return row(pos,true); }
        };
        spin.setBackgroundTintList(ColorStateList.valueOf(palette.title));
        spin.setAdapter(adapter); spin.setSelection(Math.max(0,index));
        box.addView(spin, new LinearLayout.LayoutParams(-1, dp(50)));
        return spin;
    }
    private Spinner paletteSelector(LinearLayout box) {
        addSpace(box,8);
        box.addView(text("Colores de Minimo Keyboard",16,palette.title,true));
        Spinner spin=new Spinner(this,Spinner.MODE_DROPDOWN);
        RoundedMenus.dropdown(spin,palette);
        spin.setBackgroundTintList(ColorStateList.valueOf(palette.title));
        BaseAdapter adapter=new BaseAdapter() {
            @Override public int getCount(){return UiPalette.ALL.length;}
            @Override public UiPalette getItem(int pos){return UiPalette.ALL[pos];}
            @Override public long getItemId(int pos){return pos;}
            private View makeRow(int pos,boolean dropdown) {
                UiPalette p=getItem(pos);
                LinearLayout row=horizontal(); row.setBackgroundColor(dropdown?Color.TRANSPARENT:CARD);
                row.setPadding(dp(10),dp(7),dp(9),dp(7));
                View sample=new View(MainActivity.this);
                sample.setBackground(shape(p.swatch,8,UiPalette.legible(p.enter,p.swatch)));
                row.addView(sample,new LinearLayout.LayoutParams(dp(31),dp(29)));
                addSpace(row,9);
                row.addView(text(p.name,14,palette.cardText,false),new LinearLayout.LayoutParams(0,-2,1f));
                View accent=new View(MainActivity.this);
                accent.setBackground(shape(p.enter,6,0));
                row.addView(accent,new LinearLayout.LayoutParams(dp(19),dp(19)));
                return row;
            }
            @Override public View getView(int pos,View view,android.view.ViewGroup parent){return makeRow(pos,false);}
            @Override public View getDropDownView(int pos,View view,android.view.ViewGroup parent){return makeRow(pos,true);}
        };
        spin.setAdapter(adapter); spin.setSelection(UiPalette.index(settings.palette));
        box.addView(spin,new LinearLayout.LayoutParams(-1,dp(52)));
        return spin;
    }

    private int index(int[] values, int find) { for(int i=0;i<values.length;i++)if(values[i]==find)return i;return 0; }
    private String[] strings(int[] nums) { String[] s=new String[nums.length]; for(int i=0;i<nums.length;i++)s[i]=String.valueOf(nums[i]);return s; }
    private EditText profileField(LinearLayout box, String label, String value, String hint, int limit, boolean multi) {
        addSpace(box, 10); box.addView(text(label,14,TEXT,true));
        EditText field = new EditText(this);
        field.setTextColor(palette.cardText); field.setHintTextColor(palette.cardMuted);
        field.setTextSize(15); field.setBackground(shape(CARD,12,BORDER));
        field.setPadding(dp(12),dp(10),dp(12),dp(10));
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT |
                (multi ? android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE |
                        android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES :
                        android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS));
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(limit)});
        field.setHint(hint); field.setText(value);
        if (multi) {
            field.setMinLines(3); field.setMaxLines(6); field.setGravity(Gravity.TOP|Gravity.START);
        } else field.setSingleLine(true);
        box.addView(field, new LinearLayout.LayoutParams(-1,-2));
        return field;
    }
    private void showSettings() {
        LinearLayout box = vertical(); box.setPadding(dp(22), dp(8), dp(22), dp(12));
        box.setBackgroundColor(BG);
        Spinner colorChoice=paletteSelector(box); addSpace(box,14);
        box.addView(text("Contexto personal",16,palette.title,true));
        box.addView(text("El contexto personal permanente se usa en las consultas. El nombre se usa cuando es relevante. Los datos se guardan solo en tu teléfono.",13,MUTED,false));
        EditText userName = profileField(box,"Tu nombre",settings.userName,"Ej. Alex",PromptContext.MAX_NAME,false);
        EditText personal = profileField(box,"Contexto permanente",settings.personalContext,
                "Ej. Prefiero respuestas breves en español.",
                PromptContext.MAX_PERSONAL,true);
        addSpace(box,12);
        box.addView(text("Contexto del dispositivo",16,palette.title,true));
        box.addView(text("Se actualiza en cada consulta. Con batería baja (20% o menos), temperatura de batería desde 40 °C o ahorro activo, las respuestas se acortan automáticamente. En Navidad y Año Nuevo se agrega un saludo personal por fecha y sesión.",13,MUTED,false));
        TextView devicePreview = text(DeviceContext.snapshot(this,settings.palette),12,TEXT,false);
        devicePreview.setPadding(dp(12),dp(10),dp(12),dp(10));
        devicePreview.setBackground(shape(CARD,12,BORDER));
        box.addView(devicePreview);
        addSpace(box,14);
        TextView note = text("Reducí el contexto y los hilos si el teléfono tiene poca RAM o se calienta.",13,MUTED,false);
        box.addView(text("Asistente de Android", 16, palette.title, true));
        TextView assistantDescription = text(assistantStatus(), 13, MUTED, false);
        box.addView(assistantDescription); addSpace(box, 8);
        box.addView(button("Configurar asistente predeterminado", false, this::showAssistantSettings));
        addSpace(box,14);
        box.addView(text("Launcher de Android",16,palette.title,true));
        box.addView(text(isDefaultHome()?"Local GGUF es tu aplicación de inicio.":"Podés elegir Local GGUF como pantalla de inicio predeterminada.",13,MUTED,false));
        box.addView(button("Configurar launcher predeterminado",false,this::chooseDefaultHome));
        addSpace(box,8);
        box.addView(button("Estadísticas de aplicaciones más usadas",false,this::showUsageSettings));
        addSpace(box,8);
        TextView hiddenAppsButton=button("Aplicaciones ocultas",false,()->{});
        hiddenAppsButton.setOnClickListener(v->{if(appComposer!=null)appComposer.showHidden(v);});
        box.addView(hiddenAppsButton);addSpace(box,8);
        if(!isWindow())box.addView(button("Imagen del rasgado",false,this::showTearSettings));
        if(!isWindow())box.addView(button("Abrir ventana flotante",false,()->WindowMode.open(this,currentDraft())));
        box.addView(text("Escribí el nombre de una app instalada y pulsá Enviar o Enter. Mantené pulsado el nombre o Enviar para solicitar una ventana flotante. Usá /chat para forzar una consulta al modelo.",12,MUTED,false));
        addSpace(box,14);
        box.addView(text("Memoria del modelo",16,palette.title,true));
        box.addView(text("Se carga automáticamente al consultar. Liberar el modelo quita los pesos de la RAM, sin borrar el archivo GGUF ni la conversación.",13,MUTED,false));
        EditText idleField=profileField(box,"Liberar RAM tras inactividad (minutos)",Integer.toString(settings.idleMinutes),"1–120",3,false);
        idleField.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        box.addView(text("De 1 a 120 minutos, contados desde que termina la última respuesta. Si el teléfono está suspendido, se libera al volver a ejecutarse. También se libera de RAM tras 10 minutos consecutivos conectado al cargador, al terminar la consulta.",12,MUTED,false));
        addSpace(box,8);
        TextView unloadButton=button("Liberar modelo de RAM",false,()->{});
        unloadButton.setOnClickListener(v->{
            unloadButton.setEnabled(false);unloadButton.setText("Liberando modelo…");
            ModelRuntime.releaseManually(ok->post(()->{
                unloadButton.setEnabled(true);unloadButton.setText("Liberar modelo de RAM");
                updateRam();Toast.makeText(this,ok?"Modelo liberado de RAM. Se conserva el archivo GGUF.":"No se pudo liberar todavía; se reintentará.",Toast.LENGTH_SHORT).show();
            }));
        });
        box.addView(unloadButton);addSpace(box,8);
        box.addView(note);
        Spinner contextModeChoice=selector(box,"Contexto para el modelo",ChatSettings.CONTEXT_MODES,settings.contextMode);
        box.addView(text("Inteligente: usa los datos pertinentes y conserva la conversación. Completo: envía todos los datos. Directo: solo la pregunta, sin historial ni perfil; permite diagnosticar repeticiones.",12,MUTED,false));
        Spinner ctx=selector(box,"Contexto (tokens)",strings(ChatSettings.CONTEXTS),index(ChatSettings.CONTEXTS,settings.context));
        Spinner max=selector(box,"Máximo de tokens por respuesta",strings(ChatSettings.OUTPUTS),index(ChatSettings.OUTPUTS,settings.maxTokens));
        int[] threadChoices={1,2,3,4,5,6,7,8};
        Spinner thread=selector(box,"Hilos de CPU",strings(threadChoices),index(threadChoices,settings.threads));
        Spinner template=selector(box,"Plantilla de chat",ChatSettings.TEMPLATES,Arrays.asList(ChatSettings.TEMPLATES).indexOf(settings.template));
        addSpace(box,12);
        TextView tempLabel = text(String.format(Locale.ROOT, "Temperatura: %.1f",settings.temperature),14,TEXT,true);
        box.addView(tempLabel);
        SeekBar temp = new SeekBar(this); temp.setProgressTintList(ColorStateList.valueOf(ACCENT)); temp.setThumbTintList(ColorStateList.valueOf(ACCENT)); temp.setMax(20); temp.setProgress(Math.round(settings.temperature*10));
        temp.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar,int p,boolean user){tempLabel.setText(String.format(Locale.ROOT,"Temperatura: %.1f",p/10f));}
            public void onStartTrackingTouch(SeekBar b){} public void onStopTrackingTouch(SeekBar b){}
        });
        box.addView(temp); addSpace(box,8);
        addSpace(box,8);
        box.addView(text("Memoria RAM del dispositivo",16,palette.title,true));
        ramDetail=text("",13,TEXT,false);
        box.addView(ramDetail); addSpace(box,5);
        box.addView(text("La RAM usada es el total menos la memoria disponible estimada por Android.",11,MUTED,false));
        addSpace(box,12);
        box.addView(text("Local GGUF v"+version()+" · llama.cpp b6000 · CPU",12,MUTED,false));
        ScrollView sv=new ScrollView(this); sv.addView(box);
        updateRam();
        AlertDialog dialog=RoundedMenus.builder(this,palette).setTitle("Ajustes")
                .setView(sv)
                .setNegativeButton("Cancelar",null).setPositiveButton("Guardar",(d,w)->{
                    String previous=settings.palette;
                    settings.palette=UiPalette.ALL[colorChoice.getSelectedItemPosition()].id;
                    settings.context=ChatSettings.CONTEXTS[ctx.getSelectedItemPosition()];
                    settings.contextMode=contextModeChoice.getSelectedItemPosition();
                    settings.maxTokens=Math.min(ChatSettings.OUTPUTS[max.getSelectedItemPosition()], settings.context/2);
                    settings.threads=threadChoices[thread.getSelectedItemPosition()];
                    settings.template=ChatSettings.TEMPLATES[template.getSelectedItemPosition()];
                    settings.temperature=temp.getProgress()/10f;
                    settings.userName=PromptContext.limit(userName.getText().toString(),PromptContext.MAX_NAME);
                    settings.personalContext=PromptContext.limit(personal.getText().toString(),PromptContext.MAX_PERSONAL);
                    settings.idleMinutes=ModelResidencyPolicy.parseMinutes(idleField.getText().toString(),settings.idleMinutes);
                    settings.save(prefs);
                    ModelRuntime.configureIdleMinutes(settings.idleMinutes);
                    if (!previous.equals(settings.palette)) applyPaletteToExistingChat();
                    setStatus("",false);
                }).create();
        dialog.setOnDismissListener(d->ramDetail=null);
        RoundedMenus.show(dialog,palette);
        if (dialog.getWindow()!=null) dialog.getWindow().setSoftInputMode(
                WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN |
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }
    private String message(Throwable e) {
        String value=e.getMessage();
        return value==null||value.isEmpty() ? "Error: "+e.getClass().getSimpleName() : value;
    }

    @Override protected void onStart(){super.onStart();started=true;if(widgets!=null)widgets.start();}
    @Override protected void onStop(){started=false;if(widgets!=null)widgets.stop();super.onStop();}
    @Override protected void onResume() {
        super.onResume();
        LocalGgufApplication.refreshPower(this);
        resumed=true;if(appComposer!=null)appComposer.resume();if(ticker!=null)ticker.resume();
        if(!busy&&!generating&&store!=null){
            File current=ModelSelection.resolve(store,prefs);
            if(current!=null&&!current.equals(selected)){activate(current);if(homeMode)showHomeContent();}
            else if(current==null&&selected!=null){selected=null;modelSelected=false;messages.clear();renderHistory();updateControls();}
        }
        ui.removeCallbacks(ramTick);
        if (resourceChip != null) ui.post(ramTick);
    }
    @Override protected void onPause() {
        if(tear!=null)tear.reset();
        resumed=false;if(appComposer!=null)appComposer.pause();if(ticker!=null)ticker.pause();
        ui.removeCallbacks(ramTick);
        super.onPause();
        // Retain finished turns; generation remains in the worker while Activity exists.
        saveHistory();
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration c){
        super.onConfigurationChanged(c);if(widgets!=null)widgets.render();
    }
    @Override public void onBackPressed() {
        if(tear!=null&&tear.closeIfOpen())return;
        if(!isWindow()&&(homeMode||isDefaultHome())){
            if(input!=null){input.setText("");hideComposerKeyboard();}
            return;
        }
        super.onBackPressed();
    }
    @Override protected void onDestroy() {
        if(tear!=null)tear.reset();
        if(appComposer!=null)appComposer.close();
        if(widgets!=null)widgets.close();
        if(ticker!=null)ticker.close();
        saveHistory();
        destroyed = true;
        ui.removeCallbacks(ramTick);
        if (activeRequest != null) activeRequest.cancel();
        // The floating activity can share the cached model. Do not unload it from here.
        super.onDestroy();
    }
}
