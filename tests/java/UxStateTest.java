import com.ex30.batarya.UxState;
// Sade Java testi (Android SDK gerekmez): javac + java ile çalışır, CI'da da
public class UxStateTest {
    static int fail = 0, pass = 0;
    static void eq(String ad, Object beklenen, Object gercek) {
        if (java.util.Objects.equals(beklenen, gercek)) { pass++; System.out.println("ok   " + ad); }
        else { fail++; System.out.println("FAIL " + ad + " — beklenen " + beklenen + ", gelen " + gercek); }
    }
    public static class Kisitli { public boolean isRequiresDistractionOptimization() { return true; } }
    public static class Serbest { public boolean isRequiresDistractionOptimization() { return false; } }
    public static class Yontemsiz { }
    public static class Patlayan { public boolean isRequiresDistractionOptimization() { throw new SecurityException("izin yok"); } }
    public static void main(String[] a) {
        eq("kısıtlı → TRUE", Boolean.TRUE, UxState.restricted(new Kisitli()));
        eq("serbest → FALSE", Boolean.FALSE, UxState.restricted(new Serbest()));
        eq("null → bilinmiyor (null)", null, UxState.restricted(null));
        eq("yöntem yok → bilinmiyor (null)", null, UxState.restricted(new Yontemsiz()));
        eq("istisna → bilinmiyor (null)", null, UxState.restricted(new Patlayan()));
        eq("son hata kaydedilir", true, UxState.lastError() != null && UxState.lastError().contains("SecurityException"));
        System.out.println("# pass " + pass + " fail " + fail);
        if (fail > 0) System.exit(1);
    }
}
