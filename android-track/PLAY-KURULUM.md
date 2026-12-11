# EX30 Track – orta ekrana kurulum (Google Play iç test)

EX30'da APK doğrudan kurulamıyor; EX30 Reader'daki gibi Play **iç test** kanalı kullanılır.

| Bilgi | Değer |
| --- | --- |
| Paket adı | `com.ex30.track` (EX30 Reader'dan ayrı uygulama) |
| Yüklenecek dosya | [EX30-Track-Play-orta-ekran.aab](https://github.com/sedatturan29/ex30/releases/download/track-latest/EX30-Track-Play-orta-ekran.aab) (her zaman son derleme) |
| İmza | EX30 Reader ile aynı upload anahtarı (GitHub Secrets) |

## Adımlar

1. **Uygulama oluştur:** [Play Console](https://play.google.com/console) → Create app → ad "EX30 Track", App, Free.
2. **Form faktörü:** Test and release → Advanced settings → Form factors → Add form factor → **Android Automotive OS**.
3. **İç test sürümü:** Test and release → Testing → Internal testing → üstteki seçiciden **Android Automotive OS only** →
   Create new release → AAB'yi yükle → Save → Start rollout. İlk yüklemede Play App Signing'i kabul et.
   Paket adı (`com.ex30.track`) ilk yüklemede dosyadan alınır.
4. **Test kullanıcısı:** Internal testing → Testers → e-posta listesine **arabada oturum açık Google hesabını** ekle.
5. **Daveti kabul et:** Testers sekmesindeki "Copy link"i o hesapla aç → "Become a tester".
6. **Arabada:** Play Store → "EX30 Track" (görünmesi birkaç saat sürebilir) → Yükle.
   İki simge çıkar: **EX30 Track** (park hâlinde) ve **EX30 Track Sürüş** (sürüşte açık kalır).

Play Console gizlilik politikası, veri güvenliği gibi beyanlar isterse: uygulama veri toplamaz, internete veri göndermez
(Faz 1'de internet izni bile yok). EX30 Reader'ın `gizlilik.html` sayfası örnek alınabilir.

## Güncelleme

Her `android-track/` değişikliğinde CI yeni AAB üretir (sürüm kodu çalışma numarasıyla artar). Aynı iç test kanalına yeni sürüm
olarak yüklenir; araba Play'den kendisi günceller.

## Notlar

- Bu paket NAVIGATION kategorisinde şablon yüzeyi kullanır; iç testte inceleme yoktur. Kapalı/açık test ya da herkese açık
  yayında incelemeden geçmesi beklenmez: iç testte kalın.
- Uygulamayı silmek tüm veriyi siler (`allowBackup=false`); sorun gidermede önce üstüne kurun.
