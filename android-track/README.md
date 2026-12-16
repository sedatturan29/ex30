# EX30 Track — Real Life Racing HUD

Gerçek pistte iRacing tarzı canlı tur süresi, delta, sektör ve tahmini tur gösteren native Android uygulaması.
Hedef: Volvo EX30 dikey orta ekranı (Android Automotive OS) ve Android telefon.

## Pist, Performans ve Kayıtlar

**Pist** sekmesinde İstanbul Park ve Körfez hazır gelir. [Harita kaynağı ve çizgiler](core/timing/CIRCUITS.md) · [ODbL kapsamındaki koordinatlar](core/timing/src/main/kotlin/com/ex30/track/timing/Circuits.kt). Körfez’de pit düzlüğünde sanal çizgi kullanılır. Resmî sektörler tanımlı değildir. Diğer pistler için Öğren seçilebilir. Pist kaydını başlatmak yalnızca tur ölçümlerini etkinleştirir.

**Performans** sekmesinde GPS veya GPS + IMU seçip kaydı başlatın. Bu mod yalnız kapalı pist içindir. AAOS Sürüş ekranındaki başlat düğmesi pist oturumu açar. Performans kaydı yalnız ana uygulamadaki bu sekmeden başlatılır. GPS hız vermiyorsa performans ölçümü yapılmaz. 0–100 km/sa ve 400 m için son duruş örneği (≤0,5 m/sn) başlangıç kabul edilir. 100–200 hızlanma ve 100–0 frenleme süreleri eşik geçişlerinden kestirilir. Frenleme bitişi 0,5 m/sn kabul edilir. Mesafe ardışık hızların trapez integraliyle hesaplanır. 250 ms veya 10 m aralığını aşan sonuçlar seyrek olarak işaretlenir. 2,5 saniyeyi aşan kesinti veya hatalı örnek denemeyi keser.

Eğim yaklaşık olarak yükseklik farkının mesafeye oranıdır. Canlı değer için en az 50 m gerekir, son yaklaşık 100 m kullanılır. Her sonuç kendi başlangıç ve bitiş yüksekliğini kullanır. 20 m altındaki sonuçlarda eğim gösterilmez. İrtifa yoksa veya bildirilen dikey hata 10 m üstündeyse o yükseklik kullanılmaz. GPS eğimi kısa mesafede gürültülüdür.

**Kayıtlar** her GPS oturumunun tarihini, türünü ve boyutunu gösterir. Uygulama konum, hız, yükseklik, yatay doğruluk, uydu, varsa IMU büyüklükleri, tur ve performans sonuçlarını yedekleme dışında tutulan özel alana kaydeder. Başka bir uygulamaya veya sunucuya aktarmaz. Tekrar oynatmada haritayı, zaman çizgisini ve 1×, 2× veya 4× seçeneklerini kullanın. Uzun seanslarda oynatma için örnekler seyreltilir. Asıl dosya tam kalır. SIM kalıcı kayıt oluşturmaz.

Otomatik silme başlangıçta **Silinmesin** ayarındadır. Süre seçimini onaylamak yaşı dolmuş kayıtları siler. Sonrasında uygulama ve arşiv açılışında ve Android’in günlük bakım zamanında kontrol edilir. Ay ve yıl hesabı takvime göredir. Uygulamayı kaldırmak tüm yerel kayıtları siler.

## Kaynak seçimi ve cihaz GPS’i

Ana uygulamada park hâlinde **GPS** veya varsa **GPS + IMU** seçin. Hassas konum izni yalnızca GPS oturumu başlatılırken istenir. Telefon kendi GNSS alıcısını, AAOS uygulaması araçta Android’in sunduğu GPS sağlayıcısını kullanır. Telefon → orta ekran aktarımı yoktur. Araç sağlayıcıyı kapatabilir veya uydu ayrıntılarını vermeyebilir. Seans uygulama veya sürüş yüzeyi görünürken çalışır. GPS kaydı başladığında konum uygulamanın özel alanına yazılır. Cihaz dışına gönderilmez. Geri ile seans biter.

- İlk açılışta GPS seçilidir. Seçim cihazda saklanır. EX30 Track Sürüş ekranı seçilen GPS, GPS + IMU veya SIM kaynağını başlatır. İzin ve ayarları park hâlinde ana uygulamadan düzenleyin.
- Alıcı hız bildirmiyorsa en az bir saniye arayla gelen iki konumdan hareket algılanır. Yer değiştirme her iki hata yarıçapının toplamını aşmalıdır. Bu yöntem hız göstergesine tahmini değer yazmaz.
- Öğren modunda kapalı pistte, başlangıç çizgisinin olmasını istediğiniz düzlükte başlayın. En az 3 m/s hız ve en fazla 15 m yatay hata tahminiyle alınan ilk konum çizginin merkezidir. İlk tur rotayı öğrenir. Çizgiden 100 m uzaklaştıktan ve en az 20 saniye geçtikten sonra aynı yönde 40 m genişliğindeki çizgiyi geçince süre tutulur. Bir tam sektör ve seçilen mini sektörler kullanılır. Pist ve rekorlar yalnızca o GPS seansına aittir.
- Android’den en hızlı güncellemeler istenir (0 ms, 0 m). Hz değeri, son 5 saniyedeki benzersiz konum zaman damgalarının ortalama frekansıdır. En az 1 saniyelik veri gerekir. Tepe, seans boyunca bu ortalamanın en yüksek değeridir. Donanımın kesin üst sınırı Android üzerinden belirlenemez. 1 Hz ve 100 km/sa hızda ardışık konumlar yaklaşık 28 m aralıklıdır. İnterpolasyon hassas zamanlama garantisi vermez.
- Uydu sayısı hesapta kullanılan / GNSS durumunda görünen biçimindedir. ± metre, bildirilen yatay doğruluktur. Hz, doğruluk filtresi öncesi ölçülür. 2,5 saniyeden uzun kullanılabilir konum kesintisi öğrenmeyi sonraki örnekte yeniden başlatır veya ölçülen turu geçersiz kılar. Eksik veriler çizgiyle gösterilir.
- GPS + IMU, Android doğrusal ivme ve jiroskop vektörlerinin büyüklüklerini m/s² ve rad/s olarak gösterir. Araç eksenlerine dönüşüm veya sensör füzyonu yapılmaz. IMU zamanlama kaynağını değiştirmez.
- Harici kaynak hazırlığı olarak NMEA 0183 RMC cümleleri için sağlama toplamı denetimli ayrıştırıcı vardır. Henüz USB/BLE taşıması, harici IMU çözümleyicisi veya Dragy Pro bağlantısı yoktur. RMC zaman damgası monotonik alım saatidir. RMC tek başına doğruluk, uydu sayısı ve 3B çözüm sağlamaz.

**SIM** seçeneği sentetik pistte (0°/0°) çalışır ve sarı **SİMÜLASYON** rozetini gösterir.

## Bu klasör neden ayrı?

Depodaki mevcut **EX30 Reader** (web paneli + `android-app/`) olduğu gibi kalır. EX30 Track:

- ayrı klasörde (`android-track/`), ayrı Gradle projesi,
- ayrı paket adı (`com.ex30.track`): telefona/arabaya EX30 Reader'ın yanına kurulur, onu silmez ya da güncellemez,
- ayrı CI iş akışı (`.github/workflows/track-build.yml`): yalnızca `android-track/` değişince çalışır,
  telefon ve orta ekran APK’larını, imzalı AAOS Play paketini [Track ön sürümü](https://github.com/sedatturan29/ex30/releases/tag/track-latest) olarak yayımlar.

## Modüller

| Modül | Tür | İçerik |
| --- | --- | --- |
| `core:model` | Kotlin/JVM | GPS örneği, pist, tur, iz (LapTrace), renkler |
| `core:timing` | Kotlin/JVM | Pist eşleştirme, çizgi geçişi interpolasyonu, tur/sektör/mini sektör, canlı delta, trend, PB/optimal |
| `core:sim` | Kotlin/JVM | **Simülasyon**: sentetik pist + 25 Hz sanal sürücü |
| `core:hud` | Kotlin/JVM | HUD biçimleri, delta çubuğu ölçeği, renkler, ekran sınıfı, harita modeli |
| `ui:hud` | Android lib (Compose) | `RacingHud` bileşeni (dikey EX30, telefon dikey, yatay) |
| `app` | Android app | Ana ekran (GPS / IMU / simülasyon ayarları) + pist modu HUD'u, TR/EN |

Çekirdek modüller Android'e bağlı değildir: telefon, AAOS ve ileride telefon→araç aktarımı aynı motoru kullanır.

## Derleme ve test

```bash
cd android-track
./gradlew test                 # tüm unit testler (JVM)
./gradlew :app:assembleDebug   # APK (Android SDK gerekir)
# Android SDK yoksa yalnızca çekirdek:
./gradlew -Ptrack.jvmOnly=true test
```

GitHub'da: **Actions → "EX30 Track derle"** → `EX30-Track` çıktısı: telefon debug APK, orta ekran debug APK ve imzalı Play AAB'si (`EX30-Track-Play-orta-ekran.aab`).

Paketler: `phone` (telefon + park hâlinde orta ekran) ve `car` (orta ekran: EX30 Reader'daki gibi sürüşte açık kalan
şablon ekranı "EX30 Track Sürüş", HUD yalnızca pist seansında; Play iç test kanalı için).

## Simülasyon

Ana ekranda referans (PB / seans en iyisi / son tur / optimal / seans optimal), delta ölçeği (otomatik, ±0.5/1/2/5),
mini sektör sayısı (10/20/40), simülasyon hızı ve isteğe bağlı GPS kesintisi seçilir. **Simülasyonu başlat** ile
pist moduna geçilir; menü ve buton yoktur, **Geri** hareketi çıkar.

- Sanal araç her tur ve sektörde biraz farklı hızlanır: mor/sarı sektörler ve değişen delta oluşur.
- **Yeşil** sektör, "seansın en iyisi ama tüm zamanların en iyisinden yavaş" demektir; ilk seansta görülmez.
  Uygulama açıkken simülasyonu ikinci kez başlatınca görünür (rekorlar şimdilik bellekte, SIM kayıtları geçicidir).

## Dokümanlar

- [PLAN.md](PLAN.md): fazlar ve kararlar
- [EX30_COMPATIBILITY.md](EX30_COMPATIBILITY.md): EX30 / AAOS fizibilite analizi
- [DRAGY_PROTOCOL.md](DRAGY_PROTOCOL.md): Dragy Pro bağlantısı, bilinen/bilinmeyenler
- [ARCHITECTURE.md](ARCHITECTURE.md): mimari
- [TIMING_ALGORITHMS.md](TIMING_ALGORITHMS.md): tur, sektör ve delta algoritmaları
- [TASKS.md](TASKS.md): yapılanlar, sıradakiler, arabada denenecekler
- [PLAY-KURULUM.md](PLAY-KURULUM.md): orta ekrana Play iç testle kurulum
