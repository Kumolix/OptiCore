package dev.corelix.installer;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Список доступных установок из GitHub Releases и запуск выбранной (скачивает её установщик и вызывает его). */
final class Releases {
    private static final String API = "https://api.github.com/repos/Kumolix/OptiCore/releases?per_page=100";
    private static final Pattern ASSET = Pattern.compile("corelix-installer-(v[0-9][0-9.]*)(?:-mc([0-9][0-9a-z.]*))?\\.jar");
    /** Релизы до появления суффикса -mc содержали только эту версию Minecraft. */
    private static final String DEFAULT_MC = "1.21.3";

    private Releases() {}

    /** Одна установка: версия Corelix и версия Minecraft; url == null значит «встроенная в этот jar». */
    static final class Entry {
        final String tag;
        final String mc;
        final String url;
        /** true: установщик универсальный (с 0.8.0), версия Minecraft и FabriCore передаются в install. */
        final boolean universal;

        Entry(String tag, String mc, String url) {
            this(tag, mc, url, false);
        }

        Entry(String tag, String mc, String url, boolean universal) {
            this.tag = tag;
            this.mc = mc;
            this.url = url;
            this.universal = universal;
        }

        boolean embedded() {
            return url == null;
        }

        @Override
        public String toString() {
            return "Corelix " + tag + "  /  Minecraft " + mc + (embedded() ? "  (встроенная)" : "");
        }
    }

    /** Сравнение номеров вида 1.21.3 / v0.6.0 по числам (нечисловые куски сравниваются как текст). */
    static int compareVersions(String a, String b) {
        String[] x = a.replaceFirst("^v", "").split("[.\\-]");
        String[] y = b.replaceFirst("^v", "").split("[.\\-]");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            String p = i < x.length ? x[i] : "0";
            String q = i < y.length ? y[i] : "0";
            int c;
            if (p.matches("\\d+") && q.matches("\\d+")) {
                c = Long.compare(Long.parseLong(p), Long.parseLong(q));
            } else {
                c = p.compareTo(q);
            }
            if (c != 0) {
                return c;
            }
        }
        return 0;
    }

    /** Сначала новые версии Corelix, внутри одной - новые версии Minecraft. */
    static final Comparator<Entry> ORDER = (a, b) -> {
        int c = compareVersions(b.tag, a.tag);
        return c != 0 ? c : compareVersions(b.mc, a.mc);
    };

    /** Находит установщики во всех релизах. Бросает IOException без сети. */
    @SuppressWarnings("unchecked")
    static List<Entry> fetch() throws IOException, InterruptedException {
        HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.ALWAYS).build();
        HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(API))
                .header("Accept", "application/vnd.github+json").build(), HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() != 200) {
            throw new IOException("GitHub ответил HTTP " + r.statusCode());
        }
        return parse(Json.parse(r.body()), url -> {
            try {
                HttpResponse<String> v = http.send(HttpRequest.newBuilder(URI.create(url)).build(), HttpResponse.BodyHandlers.ofString());
                return v.statusCode() == 200 ? v.body() : "";
            } catch (IOException | InterruptedException e) {
                return "";
            }
        });
    }

    /** Список версий Minecraft релиза из его файла corelix-versions.txt: по одной в строке. */
    static List<String> parseVersions(String text) {
        List<String> out = new ArrayList<>();
        for (String line : text.split("\\R")) {
            String v = line.trim();
            if (v.matches("[0-9][0-9A-Za-z._-]{0,15}")) {
                out.add(v);
            }
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    static List<Entry> parse(Object json, java.util.function.Function<String, String> fetchText) {
        List<Entry> out = new ArrayList<>();
        for (Object rel : (List<Object>) json) {
            Map<String, Object> m = (Map<String, Object>) rel;
            if (Boolean.TRUE.equals(m.get("draft"))) {
                continue;
            }
            Object assets = m.get("assets");
            if (!(assets instanceof List)) {
                continue;
            }
            String versionsUrl = null;
            for (Object a : (List<Object>) assets) {
                Map<String, Object> am = (Map<String, Object>) a;
                if ("corelix-versions.txt".equals(am.get("name"))) {
                    versionsUrl = String.valueOf(am.get("browser_download_url"));
                }
            }
            List<String> universalMcs = versionsUrl != null ? parseVersions(fetchText.apply(versionsUrl)) : new ArrayList<>();
            for (Object a : (List<Object>) assets) {
                Map<String, Object> am = (Map<String, Object>) a;
                Matcher mt = ASSET.matcher(String.valueOf(am.get("name")));
                if (!mt.matches()) {
                    continue;
                }
                String url = String.valueOf(am.get("browser_download_url"));
                if (mt.group(2) == null && versionsUrl != null) {
                    for (String mc : universalMcs) {
                        out.add(new Entry(mt.group(1), mc, url, true));
                    }
                } else {
                    out.add(new Entry(mt.group(1), mt.group(2) != null ? mt.group(2) : DEFAULT_MC, url));
                }
            }
        }
        out.sort(ORDER);
        return out;
    }

    /** Скачивает установщик выбранной версии и вызывает его {@code Installer.install}. */
    static void installOnline(Entry e, Path mcDir, boolean fabricore, Consumer<String> log) throws Exception {
        log.accept("Скачиваю установщик " + e.tag + " для " + e.mc + "...");
        Path tmp = Files.createTempFile("corelix-installer-" + e.tag + "-" + e.mc, ".jar");
        tmp.toFile().deleteOnExit();
        HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.ALWAYS).build();
        HttpResponse<InputStream> r = http.send(HttpRequest.newBuilder(URI.create(e.url)).build(),
                HttpResponse.BodyHandlers.ofInputStream());
        if (r.statusCode() != 200) {
            throw new IOException("HTTP " + r.statusCode() + " для " + e.url);
        }
        try (InputStream in = r.body()) {
            Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
        }
        try (URLClassLoader cl = new URLClassLoader(new URL[] {tmp.toUri().toURL()}, ClassLoader.getPlatformClassLoader())) {
            Class<?> c = cl.loadClass("dev.corelix.installer.Installer");
            try {
                if (e.universal) {
                    Method m = c.getMethod("install", Path.class, String.class, boolean.class, boolean.class, Consumer.class);
                    m.invoke(null, mcDir, e.mc, fabricore, true, log);
                } else {
                    Method m = c.getMethod("install", Path.class, boolean.class, Consumer.class);
                    m.invoke(null, mcDir, true, log);
                }
            } catch (java.lang.reflect.InvocationTargetException ex) {
                Throwable t = ex.getCause() != null ? ex.getCause() : ex;
                throw t instanceof Exception ? (Exception) t : new RuntimeException(t);
            }
        }
    }
}
