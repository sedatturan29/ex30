# Görevler

## Faz 1 — tamamlanan

- [x] Fizibilite: EX30_COMPATIBILITY.md, DRAGY_PROTOCOL.md
- [x] `android-track/` çok modüllü proje, ayrı paket, ayrı CI iş akışı
- [x] Zamanlama motoru: eşleştirme, interpolasyonlu çizgi geçişi, tur/out/in, pit, sektör, mini sektör, renk, delta, trend, tahmini, optimal, referans kilidi
- [x] Unit testler (JVM): zamanlama, delta, sektör renkleri, optimal, GPS kaybı, simülasyon, HUD biçimleri
- [x] Simülasyon kaynağı (sentetik pist, 25 Hz, deterministik, GPS kesintisi senaryosu)
- [x] Compose Racing HUD: dikey EX30 / telefon dikey / yatay, TR/EN, renk + simge + sayı

## Sıradaki (Faz 2)

- [ ] Tanı ekranı: API seviyesi, ekran boyutu (dp), UX kısıtı durumu
- [ ] BLE Inspector + Raw Packet Logger
- [ ] Dragy Pro protokol doğrulaması (cihaz kaydıyla)
- [ ] Telefon GNSS kaynağı (Dragy yokken)
- [ ] Ön plan servisi + izin akışı (etkinlikte, yedek yolla)
- [ ] Sesli bildirimler (TimingEvent'lerden; kapatılabilir)

## Arabada / pistte denenecekler

1. EX30 orta ekran: Play Console'da yeni uygulama (com.ex30.track), Android Automotive OS form faktörü, iç test kanalına imzalı `car` AAB'si. (İmza: CI şimdilik imzasız AAB üretir.)
   Simgeler: "EX30 Track" (tam, park) ve "EX30 Track Sürüş" (şablon, sürüşte).
2. Park hâlinde HUD düzeni: `TALL_PORTRAIT` sınıfı seçiliyor mu, yazılar okunuyor mu, sistem çubukları açık mı?
3. EX30 Track Sürüş: SIM başlat → P → D, HUD yüzeyde akıcı mı, görünür alan (eylem çubuğu) doğru mu, delta çubuğu gecikmesi?
   Tam uygulama P → D: engelleniyor mu, simülasyon arka planda sürüyor mu?
4. Telefon tutucuda yatay HUD: güneşte okunabilirlik, delta çubuğu görünürlüğü.
5. Dragy Pro: orta ekrandan ve telefondan BLE tarama; servis listesi (Faz 2 Inspector ile).

Bu teslimdeki Android kodu **arabada denenmedi**; Android derlemesi GitHub Actions'ta yapılır.
