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
    private TextView resourceChip;
    private AppComposer appComposer;
    private AssistantBlur blur;
    private boolean resumed;
    private final Runnable ramTick=new Runnable() {
        @Override public void run() {
            if (destroyed || !resumed || resourceChip==null) return;
            updateRam();
            main.postDelayed(this,2000);
        }
    };
    private final Handler main = new Handler(Looper.getMainLooper());
    private final FloatingSession session = FloatingSession.INSTANCE;
    private FrameLayout root;
    private LinearLayout panel, responseRegion;
    private TailScrollView responseScroll;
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
        blur=new AssistantBlur(getWindow(),getWindowManager(),getResources().getDisplayMetrics().density);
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
        ResourceMeter.show(resourceChip,ResourceMeter.read(this));
    }
    private void startRam() {
        main.removeCallbacks(ramTick);
        if(resumed) main.post(ramTick);
    }
    
    private GradientDrawable panelBackground(boolean open) {

        GradientDrawable gradient=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,palette.floatingGradient());
        gradient.setCornerRadius(dp(23));
        return gradient;
    }

    private int dp(float x) { return Math.round(x * getResources().getDisplayMetrics().density); }

    private GradientDrawable rounded(int fill, int radius, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill==Color.TRANSPARENT?Color.TRANSPARENT:UiPalette.readableAlpha(fill,214,UiPalette.legible(palette.sourceText,fill))); d.setCornerRadius(dp(radius));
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
        if(appComposer!=null){appComposer.close();appComposer=null;}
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
        TextView fresh = action("+", "Nueva conversación", Color.TRANSPARENT, overlayText, () -> {
            RoundedMenus.builder(this,palette).setTitle("¿Nueva conversación?")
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

        responseScroll = new TailScrollView(this);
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
        openApp.setOnLongClickListener(v->{if(!busy){WindowMode.open(this,input.getText().toString());dismiss();}return true;});
        responseRegion.addView(openApp, new LinearLayout.LayoutParams(-1, -2));
        panel.addView(responseRegion, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout composer = horizontal();
        composer.setBackground(rounded(palette.card, 18, palette.border));
        composer.setPadding(dp(8), dp(2), dp(4), dp(2));
        input = new EditText(this);
        input.setTextColor(palette.cardText); input.setHintTextColor(palette.cardMuted);
        input.setTextSize(16); input.setHint("App o mensaje…");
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
        send.setOnLongClickListener(v->{openFloatingFromComposer();return true;});
        appComposer=new AppComposer(this,input,palette,()->{
            controls();
            if(!expanded&&panel!=null)setPanelHeight(collapsedHeight());
            else if(expanded)root.post(this::fitExpanded);
        });
        appComposer.setFloatingOpened(()->{input.setText("");dismiss();});
        panel.addView(appComposer.view(),new LinearLayout.LayoutParams(-1,dp(34)));
        resourceChip=label("",11,palette.cardText,true);
        resourceChip.setGravity(Gravity.CENTER);resourceChip.setMaxLines(2);
        resourceChip.setEllipsize(android.text.TextUtils.TruncateAt.END);
        resourceChip.setPadding(dp(9),0,dp(9),0);
        resourceChip.setBackground(rounded(palette.card,12,palette.border));
        LinearLayout.LayoutParams metricLp=new LinearLayout.LayoutParams(-2,metricHeight());
        metricLp.gravity=Gravity.END;metricLp.bottomMargin=dp(3);
        panel.addView(resourceChip,metricLp);
        panel.addView(composer, new LinearLayout.LayoutParams(-1, dp(50)));
        updateRam();
        if(resumed)appComposer.resume();
        root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            if (expanded && b-t != ob-ot) fitExpanded();
        });
    }

    private int metricHeight(){return dp(30*Math.max(1f,getResources().getConfiguration().fontScale));}
    private int collapsedHeight() { return dp(68)+metricHeight()+(appComposer!=null&&appComposer.visible()?dp(34):0); }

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
            // No elevation or opaque border; alpha never falls below 20% opacity.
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
        startRam();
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
        panel.animate().cancel();
        panel.setAlpha(0f); panel.setTranslationY(dp(12));
        panel.animate().alpha(1f).translationY(0f).setDuration(300)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    private void controls() {
        AppSearch.Entry target=appComposer==null?null:appComposer.target();
        boolean matches=appComposer!=null&&appComposer.hasMatches();
        send.setText(busy?"■":target!=null?"↗":matches?"…":"↑");
        send.setContentDescription((busy?"Detener respuesta":target!=null?"Abrir "+target.label:matches?"Elegir aplicación":"Enviar")+"; mantené pulsado para ventana flotante");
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

    private void openFloatingFromComposer(){
        if(busy){android.widget.Toast.makeText(this,"Esperá a que termine la respuesta.",android.widget.Toast.LENGTH_SHORT).show();return;}
        AppSearch.Entry target=appComposer==null?null:appComposer.target();
        if(target!=null){appComposer.launchFloating(target);return;}
        if(appComposer!=null&&appComposer.hasMatches()){appComposer.choose(true,true);return;}
        String draft=input.getText().toString();
        if(appComposer!=null&&appComposer.isLoading()&&!draft.trim().isEmpty()&&!AppSearch.forceChat(draft)){
            android.widget.Toast.makeText(this,"Buscando aplicaciones…",android.widget.Toast.LENGTH_SHORT).show();return;
        }
        hideKeyboard();WindowMode.open(this,draft);dismiss();
    }

    private void submit() {
        if (destroyed) return;
        if (busy) {
            if (request != null) request.cancel();
            state.setText("Deteniendo…");
            return;
        }
        String draftText=input.getText().toString().replace("\u0000","").trim();
        if(draftText.isEmpty())return;
        if(appComposer!=null){
            AppSearch.Entry app=appComposer.target();
            if(app!=null){
                if(appComposer.launch(app)){input.setText("");dismiss();}
                else android.widget.Toast.makeText(this,"No se pudo abrir "+app.label,android.widget.Toast.LENGTH_SHORT).show();
                return;
            }
            if(appComposer.hasMatches()){appComposer.choose(true);return;}
            if(appComposer.isLoading()&&!AppSearch.forceChat(draftText)){
                android.widget.Toast.makeText(this,"Buscando aplicaciones… Volvé a enviar.",android.widget.Toast.LENGTH_SHORT).show();return;
            }
        }
        String prompt=AppSearch.chatText(draftText);
        if(prompt.isEmpty())return;
        input.setText("");
        hideKeyboard();
        root.requestFocus();
        expand();
        responseScroll.scrollTo(0, 0);
        responseScroll.followLatest();
        openApp.setVisibility(View.GONE);
        response.setText("Preparando respuesta…");
        response.setTextColor(overlayText);
        state.setTextColor(overlayStatus);
        state.setText("Local GGUF · Procesando");
        File file = ModelSelection.resolve(new ModelStore(this),prefs);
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
        final String priorQuestion=ReplyQuality.prior(prepared,-3), priorAnswer=ReplyQuality.prior(prepared,-2);
        final String recovery=device.recovery(settings,prompt,priorQuestion,!greeting.isEmpty());
        prepared[prepared.length - 1] = device.enrich(settings,prompt,priorQuestion,!greeting.isEmpty()).getBytes(StandardCharsets.UTF_8);
        if (policy.level != ResponsePolicy.NORMAL) state.setText(policy.label()+" · Procesando");
        final int current = epoch;
        final ModelRuntime.Request job = new ModelRuntime.Request();
        request = job; busy = true; controls();
        ModelRuntime.WORKER.execute(() -> {
            ChatInference.Result result=ChatInference.generate(job,file,preparedRoles,prepared,settings.template,settings.context,
                    policy.maxTokens(settings.maxTokens),policy.threads(settings.threads),settings.temperature,settings.contextMode,
                    prompt,priorQuestion,priorAnswer,recovery,(raw,retry)->{
                String value=ResponsePolicy.decorate(greeting,raw);
                post(current,()->{
                    if(retry && raw.isEmpty()){
                        state.setText("Repetición · Reformulando"); response.setText("Reformulando consulta…");
                    } else if(!value.trim().isEmpty()){
                        state.setText(retry?"Generando consulta reformulada…":
                                policy.level==ResponsePolicy.NORMAL?"Local GGUF · Generando":policy.label()+" · Generando");
                        response.setText(value); response.setTextColor(overlayText); autoScroll();
                    }
                });
            });
            if(result.failure==null&&result.code>=0&&!result.raw.trim().isEmpty())ModelSelection.markUsed(prefs,file);
            final String completed=ResponsePolicy.decorate(greeting,result.raw);
            final String error=result.failure;
            final int code=result.code;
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
                            code == 4 ? "Repetición · Probá modo Directo" :
                            code == 3 ? "Listo · Repetición evitada" :
                            code == 2 ? "Listo · Contexto ajustado" :
                            result.retried ? "Listo · Consulta reformulada" :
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
        if(!destroyed&&responseScroll!=null)responseScroll.requestTail();
    }

    @Override protected void onResume() {
        super.onResume(); if(blur!=null)blur.start(); LocalGgufApplication.refreshPower(this); resumed=true;if(appComposer!=null)appComposer.resume();startRam();
    }

    @Override protected void onPause() {
        if(blur!=null)blur.stop();
        resumed=false;if(appComposer!=null)appComposer.pause();main.removeCallbacks(ramTick); super.onPause();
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
        if(blur!=null)blur.stop();
        if(panel!=null)panel.animate().cancel();
        if(appComposer!=null)appComposer.close();
        if (request != null) request.cancel();
        if (resize != null) resize.cancel();
        main.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
