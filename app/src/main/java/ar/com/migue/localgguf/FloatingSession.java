package ar.com.migue.localgguf;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

/** Process-local session, used on Android's main thread only. Never persisted to disk. */
final class FloatingSession {
    static final FloatingSession INSTANCE = new FloatingSession();
    static final int MAX_TURNS = 50;
    private final ArrayList<String> turns = new ArrayList<>();
    private String modelKey = "", greetedDate = "";

    static final class Prepared {
        final String[] roles;
        final byte[][] messages;
        Prepared(String[] roles, byte[][] messages) {
            this.roles = roles; this.messages = messages;
        }
    }

    void selectModel(String key) {
        String next = key == null ? "" : key;
        if (!modelKey.equals(next)) {
            clear();
            modelKey = next;
        }
    }
    void clear() { turns.clear(); greetedDate = ""; }
    void clearIfModel(String key) { if (modelKey.equals(key)) clear(); }
    String greetedDate() { return greetedDate; }
    int size() { return turns.size()/2; }

    Prepared prepare(String question) {
        // Preparing a request never creates an unfinished turn. Dismiss/stop/error
        // can therefore leave the preceding valid history untouched.
        int size = turns.size() + 1;
        String[] roles = new String[size];
        byte[][] messages = new byte[size][];
        for (int i=0; i<turns.size(); i++) {
            roles[i] = i%2 == 0 ? "user" : "assistant";
            String value = i%2 == 0 ? PromptContext.safe(turns.get(i)) : turns.get(i);
            messages[i] = value.getBytes(StandardCharsets.UTF_8);
        }
        roles[size-1] = "user";
        messages[size-1] = PromptContext.safe(question).getBytes(StandardCharsets.UTF_8);
        return new Prepared(roles,messages);
    }

    void append(String question, String reply, String holidayDate) {
        if (reply == null || reply.trim().isEmpty()) return;
        while (turns.size() >= MAX_TURNS*2) { turns.remove(0); turns.remove(0); }
        turns.add(question); turns.add(reply);
        if (holidayDate != null && !holidayDate.isEmpty()) greetedDate = holidayDate;
    }
}
