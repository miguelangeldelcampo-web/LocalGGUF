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

public final class MainActivity extends Activity {
    private static final int PICK_MODEL = 10;
    private UiPalette palette = UiPalette.get(UiPalette.DEFAULT_ID);
    private int BG, CARD, BORDER, TEXT, MUTED, ACCENT, ERROR;
    private TextView ramText, ramDetail;
    private ProgressBar ramGauge;
    private boolean statusError;
    private final Runnable ramTick = new Runnable() {
        @Override public void run() {
            if (destroyed || ramText == null) return;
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
    private boolean loaded, busy, generating, destroyed;
    private ModelRuntime.Request activeRequest;
    private TextView modelName, modelMeta, status, send, importButton, manageButton, newButton, settingsButton;
    private ProgressBar progress;
    private ScrollView scroll;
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
        applyPalette(UiPalette.get(settings.palette));
        buildUi();
        File last = store.get(prefs.getString("selected", ""));
        if (last != null) activate(last);
        else setStatus("Importá un archivo GGUF para empezar", false);
    }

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
        } else setIntent(new Intent(this, MainActivity.class));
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
        new AlertDialog.Builder(this).setTitle("Asistente de Android")
                .setMessage("Abrí Ajustes > Aplicaciones > Aplicaciones predeterminadas > Asistente digital y seleccioná Local GGUF.")
                .setPositiveButton("Cerrar", null).show();
    }

    private void showAssistantSettings() {
        new AlertDialog.Builder(this).setTitle("Asistente de Android")
                .setMessage(assistantStatus() + "\n\nRuta habitual: Ajustes > Aplicaciones > Aplicaciones predeterminadas > Asistente digital. "
                    + "Luego invocalo con el gesto o botón de asistencia de tu teléfono. Aparecerá un campo de texto flotante que se expande al enviar. Si actualizaste desde 0.2.0, volvé a elegir Local GGUF como asistente. No accede al contenido de otras aplicaciones.")
                .setPositiveButton("Abrir configuración", (d,w) -> openAssistantSettings())
                .setNeutralButton("Probar", (d,w) -> launchFloatingAssistant())
                .setNegativeButton("Cerrar", null).show();
    }

    private String version() {
        try {
            String value = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            return value == null ? "0.6.1" : value;
        } catch (Exception ignored) { return "0.6.1"; }
    }

    private void applyPalette(UiPalette chosen) {
        palette=chosen; BG=chosen.background; CARD=chosen.card; BORDER=chosen.border;
        TEXT=chosen.text; MUTED=chosen.muted; ACCENT=chosen.enter; ERROR=chosen.error;
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        int flags=getWindow().getDecorView().getSystemUiVisibility();
        int light=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        getWindow().getDecorView().setSystemUiVisibility(UiPalette.dark(BG)?flags&~light:flags|light);
    }

    private void applyPaletteToExistingChat() {
        String name=modelName.getText().toString(), meta=modelMeta.getText().toString(),
                state=status.getText().toString(), draft=input.getText().toString();
        boolean error=statusError;
        applyPalette(UiPalette.get(settings.palette));
        buildUi();
        modelName.setText(name); modelMeta.setText(meta);
        input.setText(draft); input.setSelection(draft.length());
        setStatus(state,error); updateRam();
    }

    private void updateRam() {
        if (ramText == null) return;
        try {
            ActivityManager manager = (ActivityManager)getSystemService(ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
            manager.getMemoryInfo(info);
            RamSnapshot m = new RamSnapshot(info.totalMem,info.availMem,info.lowMemory);
            if (m.total <= 0L) {
                ramText.setText("RAM · No disponible");
                if (ramDetail != null) ramDetail.setText("No se pudo consultar la memoria.");
                ramGauge.setProgress(0);
                return;
            }
            String used=ModelStore.prettySize(m.used), free=ModelStore.prettySize(m.available);
            ramText.setText("RAM  "+m.percent()+"%  ·  Usada "+used+"  ·  Libre/disp. "+free);
            ramText.setContentDescription("RAM utilizada estimada "+used+", memoria disponible "+free);
            ramGauge.setProgress(m.percent());
            ramGauge.setProgressTintList(ColorStateList.valueOf(m.low ? palette.stop : palette.title));
            if (ramDetail != null) {
                ramDetail.setText("RAM total: "+ModelStore.prettySize(m.total)
                        +"\nRAM usada (estimada): "+used+" ("+m.percent()+"%)"
                        +"\nRAM disponible: "+free+(m.low?"\nAndroid indica memoria baja.":""));
            }
        } catch (RuntimeException ex) {
            ramText.setText("RAM · No disponible");
            if (ramDetail != null) ramDetail.setText("No se pudo consultar la memoria.");
        }
    }

    private int dp(float n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private GradientDrawable shape(int fill, int radius, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill); d.setCornerRadius(dp(radius));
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
        LinearLayout root = vertical(); root.setBackgroundColor(BG);
        root.setPadding(dp(16), dp(10), dp(16), dp(10));
        setContentView(root);
        LinearLayout heading = horizontal();
        LinearLayout titles = vertical();
        titles.addView(text("Local GGUF", 26, TEXT, true));
        titles.addView(text("IA local · Sin conexión · v"+version(), 12, palette.title, false));
        heading.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));
        settingsButton = button("Ajustes", false, this::showSettings);
        heading.addView(settingsButton, new LinearLayout.LayoutParams(-2, -2));
        root.addView(heading); addSpace(root, 14);

        LinearLayout modelCard = vertical();
        modelCard.setBackground(shape(CARD, 18, BORDER));
        modelCard.setPadding(dp(14), dp(12), dp(14), dp(12));
        modelName = text("Ningún modelo cargado", 16, palette.cardText, true);
        modelName.setMaxLines(2); modelName.setEllipsize(android.text.TextUtils.TruncateAt.END);
        modelMeta = text("Importá un modelo de conversación GGUF", 12, palette.cardMuted, false);
        modelCard.addView(modelName); addSpace(modelCard, 4); modelCard.addView(modelMeta);
        addSpace(modelCard, 10);
        LinearLayout modelButtons = horizontal();
        importButton = button("Importar GGUF", true, this::pickModel);
        manageButton = button("Modelos", false, this::showModels);
        modelButtons.addView(importButton, new LinearLayout.LayoutParams(0, -2, 1f));
        addSpace(modelButtons, 8); modelButtons.addView(manageButton, new LinearLayout.LayoutParams(0, -2, 1f));
        modelCard.addView(modelButtons); root.addView(modelCard); addSpace(root, 8);

        // Compact live device RAM, kept outside the scrolling transcript.
        ramText = text("RAM · Consultando…", 11, TEXT, false);
        ramText.setMaxLines(2);
        root.addView(ramText,new LinearLayout.LayoutParams(-1,-2));
        ramGauge = new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        ramGauge.setMax(100); ramGauge.setIndeterminate(false);
        ramGauge.setProgressTintList(ColorStateList.valueOf(ACCENT));
        ramGauge.setProgressBackgroundTintList(ColorStateList.valueOf(BORDER));
        root.addView(ramGauge,new LinearLayout.LayoutParams(-1,dp(4)));
        addSpace(root, 5);

        LinearLayout stateRow = horizontal();
        status = text("", 12, MUTED, false); status.setMaxLines(3);
        stateRow.addView(status, new LinearLayout.LayoutParams(0, -2, 1f));
        newButton = button("Nuevo chat", false, this::clearChat);
        stateRow.addView(newButton);
        root.addView(stateRow);
        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true); progress.setIndeterminateTintList(ColorStateList.valueOf(ACCENT)); progress.setVisibility(View.GONE);
        root.addView(progress, new LinearLayout.LayoutParams(-1, dp(4)));

        scroll = new ScrollView(this);
        scroll.setFillViewport(false); scroll.setClipToPadding(false); scroll.setVerticalScrollBarEnabled(false);
        chat = vertical(); chat.setPadding(0, dp(10), 0, dp(12));
        scroll.addView(chat, new ScrollView.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        renderHistory();

        LinearLayout composer = horizontal();
        composer.setBackground(shape(CARD, 18, BORDER)); composer.setPadding(dp(8), dp(5), dp(5), dp(5));
        input = new EditText(this);
        input.setTextColor(palette.cardText); input.setHintTextColor(palette.cardMuted); input.setTextSize(16);
        input.setHint("Escribí un mensaje…"); input.setBackgroundColor(Color.TRANSPARENT);
        input.setPadding(dp(8), dp(8), dp(8), dp(8)); input.setMinHeight(dp(48));
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE |
                android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEND);
        input.setOnEditorActionListener((v, action, event) -> {
            if (action == android.view.inputmethod.EditorInfo.IME_ACTION_SEND ||
                    (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER && event.getAction() == KeyEvent.ACTION_DOWN && !event.isShiftPressed())) {
                sendOrStop(); return true;
            }
            return false;
        });
        input.setMaxLines(4); input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(16000)});
        composer.addView(input, new LinearLayout.LayoutParams(0, -2, 1f));
        send = button("Enviar", true, this::sendOrStop);
        composer.addView(send, new LinearLayout.LayoutParams(-2, -2)); root.addView(composer);
        updateControls(); updateRam();
    }

    private void post(Runnable action) { ui.post(() -> { if (!destroyed) action.run(); }); }
    private void setStatus(String value, boolean error) {
        statusError=error; status.setText(value); status.setTextColor(error ? ERROR : MUTED);
    }
    private void enabled(TextView v, boolean value) { v.setEnabled(value); v.setAlpha(value ? 1f : .45f); }
    private void updateControls() {
        enabled(importButton, !busy); enabled(manageButton, !busy); enabled(settingsButton, !busy);
        enabled(newButton, !busy && !messages.isEmpty());
        enabled(send, generating || (loaded && !busy));
        send.setText(generating ? "Detener" : "Enviar");
        send.setBackground(shape(generating ? palette.stop : ACCENT, 14, 0));
        send.setTextColor(generating ? palette.stopText : palette.buttonText);
        input.setEnabled(loaded && !busy);
        progress.setVisibility(busy ? View.VISIBLE : View.GONE);
    }

    private void pickModel() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        pick.setType("*/*"); pick.addCategory(Intent.CATEGORY_OPENABLE);
        try { startActivityForResult(pick, PICK_MODEL); }
        catch (ActivityNotFoundException ex) { setStatus("No hay selector de archivos instalado.", true); }
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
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

    private void activate(File file) {
        if (loaded) saveHistory();
        selected = file; loaded = false; busy = true; generating = false;
        loadHistory(); renderHistory();
        modelName.setText(file.getName()); modelMeta.setText(ModelStore.prettySize(file.length()));
        setStatus("Cargando modelo en el motor…", false); updateControls();
        WORKER.execute(() -> {
            try {
                String detail = ModelRuntime.ensureLoaded(file);
                post(() -> {
                    loaded = true; busy = false;
                    prefs.edit().putString("selected", file.getName()).apply();
                    FloatingSession.INSTANCE.selectModel(file.getName());
                    modelMeta.setText(ModelStore.prettySize(file.length()) + "  ·  " + detail);
                    setStatus("Modelo listo · CPU local", false); updateControls();
                });
            } catch (Exception | LinkageError ex) {
                android.util.Log.e("LocalGGUF", "Error cargando modelo", ex);
                post(() -> { loaded = false; busy = false; prefs.edit().remove("selected").apply();
                    setStatus(message(ex), true); updateControls(); });
            }
        });
    }

    private void showModels() {
        File[] files = store.list();
        if (files.length == 0) {
            new AlertDialog.Builder(this).setTitle("Modelos locales").setMessage("Todavía no hay archivos importados.")
                    .setPositiveButton("Importar", (d,w) -> pickModel()).setNegativeButton("Cerrar", null).show();
            return;
        }
        String[] labels = new String[files.length];
        for (int i=0; i<files.length; i++) labels[i] = files[i].getName() + "\n" + ModelStore.prettySize(files[i].length());
        new AlertDialog.Builder(this).setTitle("Modelos locales")
                .setItems(labels, (dialog, which) -> {
                    File file = files[which];
                    new AlertDialog.Builder(this).setTitle(file.getName()).setItems(new String[]{"Cargar", "Eliminar del dispositivo"},
                        (d, action) -> { if (action == 0) activate(file); else confirmDelete(file); }).show();
                }).setPositiveButton("Importar", (d,w) -> pickModel())
                .setNegativeButton("Cerrar", null).show();
    }

    private void confirmDelete(File file) {
        new AlertDialog.Builder(this).setTitle("¿Eliminar modelo?")
                .setMessage("Se eliminará la copia importada y su conversación. El archivo original no se modifica.")
                .setNegativeButton("Cancelar", null).setPositiveButton("Eliminar", (d,w) -> {
                    boolean active = file.equals(selected);
                    busy = true; updateControls();
                    WORKER.execute(() -> {
                        try {
                            if (active) ModelRuntime.unloadIf(file);
                            boolean ok = file.delete();
                            post(() -> {
                                busy = false;
                                if (active) {
                                    loaded = false; selected = null; messages.clear(); renderHistory();
                                    prefs.edit().remove("selected").apply();
                                    modelName.setText("Ningún modelo cargado");
                                    modelMeta.setText("Importá o seleccioná un modelo");
                                }
                                if (ok) {
                                    prefs.edit().remove(historyKey(file)).remove(holidayKey(file)).apply();
                                    FloatingSession.INSTANCE.clearIfModel(file.getName());
                                }
                                setStatus(ok ? "Modelo eliminado" : "No se pudo eliminar el archivo.", !ok);
                                updateControls();
                            });
                        } catch (Throwable e) {
                            post(() -> { busy = false; if(active) loaded=false; setStatus(message(e), true); updateControls(); });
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
        if (busy || !loaded) return;
        String prompt = input.getText().toString().trim().replace("\u0000", "");
        if (prompt.isEmpty()) return;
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
        renderHistory();
        TextView answerView = (TextView) chat.getChildAt(chat.getChildCount()-1).findViewWithTag("body");
        answerView.setText("Preparando respuesta…");
        input.setText(""); input.clearFocus();
        ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(input.getWindowToken(), 0);
        final ModelRuntime.Request request = new ModelRuntime.Request();
        final File modelFile = selected;
        activeRequest = request;
        generating = true; busy = true; updateControls();
        setStatus(policy.level == ResponsePolicy.NORMAL ? "Procesando mensaje…" : policy.label()+" · Procesando", false);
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
                else if (code == 3) setStatus("Listo · Repetición evitada", false);
                else if (code == 2) setStatus("Listo · Contexto anterior ajustado", false);
                else if (result.retried) setStatus("Listo · Consulta reformulada",false);
                else setStatus(policy.level == ResponsePolicy.NORMAL ? "Modelo listo · CPU local" : "Listo · "+policy.label(), false);
            });
        });
    }

    private TextView addMessageRow(String role, String value, boolean notice) {
        boolean mine = role.equals("user");
        LinearLayout line = vertical();
        line.setPadding(dp(14), dp(12), dp(14), dp(12));
        // Deliberately separate response contrast from the AMOLED background.
        int surface = mine ? palette.userBubble : palette.modelBubble;
        int bodyColor = mine ? palette.userText : palette.modelText;
        line.setBackground(shape(surface, 16, UiPalette.blend(surface,bodyColor,.22)));
        int nameColor=UiPalette.legible(notice ? palette.error : palette.accent,surface);
        TextView name = text(mine ? "Vos" : notice ? "Aviso del modelo" : "Modelo", 12, nameColor, true);
        TextView body = text(value.isEmpty() ? "Preparando respuesta…" : value, 16, bodyColor, false);
        body.setTextIsSelectable(true);
        body.setTextColor(bodyColor);
        body.setTag("body");
        body.setGravity(Gravity.TOP | Gravity.START);
        body.setLineSpacing(dp(3), 1.10f);
        body.setMinHeight(dp(24));
        body.setHorizontallyScrolling(false);
        line.addView(name, new LinearLayout.LayoutParams(-1,-2)); addSpace(line, 5);
        line.addView(body, new LinearLayout.LayoutParams(-1,-2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(mine ? dp(24) : 0, 0, mine ? 0 : dp(10), dp(10));
        chat.addView(line, lp);
        return body;
    }

    private void renderHistory() {
        chat.removeAllViews();
        if (messages.isEmpty()) {
            LinearLayout welcome = vertical(); welcome.setGravity(Gravity.CENTER);
            welcome.setPadding(dp(12), dp(24), dp(12), dp(24));
            TextView heading = text("Tu IA. Tus archivos.", 23, TEXT, true); heading.setGravity(Gravity.CENTER);
            TextView caption = text("Los mensajes se procesan en este dispositivo.", 14, MUTED, false);
            caption.setGravity(Gravity.CENTER);
            welcome.addView(heading); addSpace(welcome, 8); welcome.addView(caption);
            chat.addView(welcome, new LinearLayout.LayoutParams(-1, -2));
        } else {
            for (Message message : messages) addMessageRow(message.role, message.text, false);
        }
        scrollBottom();
    }

    private void showChatNotice(String prompt, String reason) {
        if (messages.isEmpty()) chat.removeAllViews();
        addMessageRow("user", prompt, false);
        addMessageRow("assistant", reason, true);
        scrollBottom();
    }

    private void scrollBottom() {
        // Scroll without requesting focus on a selectable TextView; the next layout has
        // the updated streamed text height.
        scroll.postDelayed(() -> {
            if (!destroyed) scroll.scrollTo(0, Math.max(0, chat.getHeight() - scroll.getHeight()));
        }, 32);
    }

    private void clearChat() {
        new AlertDialog.Builder(this).setTitle("¿Empezar un nuevo chat?")
                .setMessage("Se borrará la conversación actual del modelo.")
                .setNegativeButton("Cancelar", null).setPositiveButton("Nuevo chat", (d,w) -> {
                    messages.clear();
                    if (selected != null) prefs.edit().remove(holidayKey(selected)).apply();
                    saveHistory(); renderHistory(); updateControls();
                    setStatus(loaded ? "Modelo listo · CPU local" : "Importá un GGUF", false);
                }).show();
    }
    private String historyKey(File file) { return "chat_" + file.getName(); }
    private String holidayKey(File file) { return "holiday_" + file.getName(); }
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
        Spinner spin = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, values) {
            private View row(int pos) {
                TextView v=text(getItem(pos),14,palette.cardText,false);
                v.setGravity(Gravity.CENTER_VERTICAL); v.setPadding(dp(12),dp(8),dp(10),dp(8));
                v.setMinHeight(dp(44)); v.setBackgroundColor(CARD); return v;
            }
            @Override public View getView(int pos,View v,android.view.ViewGroup parent) { return row(pos); }
            @Override public View getDropDownView(int pos,View v,android.view.ViewGroup parent) { return row(pos); }
        };
        spin.setBackgroundTintList(ColorStateList.valueOf(palette.title));
        spin.setAdapter(adapter); spin.setSelection(Math.max(0,index));
        box.addView(spin, new LinearLayout.LayoutParams(-1, dp(50)));
        return spin;
    }
    private Spinner paletteSelector(LinearLayout box) {
        addSpace(box,8);
        box.addView(text("Colores de Minimo Keyboard",16,palette.title,true));
        Spinner spin=new Spinner(this);
        spin.setBackgroundTintList(ColorStateList.valueOf(palette.title));
        BaseAdapter adapter=new BaseAdapter() {
            @Override public int getCount(){return UiPalette.ALL.length;}
            @Override public UiPalette getItem(int pos){return UiPalette.ALL[pos];}
            @Override public long getItemId(int pos){return pos;}
            private View makeRow(int pos) {
                UiPalette p=getItem(pos);
                LinearLayout row=horizontal(); row.setBackgroundColor(CARD);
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
            @Override public View getView(int pos,View view,android.view.ViewGroup parent){return makeRow(pos);}
            @Override public View getDropDownView(int pos,View view,android.view.ViewGroup parent){return makeRow(pos);}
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
        addSpace(box, 14);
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
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Ajustes")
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
                    settings.save(prefs);
                    if (!previous.equals(settings.palette)) applyPaletteToExistingChat();
                    setStatus("Ajustes guardados · próximas respuestas",false);
                }).create();
        dialog.setOnDismissListener(d->ramDetail=null);
        dialog.show();
        if (dialog.getWindow()!=null) dialog.getWindow().setSoftInputMode(
                WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN |
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }
    private String message(Throwable e) {
        String value=e.getMessage();
        return value==null||value.isEmpty() ? "Error: "+e.getClass().getSimpleName() : value;
    }

    @Override protected void onResume() {
        super.onResume();
        ui.removeCallbacks(ramTick);
        if (ramText != null) ui.post(ramTick);
    }
    @Override protected void onPause() {
        ui.removeCallbacks(ramTick);
        super.onPause();
        // Retain finished turns; generation remains in the worker while Activity exists.
        saveHistory();
    }
    @Override protected void onDestroy() {
        saveHistory();
        destroyed = true;
        ui.removeCallbacks(ramTick);
        if (activeRequest != null) activeRequest.cancel();
        // The floating activity can share the cached model. Do not unload it from here.
        super.onDestroy();
    }
}
