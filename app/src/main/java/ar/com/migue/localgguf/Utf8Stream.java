package ar.com.migue.localgguf;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/** Never publish an incomplete multi-byte Unicode code point between tokens. */
final class Utf8Stream {
    private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    void add(byte[] data) { bytes.write(data, 0, data.length); }
    String snapshot(boolean done) {
        byte[] a = bytes.toByteArray();
        int end = a.length;
        if (!done && end > 0) {
            int i = end - 1;
            while (i >= 0 && (a[i] & 0xC0) == 0x80) i--;
            if (i >= 0) {
                int b = a[i] & 0xFF;
                int n = b < 0x80 ? 1 : b >= 0xC2 && b <= 0xDF ? 2 :
                        b >= 0xE0 && b <= 0xEF ? 3 : b >= 0xF0 && b <= 0xF4 ? 4 : 1;
                if (end - i < n) end = i;
            }
        }
        return new String(a, 0, end, StandardCharsets.UTF_8);
    }
}
