# EX30 Reader — iPhone kurulumu

iPhone uygulaması, Android uygulamasıyla aynı sayfayı gösterir ve adaptöre Bluetooth LE ile bağlanır.
App Store'da değildir; GitHub her güncellemede imzasız bir paket (`EX30-Reader-iOS.ipa`) hazırlar.
Bunu kendi Apple kimliğinizle imzalayıp kurarsınız.

**İndir:** [EX30-Reader-iOS.ipa](https://github.com/sedatturan29/ex30/releases/latest/download/EX30-Reader-iOS.ipa)

## Kurulum yolları

| Yol | Ücret | Süre | Not |
| --- | --- | --- | --- |
| **AltStore** (önerilen) | Ücretsiz Apple kimliği | 7 günde bir yenilenir | AltServer bilgisayarda (Windows/Mac) açık ve aynı Wi-Fi'de olunca kendiliğinden yeniler. |
| **Sideloadly** | Ücretsiz Apple kimliği | 7 gün | Her hafta bilgisayara bağlayıp yeniden kurulur. |
| **Apple Developer hesabı** | Yıllık ücretli | 1 yıl | TestFlight ile dağıtım da mümkün; imzalama ayarı eklenmesi gerekir. |

### AltStore ile
1. Bilgisayara AltServer'ı kurun (altstore.io), iPhone'u kabloyla bağlayıp AltStore'u telefona yükleyin.
2. iPhone'da **Ayarlar > Genel > VPN ve Aygıt Yönetimi** altında kendi Apple kimliğinize güvenin.
3. iOS 16 ve sonrası: **Ayarlar > Gizlilik ve Güvenlik > Geliştirici Modu**'nu açın (telefon yeniden başlar).
4. IPA'yı iPhone'a indirin, **Paylaş > AltStore** ile açın ve kurun.

## İlk açılış
- Bluetooth ve konum izni sorulur; ikisine de izin verin.
- Bağlantı sayfasında **Adaptör seç**: 4 saniye taranır, listeden **IOS-Vlink** seçilir.
- Telegram bot anahtarını Ayarlar'dan girin ya da Android'deki **Ayar yedeği** dosyasını geri yükleyin.

## Sınırlar
- Yalnızca Bluetooth LE adaptör (IOS-Vlink). Klasik Bluetooth (Android-Vlink) iPhone uygulamalarına açık değildir.
- Uygulama ekrandayken okur ve kaydeder. Arka plana geçince iOS sayfayı durdurabilir; uzun kayıtta ekranı açık bırakın (uygulama bağlıyken ekran kendiliğinden kapanmaz).
- Araç ekranı (CarPlay), otomatik başlama ve orta ekranla eşitleme iPhone'da yok.
- Henüz gerçek bir iPhone'da denenmedi.

## Kurulumsuz seçenek
Web sürümü iPhone'da yalnızca Web Bluetooth destekleyen tarayıcılarda çalışır (Bluefy, ya da iOS 26+ için WebBLE Safari eklentisi);
ayrıntılar README'de.
