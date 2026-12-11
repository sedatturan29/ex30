# EX30 Track — Real Life Racing HUD

Gerçek pistte iRacing tarzı canlı tur süresi, delta, sektör ve tahmini tur gösteren native Android uygulaması.
Hedef: Volvo EX30 dikey orta ekranı (Android Automotive OS) ve Android telefon. Veri kaynağı: Dragy Pro (Faz 2).

> **Durum: Faz 1.** Uygulama yalnızca **simülasyon verisiyle** çalışır. Simülasyondaki pist sentetiktir
> (koordinatları okyanus ortasında, 0°/0°), gerçek bir pist ya da gerçek GPS verisi değildir.
> HUD'da sarı **SİMÜLASYON** rozeti her zaman görünür.

## Bu klasör neden ayrı?

Depodaki mevcut **EX30 Reader** (web paneli + `android-app/`) olduğu gibi kalır. EX30 Track:

- ayrı klasörde (`android-track/`), ayrı Gradle projesi,
- ayrı paket adı (`com.ex30.track`): telefona/arabaya EX30 Reader'ın yanına kurulur, onu silmez ya da güncellemez,
- ayrı CI iş akışı (`.github/workflows/track-build.yml`): yalnızca `android-track/` değişince çalışır,
  sürüm (Release) yayınlamaz; debug APK'yı iş akışı çıktısı olarak verir.

## Modüller

| Modül | Tür | İçerik |
| --- | --- | --- |
| `core:model` | Kotlin/JVM | GPS örneği, pist, tur, iz (LapTrace), renkler |
| `core:timing` | Kotlin/JVM | Pist eşleştirme, çizgi geçişi interpolasyonu, tur/sektör/mini sektör, canlı delta, trend, PB/optimal |
| `core:sim` | Kotlin/JVM | **Simülasyon**: sentetik pist + 25 Hz sanal sürücü |
| `core:hud` | Kotlin/JVM | HUD biçimleri, delta çubuğu ölçeği, renkler, ekran sınıfı, harita modeli |
| `ui:hud` | Android lib (Compose) | `RacingHud` bileşeni (dikey EX30, telefon dikey, yatay) |
| `app` | Android app | Ana ekran (simülasyon ayarları) + pist modu HUD'u, TR/EN |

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
  Uygulama açıkken simülasyonu ikinci kez başlatınca görünür (rekorlar şimdilik bellekte, kalıcı kayıt Faz 4).

## Dokümanlar

- [PLAN.md](PLAN.md): fazlar ve kararlar
- [EX30_COMPATIBILITY.md](EX30_COMPATIBILITY.md): EX30 / AAOS fizibilite analizi
- [DRAGY_PROTOCOL.md](DRAGY_PROTOCOL.md): Dragy Pro bağlantısı, bilinen/bilinmeyenler
- [ARCHITECTURE.md](ARCHITECTURE.md): mimari
- [TIMING_ALGORITHMS.md](TIMING_ALGORITHMS.md): tur, sektör ve delta algoritmaları
- [TASKS.md](TASKS.md): yapılanlar, sıradakiler, arabada denenecekler
- [PLAY-KURULUM.md](PLAY-KURULUM.md): orta ekrana Play iç testle kurulum
