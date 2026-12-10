# Plan

Öncelik: gerçek pistte çalışan iRacing benzeri Racing HUD. Günlük seyahat kaydı ikinci ana özellik.

## Faz 1 — Fizibilite + altyapı + simülasyonlu HUD (bu teslim)

- [x] EX30 / AAOS fizibilite analizi → [EX30_COMPATIBILITY.md](EX30_COMPATIBILITY.md)
- [x] Dragy Pro protokol araştırması (uydurma yok) → [DRAGY_PROTOCOL.md](DRAGY_PROTOCOL.md)
- [x] Çok modüllü Kotlin/Compose projesi, ortak JVM motoru
- [x] Tur, sektör, mini sektör, canlı delta, trend, tahmini ve optimal tur motoru + unit testler
  (Faz 3'teki motorun çekirdeği simülasyonu gerçekçi kılmak için şimdiden yazıldı; gerçek veriyle doğrulama Faz 3'te)
- [x] Gerçek zamanlı simülasyon (25 Hz), açıkça işaretli
- [x] Dikey EX30, telefon dikey ve yatay HUD düzenleri, TR/EN

## Faz 2 — Dragy Pro

- BLE Inspector: tarama, servis/özellik listesi, tüm NOTIFY'lara abone olup ham paket kaydı (monotonik zaman damgalı)
- Paket yapısını kayıtlardan doğrulama (hız/konum karşılaştırması dahili GPS ile)
- Doğrulanan protokol için ayrıştırıcı + otomatik yeniden bağlanma, gecikme/kayıp ölçümü
- Ham telemetri dosyası (sürüm numaralı ikili/CSV)
- Dragy yoksa dahili GPS kaynağı (FusedLocation değil, ham GNSS; 1–10 Hz)

## Faz 3 — Zamanlama motorunun gerçek veriyle sağlamlaştırılması

- Gerçek pist kayıtlarıyla tekrar oynatma testleri (kayıt → motor → beklenen tur süreleri)
- GPS zaman damgası doğrulaması ve monotonik saate bağlama
- Pit yolu, out/in lap, geçersiz tur kurallarının sahada ayarı
- Kalıcı PB / sektör rekorları (pist + düzen + yön + araç profili anahtarıyla)

## Faz 4 — Paylaşım, pist kütüphanesi, analiz

- Model C: telefon → AAOS yerel ağ (WebSocket), gecikme ölçümü
- Pist kütüphanesi: İstanbul Park, Körfez, İzmir Ülkü Park — **yalnızca doğrulanmış, lisansı uygun kaynaklardan**;
  yoksa kullanıcı kendi turundan pist oluşturur ve çizgileri haritada düzenler
- Seans geçmişi, analiz ekranları, sesli bildirimler

## Faz 5 — Trip Logger, araç telemetrisi, dışa aktarma

- Otomatik seyahat kaydı (pist modu dışında), geçmiş ve istatistikler
- EX30 araç verileri (yalnızca AAOS'in izin verdiği `CarPropertyManager` özellikleri; tahmin yok, yazma yok)
- CSV / GPX / JSON

## Kararlar

| Karar | Neden |
| --- | --- |
| Yeni proje `android-track/` klasöründe, ayrı paket `com.ex30.track` | EX30 Reader'ın kurulumunu, imzasını, Play kanallarını ve CI sürümlerini etkilememek |
| Motor saf Kotlin/JVM | Telefon, AAOS ve aktarım aynı kodu kullanır; testler Android cihazsız çalışır |
| Sürüşte orta ekran: EX30 Reader'daki NAVIGATION şablon yüzeyi yöntemi (10.12 kullanıcı kararı) | Sürüşte görünmesi gerekiyor; yalnız Play iç test, HUD yalnız pist seansında, telefon yedek |
| Dragy protokolü doğrulanmadan ayrıştırıcı yok | Kullanıcı isteği; yanlış veriyle tur süresi üretmemek |
| Pist koordinatı uydurulmaz | Simülasyon pisti sentetik ve 0°/0°'da; gerçek pistler Faz 4'te kaynaklı |
