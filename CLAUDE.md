# EX30 Reader — çalışma kuralları

Yanıtlar Türkçe ve kısa. Her güncelleme yanıtı APK / Play (AAOS) AAB / Telefon Play AAB / Web / Sürümler bağlantılarıyla biter.

## Güvenlik ve gizlilik
- OBD yalnızca okuma: AT komutları ve UDS 0x22. ECU'ya yazma yok; 0x2A, 0x2C, 0x10 (oturum değişimi) yok.
- Anahtar, token istenmez; Telegram anahtarı yalnızca cihazda, Play JSON yalnızca GitHub Secrets'ta.
- Telegram'a konum, irtifa, kilometre sayacı, VIN, MAC gitmez (TG_PRIVATE süzgeci; hata raporu tgScrub).
  Tek istisna: Ayarlar > Telegram > "Harita (konum içerir)" kullanıcı açarsa yolculuk haritası resmi gider (varsayılan kapalı, 10.12 kullanıcı isteği).
- Kullanıcının e-postası dışarı paylaşılmaz.

## Her değişiklikte
1. `python3 tools/build.py` ve `npm test` (sözdizimi testi dahil) geçmeden commit yok.
2. Commit mesajı sonu: `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>` ve `Claude-Session:` satırı.
3. `git pull --rebase` → push → ~290 sn bekle → `gh run list -L 2` (yalnız REST `gh api`, GraphQL kapalı).
4. Emin olunmayan bulgular düzeltilmez, ayrıca listelenir. İstenmeyen yeni iş başlatılmaz.

## Android / orta ekran (AAOS): kurulumu bozmamak için
Bu kurallar 08–09.12'deki "tek simge" hatasından çıktı: tam uygulama simgesi kaldırılınca silip yeniden kuran kullanıcı ne izin verebildi ne adaptör seçebildi.
- **Giriş noktası kaldırılmaz.** EX30 Reader (MainActivity, LAUNCHER) simgesi her yapıda kalır. Simge, etkinlik, servis ya da alıcı kaldırmak / gizlemek kullanıcı onayı ve aşağıdaki kontrol olmadan yapılmaz.
- **Etkinliğe bağlı akışlar:** izin isteme (askFirstRun), adaptör seçme penceresi (BleBridge.requestDevice → AlertDialog), klavye gerektiren girişler bir Activity ister. Bunların yolunu değiştiren her değişiklikte "etkinlik yokken ne olur?" yanıtlanır ve bir yedek yol bırakılır.
- **Manifest değişikliği kontrolü** (src/main ve src/car AndroidManifest): değişiklikten önce ve sonra şu senaryolar tek tek düşünülür ve yanıtta yazılır:
  1. Sıfır kurulum (sil → kur): izinler nereden sorulur, adaptör nasıl seçilir, Telegram nereden girilir?
  2. Üstüne güncelleme: veriler, kayıtlı adaptör, otomatik başlama.
  3. Araç açılışı (BOOT_COMPLETED / uykudan dönüş): arka planda başlar mı, bildirim görünür mü?
  4. Sürüşte (P dışı): Volvo yalnızca distraction-optimized ekranları açar; tam uygulama açılmaz.
- **Sürüş yüzeyi (Car App NavigationTemplate):** dokunuşların sayfaya gittiği arabada doğrulanmadıkça, temel işler (bağlan/kes, adaptör, izin) yalnızca o yüzeye bırakılmaz; şablon ekranında (ConnScreen vb.) ya da tam uygulamada da bulunur.
- Arabada denenmemiş Android değişiklikleri yanıtta "arabada denenmedi" diye belirtilir ve Denenecekler'e eklenir.
- `android:allowBackup="false"`: uygulamayı silmek tüm veriyi (Telegram anahtarı, adaptör, kayıtlar) siler; sorun gidermede önce üstüne kurma önerilir.

## Bekleyen kararlar
- **İmza anahtarı yenileme (10.12, kullanıcı "sonra hallederiz" dedi):** Anahtar 29.11'den beri GitHub Secrets'ta (EX30_KEYSTORE_BASE64 vb.) ama ilk hali şifresiz olarak depo geçmişinde (d4642ea) duruyor; büyük ihtimalle bugünkü anahtarla aynı, yani gizli sayılmaz. Uygulama başkalarıyla paylaşılacaksa önce yeni anahtar: APK kurulumlarında bir kez sil-kur (veri gider; önce CSV dışa aktarma), Play'de Play Console'dan upload key sıfırlama, yeni anahtarı kullanıcı GitHub Settings → Secrets'a girer (Actions yolu bu ortamda kapalı). Kullanıcıya fırsat çıktığında hatırlat.
