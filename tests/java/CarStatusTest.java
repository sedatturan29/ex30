import com.ex30.batarya.CarStatus;
import java.util.LinkedHashMap;
public class CarStatusTest {
    static int fail = 0, pass = 0;
    static void eq(String ad, Object b, Object g) { if (java.util.Objects.equals(b, g)) { pass++; System.out.println("ok   " + ad); } else { fail++; System.out.println("FAIL " + ad + " — beklenen " + b + ", gelen " + g); } }
    public static void main(String[] a) {
        LinkedHashMap<String,Integer> e = new LinkedHashMap<>();
        eq("hata yok → yalnız sayı", "35 araç özelliği okunuyor", CarStatus.summary(35, e));
        e.put("SecurityException", 112); e.put("IllegalArgumentException", 3);
        eq("hata sebepleri yazılır", "0 araç özelliği okunuyor · okunamayan: 112 SecurityException, 3 IllegalArgumentException", CarStatus.summary(0, e));
        eq("null harita → yalnız sayı", "0 araç özelliği okunuyor", CarStatus.summary(0, null));
        eq("negatif sayı 0 yazılır", "0 araç özelliği okunuyor", CarStatus.summary(-4, null));
        // yeniden deneme: özellik okunduysa deneme yok; okunamadıysa en çok max kez
        eq("özellik varsa deneme yok", false, CarStatus.shouldRetry(5, 0, 30));
        eq("0 özellik, ilk deneme", true, CarStatus.shouldRetry(0, 0, 30));
        eq("0 özellik, son deneme", true, CarStatus.shouldRetry(0, 29, 30));
        eq("deneme hakkı bitti", false, CarStatus.shouldRetry(0, 30, 30));
        eq("negatif deneme sayısı da denenir", true, CarStatus.shouldRetry(0, -1, 30));
        System.out.println("# pass " + pass + " fail " + fail);
        if (fail > 0) System.exit(1);
    }
}
