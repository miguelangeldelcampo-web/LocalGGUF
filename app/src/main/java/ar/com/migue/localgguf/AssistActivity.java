package ar.com.migue.localgguf;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.ActivityManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputFilter;
import android.text.InputType;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.nio.charset.StandardCharsets;

/**
 * Translucent activity registered with ACTION_ASSIST. No overlay permission,
 * screen capture, accessibility service, or data from the app underneath.
 */
public final class AssistActivity extends Activity {
    private UiPalette palette=UiPalette.get(UiPalette.DEFAULT_ID);
    private int overlayText, overlayStatus, overlayError, overlayShadow;
    private TextView ramMini;
    private final Runnable ramTick=new Runnable() {
        @Override public void run() {
            if (destroyed || !expanded || ramMini==null) return;
            updateRam();
            main.postDelayed(this,2000);
        }
    };
    private final Handler main = new Handler(Looper.getMainLooper());
    private final FloatingSession session = FloatingSession.INSTANCE;
    private FrameLayout root;
    private LinearLayout panel, responseRegion;
    private ScrollView responseScroll;
    private TextView response, state, send, openApp;
    private EditText input;
    private ValueAnimator resize;
    private boolean expanded, busy, destroyed;
    private int epoch;
    private ModelRuntime.Request request;
    private SharedPreferences prefs;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        // Do not retain any extras attached by the OS or another caller.
        setIntent(new Intent(this, AssistActivity.class).setAction(Intent.ACTION_ASSIST));
        prefs = getSharedPreferences("localgguf", MODE_PRIVATE);
        readPalette();
        getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        getWindow().setDimAmount(0f);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        build();
        reset();
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(new Intent(this, AssistActivity.class).setAction(Intent.ACTION_ASSIST));
        UiPalette next=UiPalette.get(prefs.getString("palette",UiPalette.DEFAULT_ID));
        if (!next.id.equals(palette.id)) {
            if(request!=null) request.cancel();
            epoch++;
            if(resize!=null) resize.cancel();
            readPalette();
            build();
        }
        reset();
    }

    private void readPalette() {
        palette=UiPalette.get(prefs.getString("palette",UiPalette.DEFAULT_ID));
        overlayText=UiPalette.legible(palette.sourceText,palette.background);
        overlayStatus=UiPalette.legible(palette.accent,palette.background);
        overlayError=palette.error;
        // The upper end is 90% transparent over unknown app colors: a strong
        // opposite-luminance halo keeps the glyph edges legible.
        overlayShadow=UiPalette.dark(overlayText)?UiPalette.WHITE:UiPalette.BLACK;
    }

    private void halo(TextView v) {
        v.setShadowLayer(dp(2.8f),0,dp(.5f),overlayShadow);
    }

    private void updateRam() {
        try {
            ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();
            ((ActivityManager)getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(info);
            RamSnapshot m=new RamSnapshot(info.totalMem,info.availMem,info.lowMemory);
            ramMini.setText(m.total>0?"RAM "+m.percent()+"%":"RAM —");
            ramMini.setContentDescription(m.total>0?"RAM usada "+ModelStore.prettySize(m.used)+", disponible "+ModelStore.prettySize(m.available):"RAM no disponible");
        } catch (RuntimeException ex) { ramMini.setText("RAM —"); }
    }

    private void startRam() {
        main.removeCallbacks(ramTick);
        if (expanded) main.post(ramTick);
    }

    private GradientDrawable panelBackground(boolean open) {
        if (!open) return rounded(palette.background,23,palette.border);
        GradientDrawable gradient=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,palette.floatingGradient());
        gradient.setCornerRadius(dp(23));
        return gradient;
    }

    private int dp(float x) { return Math.round(x * getResources().getDisplayMetrics().density); }

    private GradientDrawable rounded(int fill, int radius, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill); d.setCornerRadius(dp(radius));
        if (stroke != 0) d.setStroke(dp(1), stroke);
        return d;
    }

    private TextView label(String text, int size, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(text); v.setTextSize(size); v.setTextColor(color);
        if (bold) v.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return v;
    }

    private LinearLayout vertical() {
        LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); return v;
    }

    private LinearLayout horizontal() {
        LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.HORIZONTAL);
        v.setGravity(Gravity.CENTER_VERTICAL); return v;
    }

    private TextView action(String title, String description, int fill, int color, Runnable callback) {
        TextView v = label(title, 19, color, true);
        v.setBackground(rounded(fill, 16, 0)); v.setGravity(Gravity.CENTER);
        v.setContentDescription(description);
        v.setClickable(true); v.setFocusable(true); v.setOnClickListener(w -> callback.run());
        return v;
    }

    private void build() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.TRANSPARENT);
        root.setFocusableInTouchMode(true);
        // Tap outside the floating panel to return to the application below.
        root.setOnClickListener(v -> dismiss());
        setContentView(root);

        panel = vertical();
        panel.setBackground(panelBackground(false));
        panel.setClipToOutline(true);
        panel.setElevation(dp(12));
        panel.setClickable(true);
        panel.setPadding(dp(10), dp(7), dp(10), dp(7));
        FrameLayout.LayoutParams placement = new FrameLayout.LayoutParams(-1, collapsedHeight(), Gravity.BOTTOM);
        placement.setMargins(dp(10), 0, dp(10), dp(10));
        root.addView(panel, placement);

        // This entire response area is GONE until the first send.
        responseRegion = vertical();
        responseRegion.setPadding(dp(4), dp(2), dp(4), dp(5));
        LinearLayout header = horizontal();
        state = label("", 12, overlayStatus, true);
        halo(state);
        state.setMaxLines(1);
        state.setEllipsize(android.text.TextUtils.TruncateAt.END);
        header.addView(state, new LinearLayout.LayoutParams(0, dp(25), 1f));
        ramMini=label("",11,overlayText,true); halo(ramMini);
        ramMini.setPadding(dp(5),0,dp(2),0); ramMini.setSingleLine(true);
        header.addView(ramMini,new LinearLayout.LayoutParams(-2,dp(25)));
        TextView fresh = action("+", "Nueva conversación", Color.TRANSPARENT, overlayText, () -> {
            new android.app.AlertDialog.Builder(this).setTitle("¿Nueva conversación?")
                    .setMessage("Se reiniciará el contexto de esta sesión del asistente.")
                    .setNegativeButton("Cancelar",null).setPositiveButton("Nuevo chat",(d,w) -> {
                        session.clear(); reset();
                    }).show();
        });
        halo(fresh);
        header.addView(fresh,new LinearLayout.LayoutParams(dp(34),dp(32)));
        TextView close = action("×", "Cerrar asistente", Color.TRANSPARENT, overlayText, this::dismiss);
        halo(close);
        header.addView(close, new LinearLayout.LayoutParams(dp(38), dp(32)));
        responseRegion.addView(header, new LinearLayout.LayoutParams(-1, dp(32)));

        responseScroll = new ScrollView(this);
        responseScroll.setFillViewport(false);
        responseScroll.setVerticalScrollBarEnabled(true);
        response = label("", 16, overlayText, false);
        response.setTextIsSelectable(true);
        halo(response);
        response.setTextColor(overlayText);
        response.setGravity(Gravity.TOP | Gravity.START);
        response.setHorizontallyScrolling(false);
        response.setLineSpacing(dp(3), 1.10f);
        response.setPadding(dp(2), dp(2), dp(2), dp(7));
        responseScroll.addView(response, new ScrollView.LayoutParams(-1, -2));
        responseRegion.addView(responseScroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        openApp = label("Abrir Local GGUF", 13, overlayStatus, true);
        halo(openApp);
        openApp.setGravity(Gravity.CENTER_VERTICAL);
        openApp.setMinHeight(dp(34)); openApp.setClickable(true); openApp.setFocusable(true);
        openApp.setOnClickListener(v -> {
            startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            dismiss();
        });
        responseRegion.addView(openApp, new LinearLayout.LayoutParams(-1, -2));
        panel.addView(responseRegion, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout composer = horizontal();
        composer.setBackground(rounded(palette.card, 18, palette.border));
        composer.setPadding(dp(8), dp(2), dp(4), dp(2));
        input = new EditText(this);
        input.setTextColor(palette.cardText); input.setHintTextColor(palette.cardMuted);
        input.setTextSize(16); input.setHint("Preguntá lo que quieras…");
        input.setBackgroundColor(Color.TRANSPARENT);
        input.setPadding(dp(8), 0, dp(6), 0);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setSingleLine(true);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(16000)});
        input.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND || actionId == EditorInfo.IME_ACTION_DONE ||
                    (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER && event.getAction() == KeyEvent.ACTION_DOWN)) {
                submit(); return true;
            }
            return false;
        });
        input.setOnKeyListener((v, key, event) -> {
            if (key != KeyEvent.KEYCODE_ENTER && key != KeyEvent.KEYCODE_NUMPAD_ENTER) return false;
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) submit();
            return true;
        });
        composer.addView(input, new LinearLayout.LayoutParams(0, -1, 1f));
        send = action("↑", "Enviar", palette.enter, palette.buttonText, this::submit);
        composer.addView(send, new LinearLayout.LayoutParams(dp(48), dp(44)));
        panel.addView(composer, new LinearLayout.LayoutParams(-1, dp(50)));
        root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            if (expanded && b-t != ob-ot) fitExpanded();
        });
    }

    private int collapsedHeight() { return dp(64); }

    /** One third of the usable display, adapting if IME or rotation changes the space. */
    private int expandedHeight() {
        DisplayMetrics display = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getMetrics(display);
        int usable = display.heightPixels;
        if (usable <= 0) usable = root.getHeight();
        int available = Math.max(collapsedHeight(), root.getHeight() - dp(10));
        return Math.max(collapsedHeight(), Math.min(available, Math.round(usable / 3f)));
    }

    private void setPanelHeight(int height) {
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) panel.getLayoutParams();
        if (lp.height != height) {
            lp.height = height;
            panel.setLayoutParams(lp);
        }
    }

    private void fitExpanded() {
        if (!expanded || destroyed) return;
        animateHeight(expandedHeight(), 280);
    }

    private void animateHeight(int target, long duration) {
        int start = panel.getLayoutParams().height;
        if (resize != null) resize.cancel();
        if (start == target) return;
        resize = ValueAnimator.ofInt(start, target);
        resize.setDuration(duration);
        resize.setInterpolator(new DecelerateInterpolator(1.4f));
        resize.addUpdateListener(a -> setPanelHeight((int)a.getAnimatedValue()));
        resize.start();
    }

    private void expand() {
        if (!expanded) {
            expanded = true;
            // No elevation or opaque border; alpha never falls below 10% opacity.
            panel.setBackground(panelBackground(true));
            panel.setElevation(0f);
            startRam();
            responseRegion.setVisibility(View.VISIBLE);
            responseRegion.setAlpha(0f);
            responseRegion.animate().alpha(1f).setDuration(260).start();
        }
        // The keyboard can close after this; the layout listener then corrects
        // the target without a sudden jump.
        root.post(() -> fitExpanded());
    }

    private void reset() {
        epoch++;
        if (request != null) request.cancel();
        request = null;
        busy = false;
        expanded = false;
        main.removeCallbacks(ramTick);
        panel.setBackground(panelBackground(false));
        panel.setElevation(dp(12));
        // Reset only the visual panel. Completed turns remain in the process-local
        // floating session until Nuevo chat, model change, or process termination.
        hideKeyboard();
        if (resize != null) resize.cancel();
        responseRegion.animate().cancel();
        responseRegion.setVisibility(View.GONE);
        responseRegion.setAlpha(1f);
        response.setText("");
        state.setText("");
        openApp.setVisibility(View.GONE);
        input.setText("");
        controls();
        setPanelHeight(collapsedHeight());
        root.requestFocus();
        // subtle entrance, independent of panel expansion
        panel.setAlpha(0f); panel.setTranslationY(dp(9));
        panel.animate().alpha(1f).translationY(0f).setDuration(180)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    private void controls() {
        send.setText(busy ? "■" : "↑");
        send.setContentDescription(busy ? "Detener respuesta" : "Enviar");
        send.setBackground(rounded(busy ? palette.stop : palette.enter, 16, 0));
        send.setTextColor(busy?palette.stopText:palette.buttonText);
        input.setEnabled(!busy);
    }

    private void hideKeyboard() {
        if (input == null) return;
        InputMethodManager imm = (InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
        input.clearFocus();
    }

    private void submit() {
        if (destroyed) return;
        if (busy) {
            if (request != null) request.cancel();
            state.setText("Deteniendo…");
            return;
        }
        String prompt = input.getText().toString().replace("\u0000", "").trim();
        if (prompt.isEmpty()) return;
        input.setText("");
        hideKeyboard();
        root.requestFocus();
        expand();
        responseScroll.scrollTo(0, 0);
        openApp.setVisibility(View.GONE);
        response.setText("Preparando respuesta…");
        response.setTextColor(overlayText);
        state.setTextColor(overlayStatus);
        state.setText("Local GGUF · Procesando");
        File file = new ModelStore(this).get(prefs.getString("selected", ""));
        if (file == null) {
            state.setTextColor(overlayError);
            state.setText("Modelo no seleccionado");
            response.setText("Abrí Local GGUF, importá y cargá un archivo GGUF para empezar.");
            input.setText(prompt);
            openApp.setVisibility(View.VISIBLE);
            return;
        }

        session.selectModel(file.getName());
        final FloatingSession.Prepared conversation = session.prepare(prompt);
        final String[] preparedRoles = conversation.roles;
        final byte[][] prepared = conversation.messages;
        final ChatSettings settings = new ChatSettings(prefs);
        final DeviceContext.Reading device = DeviceContext.read(this, settings.palette);
        final ResponsePolicy policy = device.policy;
        final String greeting = ResponsePolicy.greeting(device.date, settings.userName, session.greetedDate());
        prepared[prepared.length - 1] = device.enrich(settings, prompt, !greeting.isEmpty()).getBytes(StandardCharsets.UTF_8);
        if (policy.level != ResponsePolicy.NORMAL) state.setText(policy.label()+" · Procesando");
        final int current = epoch;
        final ModelRuntime.Request job = new ModelRuntime.Request();
        request = job; busy = true; controls();
        ModelRuntime.WORKER.execute(() -> {
            Utf8Stream utf = new Utf8Stream();
            final long[] last = {0};
            int result = -1;
            String failure = null;
            try {
                result = ModelRuntime.generate(job, file, preparedRoles, prepared, settings.template,
                        settings.context, policy.maxTokens(settings.maxTokens), policy.threads(settings.threads), settings.temperature, bytes -> {
                            utf.add(bytes);
                            long now = SystemClock.elapsedRealtime();
                            if (now-last[0] >= 80) {
                                last[0] = now;
                                String value = ResponsePolicy.decorate(greeting, utf.snapshot(false));
                                if (!value.trim().isEmpty()) post(current, () -> {
                                    state.setText(policy.level == ResponsePolicy.NORMAL ? "Local GGUF · Generando" : policy.label()+" · Generando");
                                    response.setText(value);
                                    response.setTextColor(overlayText);
                                    autoScroll();
                                });
                            }
                        });
                if (result < 0) failure = "Error generando la respuesta.";
            } catch (Exception | LinkageError ex) {
                android.util.Log.e("LocalGGUF","Error en el asistente flotante",ex);
                failure = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            }
            final String completed = ResponsePolicy.decorate(greeting, utf.snapshot(true));
            final String error = failure;
            final int code = result;
            post(current, () -> {
                request = null; busy = false; controls();
                if (completed.trim().isEmpty()) {
                    input.setText(prompt);
                    if (error != null) {
                        state.setTextColor(overlayError); state.setText("Error del modelo"); response.setText(error);
                        openApp.setVisibility(View.VISIBLE);
                    } else if (code == 1) {
                        state.setText("Detenido"); response.setText("Generación detenida antes de recibir texto.");
                    } else {
                        state.setTextColor(overlayError); state.setText("Sin respuesta");
                        response.setText("El modelo no produjo texto. Verificá que sea IT/Instruct y usá la plantilla Automática.");
                        openApp.setVisibility(View.VISIBLE);
                    }
                } else {
                    session.append(prompt, completed, greeting.isEmpty() ? "" : device.date.toString());
                    response.setText(completed);
                    state.setTextColor(error == null ? overlayStatus : overlayError);
                    state.setText(error != null ? "Respuesta parcial · Error" :
                            code == 1 ? "Respuesta detenida" :
                            code == 3 ? "Listo · Repetición evitada" :
                            code == 2 ? "Listo · Contexto ajustado" :
                            policy.level == ResponsePolicy.NORMAL ? "Local GGUF · Listo" : "Listo · "+policy.label());
                    if (error != null) {
                        response.setText(completed + "\n\n" + error);
                    }
                }
                response.setTextColor(overlayText);
                autoScroll();
            });
        });
    }

    private void post(int current, Runnable action) {
        main.post(() -> { if (!destroyed && epoch == current && !isFinishing()) action.run(); });
    }

    private void autoScroll() {
        responseScroll.postDelayed(() -> {
            if (!destroyed) responseScroll.scrollTo(0, Math.max(0, response.getHeight()-responseScroll.getHeight()));
        }, 32);
    }

    @Override protected void onResume() {
        super.onResume(); startRam();
    }

    @Override protected void onPause() {
        main.removeCallbacks(ramTick); super.onPause();
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        if (expanded) root.post(this::fitExpanded);
        else setPanelHeight(collapsedHeight());
    }

    private void dismiss() {
        hideKeyboard();
        if (request != null) request.cancel();
        finish();
        overridePendingTransition(0,0);
    }

    @Override public void onBackPressed() { dismiss(); }

    @Override protected void onDestroy() {
        destroyed = true; epoch++;
        if (request != null) request.cancel();
        if (resize != null) resize.cancel();
        main.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
