package ar.com.migue.localgguf;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.util.Log;
import java.io.*;
import java.util.*;
import java.util.function.Consumer;

final class ModelStore {
    private static final long RESERVE = 64L * 1024 * 1024;
    private final Context context;
    private final File dir;

    ModelStore(Context context) {
        this.context = context.getApplicationContext();
        dir = new File(context.getFilesDir(), "models");
    }

    File[] list() {
        File[] files = dir.listFiles((d, name) -> name.toLowerCase(Locale.ROOT).endsWith(".gguf"));
        if (files == null) return new File[0];
        Arrays.sort(files, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        return files;
    }

    File get(String name) {
        if (name == null || name.isEmpty()) return null;
        for (File file : list()) if (file.getName().equals(name)) return file;
        return null;
    }

    File importFile(Uri uri, Consumer<String> progress) throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("No se pudo crear la carpeta de modelos.");
        File[] stale = dir.listFiles((d, n) -> n.startsWith("import_") && n.endsWith(".part"));
        if (stale != null) for (File f : stale) if (!f.delete()) Log.w("LocalGGUF", "No se pudo limpiar importación previa");
        ContentResolver resolver = context.getContentResolver();
        String name = "modelo.gguf";
        long size = -1;
        try (Cursor c = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                if (!c.isNull(0)) name = c.getString(0);
                if (!c.isNull(1)) size = c.getLong(1);
            }
        } catch (Exception e) { Log.w("LocalGGUF", "No se pudo consultar metadata del documento", e); }
        if (name.matches("(?i).*-[0-9]{5}-of-[0-9]{5}\\.gguf")) throw new IOException("Esta versión admite GGUF de un solo archivo.");
        name = ModelValidation.sanitize(name);
        if (size > 0 && size > dir.getUsableSpace() - RESERVE) throw new IOException("Espacio libre insuficiente para copiar el modelo.");
        File dest = new File(dir, name);
        for (int i = 2; dest.exists(); i++) dest = new File(dir, name.substring(0, name.length() - 5) + "_" + i + ".gguf");
        File part = File.createTempFile("import_", ".part", dir);
        try {
            try (InputStream raw = resolver.openInputStream(uri)) {
                if (raw == null) throw new IOException("No se pudo abrir el archivo seleccionado.");
                try (BufferedInputStream in = new BufferedInputStream(raw, 1024 * 1024);
                     FileOutputStream fos = new FileOutputStream(part);
                     BufferedOutputStream out = new BufferedOutputStream(fos, 1024 * 1024)) {
                    byte[] header = new byte[8];
                    new DataInputStream(in).readFully(header);
                    ModelValidation.validateHeader(header);
                    out.write(header);
                    long total = 8, last = 0;
                    byte[] buffer = new byte[1024 * 1024];
                    int n;
                    while ((n = in.read(buffer)) != -1) {
                        if (n == 0) continue;
                        if (Thread.currentThread().isInterrupted()) throw new IOException("Importación cancelada.");
                        out.write(buffer, 0, n);
                        total += n;
                        long now = android.os.SystemClock.elapsedRealtime();
                        if (now - last >= 400) {
                            if (dir.getUsableSpace() < RESERVE) throw new IOException("Se agotó el espacio libre.");
                            progress.accept(size > 0 ? "Importando · " + Math.min(100, (int)(total * 100.0 / size)) + "%" :
                                    "Importando · " + prettySize(total));
                            last = now;
                        }
                    }
                    if (size > 0 && total != size) throw new IOException("El archivo leído está incompleto.");
                    out.flush(); fos.getFD().sync();
                }
            }
            if (!part.renameTo(dest)) throw new IOException("No se pudo guardar el modelo.");
            return dest;
        } finally { if (part.exists() && !part.delete()) Log.w("LocalGGUF", "No se pudo limpiar una copia parcial"); }
    }

    static String prettySize(long bytes) {
        return bytes >= (1L << 30) ? String.format(Locale.ROOT, "%.2f GB", bytes / (double)(1L << 30))
                : String.format(Locale.ROOT, "%.0f MB", bytes / 1048576.0);
    }
}
