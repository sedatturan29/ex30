package com.ex30.batarya;

import java.util.Map;

/** Araç özelliği aboneliğinin durum metni ve yeniden deneme kararı (Android'e bağımlı değil, sade Java ile test edilir). */
public final class CarStatus {
    private CarStatus() { }

    public static String summary(int n, Map<String, Integer> errors) {
        StringBuilder s = new StringBuilder().append(Math.max(0, n)).append(" araç özelliği okunuyor");
        if (errors != null && !errors.isEmpty()) {
            s.append(" · okunamayan: ");
            boolean first = true;
            for (Map.Entry<String, Integer> e : errors.entrySet()) {
                if (!first) s.append(", ");
                s.append(e.getValue()).append(' ').append(e.getKey());
                first = false;
            }
        }
        return s.toString();
    }

    /** n özellik okundu, tries deneme yapıldı: yeniden denensin mi */
    public static boolean shouldRetry(int n, int tries, int max) { return n <= 0 && tries < max; }
}
