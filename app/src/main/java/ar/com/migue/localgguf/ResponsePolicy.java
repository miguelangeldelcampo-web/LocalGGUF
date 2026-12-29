package ar.com.migue.localgguf;

import java.time.LocalDate;
import java.util.Locale;

/** Local context-aware behavior. Thresholds are app policy, not hardware safety limits. */
final class ResponsePolicy {
    static final int NORMAL = 0, ECONOMY = 1, VERY_SHORT = 2;
    final int level;
    private ResponsePolicy(int level) { this.level = level; }

    // temperatureTenths is Android's reported battery temperature in tenths of a degree.
    // Thermal values correspond to Android's PowerManager status; -1 = unavailable.
    static ResponsePolicy choose(int batteryPercent, int temperatureTenths,
                                 boolean batterySaver, int thermalStatus) {
        boolean knownLevel = batteryPercent >= 0 && batteryPercent <= 100;
        boolean knownTemp = temperatureTenths >= -400 && temperatureTenths <= 1000;
        if ((knownLevel && batteryPercent <= 10) ||
                (knownTemp && temperatureTenths >= 450) || thermalStatus >= 3)
            return new ResponsePolicy(VERY_SHORT);
        if ((knownLevel && batteryPercent <= 20) ||
                (knownTemp && temperatureTenths >= 400) || batterySaver || thermalStatus >= 2)
            return new ResponsePolicy(ECONOMY);
        return new ResponsePolicy(NORMAL);
    }

    int maxTokens(int configured) {
        int cap = level == VERY_SHORT ? 48 : level == ECONOMY ? 96 : Integer.MAX_VALUE;
        return Math.max(1, Math.min(configured, cap));
    }
    int threads(int configured) { return level == NORMAL ? configured : Math.min(configured, 2); }
    String label() {
        return level == VERY_SHORT ? "Respuesta muy breve" :
                level == ECONOMY ? "Respuesta breve" : "Respuesta normal";
    }
    String instruction(boolean festiveGreeting) {
        String base = "Continuá esta conversación usando los turnos anteriores. " +
                "Usá los datos actuales cuando sean relevantes; no repitas saludos ni datos porque sí. ";
        if (level == VERY_SHORT)
            base += "Por energía o temperatura, respondé en una frase breve y completa. ";
        else if (level == ECONOMY)
            base += "Por energía o temperatura, respondé en una o dos frases breves y completas. ";
        if (festiveGreeting) base += "La interfaz agregará el saludo festivo; no lo repitas. ";
        return base.trim();
    }

    static String holiday(LocalDate date) {
        int m = date.getMonthValue(), d = date.getDayOfMonth();
        if (m == 12 && (d == 24 || d == 25)) return "Feliz Navidad";
        if (m == 1 && d == 1) return "Feliz Año Nuevo";
        return "";
    }
    static String greeting(LocalDate date, String name, String alreadyGreetedDate) {
        String holiday = holiday(date);
        if (holiday.isEmpty() || date.toString().equals(alreadyGreetedDate)) return "";
        String clean = PromptContext.limit(name, PromptContext.MAX_NAME).replaceAll("[\\r\\n]+", " ");
        return "¡" + holiday + (clean.isEmpty() ? "" : ", " + clean) + "!";
    }

    /** The deterministic prefix is only displayed if the model actually supplied text. */
    static String decorate(String greeting, String raw) {
        if (raw == null || raw.trim().isEmpty()) return raw == null ? "" : raw;
        if (greeting.isEmpty()) return raw;
        String body = raw.trim();
        String normalized = body.toLowerCase(Locale.ROOT);
        String desired = greeting.toLowerCase(Locale.ROOT);
        if (normalized.startsWith(desired)) {
            String rest = body.substring(greeting.length()).trim();
            return rest.isEmpty() ? greeting : greeting + "\n\n" + rest;
        }
        // Avoid a second plain holiday greeting if the model produced it itself.
        for (String holiday : new String[]{"Feliz Navidad", "Feliz Año Nuevo"}) {
            for (String variant : new String[]{"¡"+holiday+"!", holiday+"!", holiday+"."}) {
                if (greeting.startsWith("¡"+holiday) && normalized.startsWith(variant.toLowerCase(Locale.ROOT))) {
                    String rest = body.substring(variant.length()).trim();
                    return rest.isEmpty() ? greeting : greeting+"\n\n"+rest;
                }
            }
        }
        return greeting + "\n\n" + body;
    }
}
