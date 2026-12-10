# EX30 / Android Automotive OS fizibilite analizi

Kaynaklar: Android resmî dokümanları (aşağıda), bu depodaki EX30 Reader'ın arabada denenmiş deneyimi
(`../AAOS-KURULUM.md`, `../CLAUDE.md`). "Doğrulandı" yalnızca gerçek EX30'da görülmüş şeyler için kullanılır.

## Özet karar

| Soru | Durum | Sonuç |
| --- | --- | --- |
| Uygulama EX30 orta ekranına kurulabilir mi? | **Doğrulandı (EX30 Reader ile)**: APK doğrudan kurulumu çalışmıyor; Google Play **iç test** kanalı çalışıyor | EX30 Track için de Play iç test kanalı + ayrı AAOS paketi (Faz 4) |
| Park hâlinde tam ekran Compose HUD açılır mı? | **Doğrulandı (EX30 Reader'ın tam uygulaması park hâlinde açılıyor)** | Pist sonrası analiz, kurulum, pist düzenleme orta ekranda yapılabilir |
| **Araç hareket hâlindeyken Racing HUD orta ekranda görünür mü?** | **Büyük ihtimalle HAYIR** (aşağıda) — EX30'da denenecek | Pistte ana HUD **telefon** (Model B). Orta ekran park/analiz ekranı |
| BLE GATT (Dragy) orta ekrandan bağlanabilir mi? | **Kısmen doğrulandı**: EX30 Reader orta ekrandan BLE OBD adaptörüne bağlanıyor. Dragy Pro ile denenmedi | Model A teknik olarak mümkün; görünürlük sorunu aynen geçerli |
| Arka planda telemetri kaydı | Foreground service + bildirim ile mümkün olmalı; EX30 Reader'ın otomatik başlama deneyimi var. Track için denenmedi | Faz 2–3'te ön plan servisi |

### Neden sürüşte HUD görünmez?

- AAOS, araç hareket ederken UX kısıtlamalarını uygular: *"By default, activities cannot be run while UX restrictions are active"*;
  ön plandaki etkinlik ancak `distractionOptimized` olarak işaretliyse çalışmaya devam eder
  ([Driver distraction guidelines](https://source.android.com/docs/automotive/driver_distraction/guidelines),
  [AAOS overview](https://developer.android.com/training/cars/platforms/automotive-os)).
- Üçüncü taraf uygulamada bu işaret **yalnızca Car App Library'nin `CarAppActivity`'sinde** kullanılabilir; başka bir etkinliği
  işaretleyen uygulama Play'de reddedilir (AAOS overview). Car App Library şablonları serbest çizime izin vermez;
  serbest yüzey yalnızca navigasyon uygulamalarına açıktır.
- İsteğin gereği olarak uygulamayı navigasyon uygulaması gibi göstermek ya da kısıtlamayı atlatmak **yapılmayacak**.
- Kuralları üretici belirler ve ekrana/ülkeye göre değişebilir: Volvo'nun EX30'da P dışında yalnızca DO ekranları açtığı
  EX30 Reader'da görüldü (`../CLAUDE.md`, "Sürüşte (P dışı)").

**Sonuç:** Racing HUD pistte telefonda (araca sabitlenmiş) çalışır. Orta ekran için iki meşru seçenek Faz 4'te denenecek:
(1) park hâlinde tam HUD/analiz, (2) Car App Library şablonuyla (ör. liste/pane) yalnız metin: tur süresi, son tur, delta.
Şablon yenileme sınırları canlı delta için yetersiz olabilir; arabada ölçülecek.

## Araştırılacak/doğrulanacak maddeler

| Madde | Ne biliniyor | Nasıl doğrulanır |
| --- | --- | --- |
| Android API seviyesi | Bilinmiyor (EX30 Reader minSdk 26, car paketi minSdk 29 ile çalışıyor) | Uygulamada `Build.VERSION.SDK_INT`'i göster (Faz 2 tanı ekranı) |
| APK yükleme | Doğrudan kurulum çalışmıyor; Play iç test çalışıyor | — (doğrulandı) |
| Bluetooth LE | Orta ekrandan BLE OBD adaptörüne bağlanılıyor | Dragy Pro ile BLE Inspector (Faz 2) |
| GATT izinleri | `BLUETOOTH_SCAN` / `BLUETOOTH_CONNECT` (API 31+), konum izni (eski API) | İlk açılışta izin akışı tam uygulamada (etkinlik gerekli) |
| Arka plan servisleri | Foreground service gerekli; tür: `connectedDevice` / `location` | Kontak kapalı/açık senaryoları |
| Hareket hâlinde görünürlük | Tam etkinlik engellenir (yukarıda) | Arabada: P → D, HUD açıkken ne olur? |
| CarUxRestrictionsManager | Kısıt durumunu okumak için; kısıt aktifken UI'yi sadeleştirmek/bildirmek | `android.car` kütüphanesi (Faz 4) |
| CarPropertyManager | SOC, güç, hız, dış sıcaklık izinlere bağlı; EX30 Reader bir kısmını okuyor | Yalnızca okuma; erişilemeyen tahmin edilmez (Faz 5) |
| Üreticiye özel izinler | Volvo'nun açtığı özellik listesi EX30 Reader'da "Araç verileri" ekranında | O listeden kopyalanacak |
| Uyku/güç yönetimi | Araç uykuya geçince süreç ölebilir; BOOT_COMPLETED/uyanma davranışı EX30 Reader'da deneniyor | Track için Faz 2–3 |

## Çalışma modelleri

| Model | Açıklama | Fizibilite |
| --- | --- | --- |
| A | Dragy → AAOS doğrudan | BLE mümkün; sürüşte görünürlük yok → kayıt arka planda, HUD park hâlinde |
| **B** | Dragy → telefon | **Pist için ana model**: görünürlük kısıtı yok, telefon tutucuda |
| C | Dragy → telefon → (Wi-Fi/WebSocket) → AAOS | Telefon hotspot ya da araç Wi-Fi'ı gerekir; AAOS'ta görünürlük kısıtı A ile aynı |

Dragy Pro'nun birden çok BLE istemcisini aynı anda desteklediği varsayılmaz: A ve B aynı anda kullanılmaz.

## Bu fazda yapılan

- Uygulama `android.hardware.type.automotive` özelliğini **zorunlu olmadan** bildirir: aynı APK telefonda ve AAOS'ta açılır.
- `distractionOptimized` **yok**; sürüşte görünür olduğu iddia edilmez.
- HUD, sistem çubuklarını gizlemez; yalnızca güvenli alanı (`safeDrawingPadding`) kullanır.
- Dikey orta ekran için ayrı düzen (`TALL_PORTRAIT`, genişlik ≥ 600 dp, dikey).
- Arabada denenmedi.
