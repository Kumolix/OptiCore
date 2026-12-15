package dev.corelix.remap;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** Мелкие замены API Java 9+, чтобы загрузчик работал на Java 8. */
final class RIo {
    private RIo() {}

    static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(32, in.available()));
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    static boolean blank(String s) {
        return s == null || s.trim().isEmpty();
    }

    static String repeat(String s, int n) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) {
            b.append(s);
        }
        return b.toString();
    }
}
