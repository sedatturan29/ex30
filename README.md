# EX30 Reader

Volvo EX30 için OBD ve araç verisi okuyucu. Batarya sağlığı ve hücre dengesi, şarj eğrisi,
tüketim ve eko puanı, yolculuk kayıtları, ısı yönetimi ve sürüş ekranı.
**Yalnızca okur; araca hiçbir şey yazmaz.**

Gereken: Volvo EX30 ve bir OBD adaptörü (geliştirmede iCar Pro 2S kullanıldı; listede
**IOS-Vlink** (Bluetooth LE) ya da **Android-Vlink** (klasik Bluetooth) olarak görünür).

| | Bağlantı |
| --- | --- |
| Android uygulaması (telefon, Android Auto, orta ekran) | [EX30-Reader.apk](https://github.com/sedatturan29/ex30/releases/latest/download/EX30-Reader.apk) |
| Web sürümü (kurulumsuz) | https://sedatturan29.github.io/ex30/ex30-reader.html |
| iPhone uygulaması (imzasız, AltStore ile) | [EX30-Reader-iOS.ipa](https://github.com/sedatturan29/ex30/releases/latest/download/EX30-Reader-iOS.ipa) · [IOS-KURULUM.md](IOS-KURULUM.md) |
| Orta ekrana kurulum rehberi | [AAOS-KURULUM.md](AAOS-KURULUM.md) |
| Tüm sürümler | [Releases](https://github.com/sedatturan29/ex30/releases) |
| Gizlilik | [gizlilik.html](https://sedatturan29.github.io/ex30/gizlilik.html) |

## Ekranlar

Görüntüler gerçek bir sürüş kaydının uygulamanın test modunda tekrar oynatılmasıyla alındı.

**EX30 Sürüş (orta ekran):** anlık güç ve rejen, hız, şarj, yolculuk tüketimi, batarya /
motor / soğutma suyu sıcaklıkları ve ısınma hızı, pedallar, nominal batarya sıcaklığına
kalan süre, WLTP'ye göre menzil.

![EX30 Sürüş, orta ekran](docs/img/surus-orta-ekran.jpg)

**Batarya:** BMS ve aracın sağlık değerleri, kapasite tahmini, hücre gerilimleri ve dengesi,
modül sıcaklıkları, ısı yönetimi ve klima devresi, ömür boyu sayaçlar.

![Batarya, orta ekran](docs/img/batarya-orta-ekran.jpg)

| Sürüş | Batarya | Performans |
| --- | --- | --- |
| ![Sürüş](docs/img/drive.jpg) | ![Batarya](docs/img/bat.jpg) | ![Performans](docs/img/perf.jpg) |

| Yolculuklar | Analiz |
| --- | --- |
| ![Yolculuklar](docs/img/trip.jpg) | ![Analiz](docs/img/ana.jpg) |

## Sekmeler

- **Bağlantı:** OBD bağlantısı (otomatik bağlanma, adaptör seçimi), bağlantı adımları, Telegram durumu, hata raporu, test modu (kaydı tekrar oynatma).
- **Sürüş:** sürüş sırasında bakılacak tek ekran. Telefonda, Android Auto'da ve orta ekranda (EX30 Sürüş).
- **Performans:** hız, güç, tork, pedallar, G-metre, tekerlek hızları ve patinaj, rekorlar.
- **Şarj:** şarj eğrisi (nominal eğriyle), hedeflere kalan süre ve "%80'de kes" önerisi, şarj kayıtları ve karne, istasyon kayıtları.
- **Batarya:** sağlık, BMS durumu, hücreler, modüller, ısı yönetimi ve klima, ek OBD değerleri.
- **Yolculuklar:** otomatik yolculuklar (P'de biter), Trip A/B sayaçları, eko puanı ve "puanı düşüren anlar", ısıtma tahmini, irtifa profili, CSV.
- **Analiz:** hıza göre tüketim, sıcaklık–tüketim, rotalar, aylık rapor, batarya sağlığı ve hücre dengesi zamanla.

Yolculuk ve şarj özetleri isteğe bağlı olarak Telegram'a gönderilir.

## Kurulum

### Android telefon
1. [EX30-Reader.apk](https://github.com/sedatturan29/ex30/releases/latest/download/EX30-Reader.apk) dosyasını indirip kurun ("bilinmeyen kaynaklardan yükleme" izni gerekir).
2. İlk açılışta izinleri verin, Bağlantı sayfasında **Adaptör seç** → IOS-Vlink.
3. Yeni sürümü eskisinin üstüne kurun; kaldırıp kurmak kayıtları ve ayarları siler.

### Orta ekran (Android Automotive)
[AAOS-KURULUM.md](AAOS-KURULUM.md): Google Play iç test (önerilen) ya da doğrudan APK.
Orta ekranda iki simge vardır: **EX30 Reader** (tam uygulama; Volvo yalnızca P'de açar) ve
**EX30 Sürüş** (sürüşte açılır). Araç açılınca uygulamaya basmadan kayıtlı adaptöre bağlanır.

### Tarayıcı (kurulumsuz)
Web sürümü tarayıcının Bluetooth özelliğini (Web Bluetooth) kullanır; yalnızca Bluetooth LE
adaptörle (IOS-Vlink) çalışır. Klasik Bluetooth adaptör (Android-Vlink) yalnızca Android
uygulamasında desteklenir. Arka planda kayıt, orta ekran ve Android Auto yalnızca uygulamada vardır.

- **Android:** Chrome (ya da Edge, Samsung Internet) ile açın.
- **iPhone / iPad:** Safari ve App Store'daki diğer tarayıcılar (iOS'ta hepsi Safari altyapısını kullanır) Web Bluetooth desteklemez. Desteklenen seçenekler:
  - **Bluefy – Web BLE Browser** (ücretsiz, App Store): web sürümünün adresini Bluefy'da açın.
  - **WebBLE** (Safari eklentisi, iOS 26 ve üstü): Safari'de Web Bluetooth'u açan eklenti.

  iPhone'da henüz denenmedi. Ekran kapanınca ya da tarayıcı arka plana geçince bağlantı ve kayıt durabilir.

## Gizlilik

- OBD erişimi yalnızca okumadır (standart okuma komutları); araca yazma, ayar değiştirme yoktur.
- Tüm kayıtlar cihazda tutulur; sunucuya gönderilmez.
- Telegram isteğe bağlıdır ve bot anahtarı yalnızca cihazda durur. Telegram'a koordinatlar, rota resmi, istasyon adı, kilometre sayacı, VIN ve cihaz adresleri gönderilmez. İrtifa ve boylamsal ivme CSV'de kalır. Rota cihazda çizilir. Varsayılan olarak kapalı olan çevrimiçi altlığı açarsanız CARTO görüntülenen bölgeyi görebilir.
- Eski ham kayıtlar seçilen süreden sonra (varsayılan 30 gün) kendiliğinden silinir; özetler kalır.

## Görünüm

Ayarlar → Tema ile açık veya karanlık görünümü seçebilirsiniz. Seçim cihazda saklanır. Sürüş ekranındaki çubuğun ortası yolculuk ortalamasıdır. Sol taraf ortalama altını, sağ taraf üstünü gösterir. Renk ve işaretli sayı birlikte değişir.

## Kayıtları yorumlama

- CSV aralığı satır sıklığını ayarlar. Bir satırdaki değerler farklı zamanlarda alınabilir. Bağlantı ekranında son 10 saniyedeki OBD istekleri ve başarılı DID yanıtları ayrı gösterilir. İlk 10 saniyede pencere henüz dolmamıştır.
- `*_yasi_ms` satır anıyla son yanıt arasındaki farktır. Yenilenmeyen hızlı sinyaller 2,5 saniye, diğer OBD ölçümleri genellikle 90 saniye sonra boş kalır. AAOS durum bildirimleri değişime bağlıdır. Cihazın alım saati sensörün dahili ölçüm zamanından farklı olabilir.
- `guc_kW` seçilen güçtür. `aaos_guc_kW`, `obd_guc_kW` ve `guc_kaynagi` karşılaştırma içindir. Tahmini tork için güç ve devir arasında en fazla 500 ms kabul edilir. 489C/489E güç sınırı olarak kullanılmaz. E348/E349/E350 için ilk bayt eksi 40 dönüşümü doğrulanmamıştır ve motor uyarılarına katılmaz.
- Oturumlar bölümünde **Ham OBD teşhisi** varsayılan olarak kapalıdır. Açıkken sadece 4802/4803, 489C/489E, E303/E304, E348/E349/E350, 2B06–09 ve 2B11 yanıtları yerel indirmede `ham_obd` sütununa eklenir. Biçim `zaman_ms:ünite:DID:veri_hex`, ayraç `|` ve satır başına en fazla 512 yanıttır. Ek sorgu yapılmaz. Bu sütun Telegram'a ve cihaz eşitlemesine dahil edilmez.

## Geliştirme

- `src/app.html`: ana uygulama (sekmeler)
- `src/panel.html`: veri motoru (OBD okuma, yolculuklar, kayıt, Telegram) ve ayar/oturum pencereleri
- `tools/build.py`: ikisini tek dosyada birleştirir → `ex30-reader.html`
- `android-app/`: Android uygulaması (aynı sayfayı gösterir; Bluetooth, araç verisi, Android Auto ve orta ekran köprüleri)
- `tests/`: `npm test`

`src/` değişince `python3 tools/build.py` ve `npm test` çalıştırılır. GitHub her güncellemede
APK ve AAB dosyalarını derleyip Releases'e koyar. Çalışma kuralları: [CLAUDE.md](CLAUDE.md).

## Arşiv

İlk sürüm (EX30 Batarya v1, v1.1–v1.13): [`arsiv/v1/`](arsiv/v1/),
[`arsiv/v1` dalı](https://github.com/sedatturan29/ex30/tree/arsiv/v1). Eski bağlantılar
(`ex30-batarya.html`, `panel.html`) yeni sayfaya yönlenir.

EX30 Reader resmi bir Volvo ürünü değildir; Volvo ile bağlantısı yoktur.
