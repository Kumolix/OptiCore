package dev.corelix.installer;

import java.util.List;

public final class ReleasesTest {
    public static void main(String[] a) {
        String json = "[{\"assets\":[{\"name\":\"corelix-installer-v0.5.1.jar\",\"browser_download_url\":\"u1\"},{\"name\":\"corelix-bundle.zip\",\"browser_download_url\":\"x\"}]},"
                + "{\"assets\":[{\"name\":\"corelix-installer-v0.6.0.jar\",\"browser_download_url\":\"u2\"},"
                + "{\"name\":\"corelix-installer-v0.6.0-mc1.20.1.jar\",\"browser_download_url\":\"u3\"},"
                + "{\"name\":\"corelix-installer-v0.6.0-mc1.21.8.jar\",\"browser_download_url\":\"u4\"}]},"
                + "{\"assets\":[{\"name\":\"corelix-installer-v0.8.0.jar\",\"browser_download_url\":\"u5\"},{\"name\":\"corelix-versions.txt\",\"browser_download_url\":\"vv\"}]},"
                + "{\"draft\":true,\"assets\":[{\"name\":\"corelix-installer-v9.0.0.jar\",\"browser_download_url\":\"no\"}]}]";
        List<Releases.Entry> l = Releases.parse(Json.parse(json), u -> "1.21.3\n1.20.1\n1.21.11\n");
        StringBuilder sb = new StringBuilder();
        for (Releases.Entry e : l) {
            sb.append(e.tag).append('/').append(e.mc).append(' ');
        }
        String want = "v0.8.0/1.21.11 v0.8.0/1.21.3 v0.8.0/1.20.1 v0.6.0/1.21.8 v0.6.0/1.21.3 v0.6.0/1.20.1 v0.5.1/1.21.3 ";
        if (!sb.toString().equals(want)) {
            System.out.println("ОЖИДАЛОСЬ " + want + "\nПОЛУЧЕНО  " + sb);
            System.exit(1);
        }
        if (Releases.compareVersions("v0.10.0", "v0.9.0") <= 0 || Releases.compareVersions("1.9", "1.21") >= 0) {
            System.out.println("сравнение версий неверно");
            System.exit(1);
        }
        System.out.println("список версий: порядок верный");
    }
}
