package ar.com.migue.localgguf;

import java.io.IOException;
import java.util.Locale;

final class ModelValidation {
    static void validateHeader(byte[] h) throws IOException {
        if (h.length < 8 || h[0] != 'G' || h[1] != 'G' || h[2] != 'U' || h[3] != 'F')
            throw new IOException("El archivo no tiene una cabecera GGUF válida.");
        int version = (h[4] & 255) | ((h[5] & 255) << 8) | ((h[6] & 255) << 16) | ((h[7] & 255) << 24);
        if (version != 2 && version != 3) throw new IOException("Versión GGUF no admitida: " + version);
    }

    static String sanitize(String s) {
        String name = s.replaceAll("[^\\p{L}\\p{N} ._()\\-]", "_").trim();
        if (name.toLowerCase(Locale.ROOT).endsWith(".gguf")) name = name.substring(0, name.length() - 5);
        name = name.replaceAll("^\\.+", "").trim();
        if (name.isEmpty()) name = "modelo";
        // limit UTF-8 filename length as well as character count
        if (name.length() > 60) name = name.substring(0, 60);
        return name + ".gguf";
    }

    private ModelValidation() {}
}
