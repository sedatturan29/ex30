# Volvo EX30 için Reader ve Track

**EX30 Reader** günlük sürüş, şarj ve batarya verilerini gösterir. **EX30 Track** kapalı pistte tur sürelerini ölçen ayrı bir ön sürümdür. İki uygulama aynı cihazda birlikte kurulabilir.

## İndir

| Kullanım | EX30 Reader | EX30 Track 0.1.8 |
| --- | --- | --- |
| Android telefon | [Reader APK](https://github.com/sedatturan29/ex30/releases/latest/download/EX30-Reader.apk) | [Track APK](https://github.com/sedatturan29/ex30/releases/download/track-v0.1.8/EX30-Track.apk) |
| Orta ekran (AAOS) | [Kurulum rehberi](AAOS-KURULUM.md) | [Orta ekran APK](https://github.com/sedatturan29/ex30/releases/download/track-v0.1.8/EX30-Track-orta-ekran.apk) |
| Google Play iç test · AAOS | [Reader AAB](https://github.com/sedatturan29/ex30/releases/latest/download/EX30-Reader-Play.aab) | [Track AAB](https://github.com/sedatturan29/ex30/releases/download/track-v0.1.8/EX30-Track-Play-orta-ekran.aab) |
| Google Play · telefon | [Reader AAB](https://github.com/sedatturan29/ex30/releases/latest/download/EX30-Reader-Telefon-Play.aab) | — |
| iPhone | [İmzasız IPA](https://github.com/sedatturan29/ex30/releases/latest/download/EX30-Reader-iOS.ipa) · [AltStore kurulumu](IOS-KURULUM.md) | — |
| Tarayıcı | [Reader'ı aç](https://sedatturan29.github.io/ex30/ex30-reader.html) | — |

**APK** Android kurulum dosyasıdır. **AAB** Google Play Console'a yüklenir. EX30 orta ekranı doğrudan APK kurulumunu engelleyebilir. Araçta Google Play iç test kanalını tercih edin. Android Auto telefonda, Android Automotive OS (AAOS) ise aracın kendi ekranında çalışır.

[Tüm sürümler](https://github.com/sedatturan29/ex30/releases) · [Gizlilik](https://sedatturan29.github.io/ex30/gizlilik.html)

## EX30 Track

0.1.7 veya daha eski bir Track APK’sını elle kurduysanız 0.1.8 imzası farklı olduğundan önce yalnızca EX30 Track’i kaldırmanız gerekir. Kaldırma, uygulamanın yerel verilerini siler. Google Play iç test kullanıcıları Play üzerinden güncellemelidir.

Park hâlindeyken **GPS**, desteklenen cihazlarda **GPS + IMU** veya **Simülasyon** seçin. Seçim cihazda saklanır. EX30 Track Sürüş aynı kaynağı kullanır. GPS modunda hassas konum izni gerekir.

- **Pist** sekmesinde [İstanbul Park ve Körfez](https://github.com/sedatturan29/ex30/blob/codex/track-device-gnss/android-track/core/timing/CIRCUITS.md) hazır gelir. Körfez’de pit düzlüğünde sanal start çizgisi kullanılır. Öğren modu diğer pistleri ilk turda tanır.
- **Performans** sekmesinde kaydı başlatınca 0–100 ve 100–200 km/sa, 400 m, 100–0 frenleme ve GPS eğim tahmini etkinleşir. Pist kaydı bu ölçümleri başlatmaz. Yalnızca kapalı pistte kullanın.
- **Kayıtlar** sekmesi GPS oturumlarının boyutunu, rotasını ve telemetrisini gösterir. 1×, 2× ve 4× tekrar oynatma vardır. Konum yalnızca uygulamanın özel alanında tutulur. Otomatik silme varsayılan olarak kapalıdır. Saklama süresini gün, hafta, ay veya yıl seçeneklerinden belirleyebilirsiniz.

- Telefon ve AAOS kendi GPS sağlayıcısını kullanır. Ekran son 5 saniyedeki konum sıklığını (Hz), oturumda gözlenen en yüksek sıklığı, kullanılan/görünen uydu sayısını ve yatay doğruluğu gösterir. Tepe Hz, alıcının donanım sınırını göstermez.
- IMU, doğrusal ivme ve açısal hız değerlerini ekler. Tur zamanlaması GPS verisini kullanır.
- NMEA 0183 RMC ayrıştırıcısı hazır. Dragy Pro, harici BLE/USB bağlantısı ve telefondan orta ekrana GPS aktarımı henüz desteklenmiyor.

[Track kaynak kodu ve ölçüm koşulları](https://github.com/sedatturan29/ex30/tree/codex/track-device-gnss/android-track) · [Track 0.1.8 ön sürümü](https://github.com/sedatturan29/ex30/releases/tag/track-v0.1.8)

## EX30 Reader

Reader, Volvo EX30'un batarya sağlığını, hücre dengesini, şarj eğrisini ve yolculuk tüketimini izler. OBD üzerinden yalnızca veri okur. AAOS'un sağladığı hız ve güç gibi veriler adaptör olmadan da kullanılabilir. Ayrıntılı batarya ve motor ölçümleri için uyumlu bir OBD adaptörü gerekir.

### Ekranlar

Görüntüler Reader test modunda alınmıştır. Güncel tema ve tüketim çubuğu bu örneklerden farklı görünebilir.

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

### Sekmeler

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
2. İlk açılışta izinleri verin. **Bağlantı → Adaptör seç** altında cihazınızı seçin. Örneğin iCar Pro 2S için **IOS-Vlink** Bluetooth LE, **Android-Vlink** klasik Bluetooth bağlantısını kullanır.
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
- Reader kayıtları varsayılan olarak cihazda saklanır. Eşitlemeyi açarsanız telefon ve orta ekran arasında kayıtlar aktarılabilir.
- Telegram isteğe bağlıdır ve bot anahtarı yalnızca cihazda durur. Telegram'a koordinatlar, rota resmi, istasyon adı, kilometre sayacı, VIN ve cihaz adresleri gönderilmez. İrtifa ve boylamsal ivme CSV'de kalır. Rota cihazda çizilir. Varsayılan olarak kapalı olan çevrimiçi altlığı açarsanız CARTO görüntülenen bölgeyi görebilir.
- **Oturumlar** ekranında kayıtların yaklaşık boyutu ve toplamı görünür. Yeni yerel kayıtlarda ham teşhis boyutu da dahildir. Tamamlanmış, en az iki satırlık bir kaydı **Oynat** ile doğrudan açabilirsiniz. Önce canlı kaydı ve adaptör bağlantısını sonlandırın. Testten çıkış gerçek verileri yeniden yükler.
- Yeni kurulumlarda ham oturumlar için **Silinmesin** seçilidir. Mevcut 30, 60, 90 gün veya süresiz seçimleri korunur. Süre kısaltılırsa onaydan sonra süresi dolmuş ham kayıtlar temizlenir. Şarj ayrıntıları seyreltilir, özetler korunur.
- **Telefon ve orta ekran → Telefon GPS yedeği** iki cihazda da açıkken AAOS beş saniye güncel bir GPS ölçümü alamazsa Bluetooth ile bağlı Reader telefondan hız, irtifa, yatay doğruluk ve ölçüm yaşını ister. Bu ileti koordinat içermez. Telefon GPS’i için hassas konum ve arka planda Android’in izin verdiği konum erişimi gerekir. İki cihazı da güncelleyin.
- Araç ve OBD hızı önceliklidir. Geçerli hız kalmayınca anlık tüketim boş görünür. GPS kesintisi veya kaynak değişiminde iki konum arasındaki boşluk mesafeye eklenmez. Yedek GPS, koordinat paylaşmadan hız üzerinden mesafe tahmin eder.

## Görünüm

Ayarlar → Tema ile açık veya karanlık görünümü seçebilirsiniz. Seçim cihazda saklanır. Sürüş ekranındaki çubuğun ortası yolculuk ortalamasıdır. Sol taraf ortalama altını, sağ taraf üstünü gösterir. Anlık değer son 10 saniyeye dayanır. Kesintisiz çubukta yeşil ortalamanın altını, turuncu üstünü, mavi rejenerasyonu gösterir. Çubuk ±12 kWh/100 km’de sınıra ulaşsa da sayısal fark gösterilmeye devam eder.

## Kayıtları yorumlama

- CSV aralığı satır sıklığını ayarlar. Bir satırdaki değerler farklı zamanlarda alınabilir. Bağlantı ekranında son 10 saniyedeki OBD istekleri ve başarılı DID yanıtları ayrı gösterilir. İlk 10 saniyede pencere henüz dolmamıştır.
- `*_yasi_ms` satır anıyla son yanıt arasındaki farktır. Yenilenmeyen hızlı sinyaller 2,5 saniye, diğer OBD ölçümleri genellikle 90 saniye sonra boş kalır. AAOS durum bildirimleri değişime bağlıdır. Cihazın alım saati sensörün dahili ölçüm zamanından farklı olabilir.
- `guc_kW` seçilen güçtür. `aaos_guc_kW`, `obd_guc_kW` ve `guc_kaynagi` karşılaştırma içindir. Tahmini tork için güç ve devir arasında en fazla 500 ms kabul edilir. 489C/489E güç sınırı olarak kullanılmaz. E348/E349/E350 için ilk bayt eksi 40 dönüşümü doğrulanmamıştır ve motor uyarılarına katılmaz.
- Sürüşte 2B11 boylamsal ivme her turda sorgulanır. Sürüş ve Performans ekranlarında ortalama yanıt süresi 90 ms ve 180 ms eşiklerini geçtikçe yavaş grup sırası iki ve üç turda bir ilerler. Bunlar adaptörün hızına göre ayarlanan aralıklardır. Sabit bir örnekleme hızı garanti edilmez.
- Vites, kontak, el freni, kablo, şarj durumu, hedef, durma ve rejen modu değişene kadar korunur. Tork hesabında devre en yakın güncel güç kullanılır. `tork_guc_kW`, `tork_guc_kaynagi` ve `tork_guc_eksi_devir_ms` bu eşleşmeyi gösterir.
- Yolculuk ayrıntılarında AAOS ve OBD net enerjisi ayrı hesaplanır. Her kaynakta ardışık güç ölçümlerinin ortalaması geçen süreyle çarpılır. Beş saniyeyi aşan boşluklar atlanır. Kapsama, yolculuk süresinin ölçülebilen yüzdesidir. İki enerji değerini toplamayın.
- Bağlantı ekranı ve `gps_durum` alanı GPS izin ve sinyal sorunlarını koordinat paylaşmadan gösterir. İrtifa için yatay hata en fazla 40 m, varsa dikey hata en fazla 25 m olmalıdır.
- Oturumlar bölümünde **Ham OBD teşhisi** varsayılan olarak kapalıdır. Açıkken sadece 4802/4803, 489C/489E, E303/E304, E348/E349/E350, 2B06–09 ve 2B11 yanıtları yerel indirmede `ham_obd` sütununa eklenir. Biçim `zaman_ms:ünite:DID:veri_hex`, ayraç `|` ve satır başına en fazla 512 yanıttır. Ek sorgu yapılmaz. Bu sütun Telegram'a ve cihaz eşitlemesine dahil edilmez.

## Reader geliştirme ve test

**Ayarlar** başlığında Android, AAOS ve iOS için kurulu paketin sürümü görünür. Web sürümü çevrimdışıyken de HTML içine gömülen numarayı gösterir.

Reader yayınlarında `2.N` içindeki `N`, GitHub Actions çalıştırma numarasıdır. Web yayını için `VERSION` dosyasını güncelleyip `python3 tools/build.py` çalıştırın. Üretilen `ex30-reader.html` ve `ios-app/Version.xcconfig` dosyalarını aynı değişikliğe ekleyin.

- `src/app.html`: ana uygulama (sekmeler)
- `src/panel.html`: veri motoru (OBD okuma, yolculuklar, kayıt, Telegram) ve ayar/oturum pencereleri
- `tools/build.py`: ikisini tek dosyada birleştirir → `ex30-reader.html`
- `android-app/`: Android uygulaması (aynı sayfayı gösterir; Bluetooth, araç verisi, Android Auto ve orta ekran köprüleri)
- `tests/` içindeki JavaScript ve Java testleri Node.js ile JDK gerektirir.

Kaynakları değiştirdikten sonra depo kökünde çalıştırın.

```sh
python3 tools/build.py
npm test
```

`ex30-reader.html` derleme çıktısıdır. Değişiklikleri `src/` altında yapıp çıktıyı yeniden oluşturun. [Reader iş akışı](.github/workflows/build-apk.yml) normalde `main` dalına gönderimle başlar. Track kendi dalında ayrı derlenir.

## Arşiv

İlk sürüm (EX30 Batarya v1, v1.1–v1.13): [`arsiv/v1/`](arsiv/v1/),
[`arsiv/v1` dalı](https://github.com/sedatturan29/ex30/tree/arsiv/v1). Eski bağlantılar
(`ex30-batarya.html`, `panel.html`) yeni sayfaya yönlenir.

EX30 Reader ve EX30 Track bağımsız projelerdir. Volvo ile bağlantıları yoktur.
