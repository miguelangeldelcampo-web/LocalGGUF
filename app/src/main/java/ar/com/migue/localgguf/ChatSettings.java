package ar.com.migue.localgguf;

import android.content.SharedPreferences;

final class ChatSettings {
    static final int[] CONTEXTS = {512, 1024, 2048, 4096};
    static final int[] OUTPUTS = {64, 128, 256, 512, 1024};
    static final String[] TEMPLATES = {"auto", "chatml", "llama3", "gemma", "phi3", "llama2", "mistral-v3"};
    static final int CONTEXT_SMART=0, CONTEXT_FULL=1, CONTEXT_DIRECT=2;
    static final String[] CONTEXT_MODES={"Inteligente (recomendado)", "Completo (todos los datos)", "Directo (sin contexto ni historial)"};
    int context, maxTokens, threads, contextMode, idleMinutes;
    float temperature;
    String template, palette, userName, personalContext;

    ChatSettings(SharedPreferences p) {
        idleMinutes=ModelResidencyPolicy.clampMinutes(p.getInt("idle_minutes",ModelResidencyPolicy.DEFAULT_MINUTES));
        context = p.getInt("context", 1024);
        contextMode = Math.max(0,Math.min(2,p.getInt("contextMode",CONTEXT_SMART)));
        maxTokens = p.getInt("maxTokens", 256);
        threads = Math.max(1, Math.min(8, p.getInt("threads", Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() - 1)))));
        temperature = Math.max(0, Math.min(2, p.getFloat("temperature", 0.7f)));
        // One-time migration: remove stale template choices from older versions.
        if (!p.getBoolean("template_auto_v050", false)) {
            template = "auto";
            p.edit().putString("template", template).putBoolean("template_auto_v050", true).apply();
        } else template = p.getString("template", "auto");
        palette = UiPalette.get(p.getString("palette", UiPalette.DEFAULT_ID)).id;
        userName = PromptContext.limit(p.getString("userName", ""), PromptContext.MAX_NAME);
        personalContext = PromptContext.limit(p.getString("personalContext", ""), PromptContext.MAX_PERSONAL);
    }

    void save(SharedPreferences p) {
        p.edit().putInt("context", context).putInt("contextMode",contextMode).putInt("maxTokens", maxTokens)
                .putInt("idle_minutes",idleMinutes).putInt("threads", threads).putFloat("temperature", temperature)
                .putString("template", template).putString("palette", palette)
                .putString("userName", userName).putString("personalContext", personalContext).apply();
    }
}
