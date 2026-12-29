package ar.com.migue.localgguf;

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
    private PromptContext() {}
}
