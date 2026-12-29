package ar.com.migue.localgguf;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;
import android.os.PowerManager;
import java.time.ZonedDateTime;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Collect fresh, permission-free, on-device facts. No identifiers, GPS, or network. */
final class DeviceContext {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern(
            "EEEE dd/MM/yyyy HH:mm:ss XXX", new Locale("es", "AR"));

    static final class Reading {
        final LocalDate date;
        final String facts;
        final ResponsePolicy policy;
        Reading(LocalDate date, String facts, ResponsePolicy policy) {
            this.date = date; this.facts = facts; this.policy = policy;
        }
        String enrich(ChatSettings settings, String question, String previousQuestion, boolean festiveGreeting) {
            return PromptContext.smart(question, previousQuestion, settings.userName, settings.personalContext, facts,
                    policy.instruction(festiveGreeting), settings.contextMode);
        }
        String recovery(ChatSettings settings, String question, String previousQuestion, boolean festiveGreeting) {
            return PromptContext.recovery(question,previousQuestion,settings.userName,facts,
                    policy.instruction(festiveGreeting),settings.contextMode);
        }
    }

    static String snapshot(Context context, String paletteId) { return read(context, paletteId).facts; }

    static Reading read(Context context, String paletteId) {
        ZonedDateTime now = ZonedDateTime.now();
        int batteryPercent = -1, temperatureTenths = Integer.MIN_VALUE, thermalStatus = -1;
        boolean powerSaver = false;
        StringBuilder b = new StringBuilder();
        b.append("Fecha y hora local: ").append(DATE.format(now))
                .append(" (").append(now.getZone().getId()).append(")\n");
        b.append("Batería: ");
        try {
            Intent battery = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (battery == null) b.append("no disponible");
            else {
                int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                if (level >= 0 && scale > 0 && level <= scale) batteryPercent = Math.round(100f * level / scale);
                b.append(batteryPercent >= 0 ? batteryPercent + "%" : "nivel no disponible");
                temperatureTenths = battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
                int temperature = temperatureTenths;
                b.append(", temperatura ");
                if (temperature >= -400 && temperature <= 1000)
                    b.append(String.format(Locale.ROOT, "%.1f °C", temperature / 10f));
                else b.append("no disponible");
                int status = battery.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN);
                if (status == BatteryManager.BATTERY_STATUS_CHARGING) b.append(", cargando");
                else if (status == BatteryManager.BATTERY_STATUS_FULL) b.append(", carga completa");
                else if (status == BatteryManager.BATTERY_STATUS_DISCHARGING) b.append(", descargando");
                else if (status == BatteryManager.BATTERY_STATUS_NOT_CHARGING) b.append(", sin cargar");
            }
        } catch (RuntimeException ex) { b.append("no disponible"); }
        b.append("\nRAM: ");
        try {
            ActivityManager am = (ActivityManager)context.getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
            if (am != null) am.getMemoryInfo(info);
            RamSnapshot ram = new RamSnapshot(info.totalMem, info.availMem, info.lowMemory);
            if (ram.total > 0) {
                b.append(ram.used / 1048576).append(" MiB usada (estimada), ")
                    .append(ram.available / 1048576).append(" MiB disponible, ")
                    .append(ram.total / 1048576).append(" MiB total");
                if (ram.low) b.append(", memoria baja");
            } else b.append("no disponible");
        } catch (RuntimeException ex) { b.append("no disponible"); }
        try {
            PowerManager pm = (PowerManager)context.getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                powerSaver = pm.isPowerSaveMode();
                b.append("\nAhorro de batería: ").append(powerSaver ? "activo" : "inactivo");
                if (Build.VERSION.SDK_INT >= 29) {
                    thermalStatus = pm.getCurrentThermalStatus();
                    b.append("\nEstado térmico Android: ").append(thermalName(thermalStatus));
                }
            }
        } catch (RuntimeException ignored) {}
        b.append("\nDispositivo: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append("; Android ").append(Build.VERSION.RELEASE)
                .append("; idioma ").append(Locale.getDefault().toLanguageTag());
        UiPalette palette = UiPalette.get(paletteId);
        b.append("\nColor de interfaz: ").append(palette.name)
                .append(String.format(Locale.ROOT, " (#%06X)", palette.swatch & 0xffffff));
        ResponsePolicy policy = ResponsePolicy.choose(batteryPercent, temperatureTenths, powerSaver, thermalStatus);
        b.append("\nModo de respuesta: ").append(policy.label());
        return new Reading(now.toLocalDate(), b.toString(), policy);
    }

    private static String thermalName(int status) {
        switch (status) {
            case 0: return "normal";
            case 1: return "leve";
            case 2: return "moderado";
            case 3: return "severo";
            case 4: return "crítico";
            case 5: return "emergencia";
            case 6: return "apagado térmico";
            default: return "no disponible";
        }
    }
    private DeviceContext() {}
}
