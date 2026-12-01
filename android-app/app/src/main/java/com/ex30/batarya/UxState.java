package com.ex30.batarya;

/** Sürüş kısıtlaması (CarUxRestrictions) okuması: TRUE kısıtlı, FALSE serbest, null bilinmiyor (yansıtma başarısız). Android'e bağımlı değil, sade Java ile test edilir. */
public final class UxState {
    private static volatile String lastError;
    private UxState() { }

    public static Boolean restricted(Object r) {
        if (r == null) return null;
        try {
            Object v = r.getClass().getMethod("isRequiresDistractionOptimization").invoke(r);
            return v instanceof Boolean ? (Boolean) v : null;
        } catch (Throwable t) {
            Throwable c = t instanceof java.lang.reflect.InvocationTargetException && t.getCause() != null ? t.getCause() : t;
            lastError = c.getClass().getSimpleName() + (c.getMessage() != null ? ": " + c.getMessage() : "");
            return null;
        }
    }

    public static String lastError() { return lastError; }
}
