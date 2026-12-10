# Mimari

```
            ┌──────────────── kaynaklar ────────────────┐
            │ SimulatedGpsSource (Faz 1, SIMULATION)     │
            │ DragyBleSource (Faz 2)  PhoneGnssSource    │
            │ RemotePhoneSource (Faz 4, WebSocket)       │
            └───────────────┬───────────────────────────┘
                            │ GpsSample (timeNanos monotonik, gpsEpochMillis, kalite, kaynak)
                            ▼
  core:timing ── SessionEngine ── TrackGeometry / TrackMatcher / LineCrossing
                 │  tur, sektör, mini sektör, delta, trend, PB/SB/optimal (RecordBook, BestSet)
                 ▼ TimingSnapshot + TimingEvent (sesli bildirim, kayıt için)
  core:hud ──── HudPresenter → HudState (biçimlenmiş metin, renk, delta çubuğu oranı)
                 ▼
  ui:hud ────── RacingHud (Compose)  ← app: HudViewModel (tek iş parçacıklı motor döngüsü)
```

## İlkeler

- **Saf çekirdek:** `core:*` modülleri Android'e bağlı değil. Aynı motor telefonda, AAOS'ta ve testlerde çalışır.
- **Tek iş parçacığı:** Motor durumludur; `HudViewModel` onu `Dispatchers.Default.limitedParallelism(1)` üzerinde sürer.
  UI yalnızca değişmez `HudState`'i okur.
- **Zaman:** Ölçüm yalnızca `GpsSample.timeNanos` (monotonik) ile yapılır; sistem saati kullanılmaz.
  Faz 2'de kaynak, doğrulanmış GPS zamanını monotonik saate bağlayarak `timeNanos` üretecek.
- **Uydurma yok:** Değer yoksa `null` → ekranda "—". Simülasyon verisi `DataSource.SIMULATION` ile işaretli ve HUD'da rozetli.
- **Karşılaştırma anahtarı:** `ComparisonKey(pist, düzen, yön, araç profili)`. Rekorlar yalnızca aynı anahtar içinde karşılaştırılır.
- **Referans kilidi:** Delta referansı turun başında seçilir; tur içinde değişmez (`setReference` bir sonraki turda uygulanır).

## Ekran düzenleri

`HudLayouts.classify(genişlikDp, yükseklikDp)`:

| Sınıf | Koşul | Hedef |
| --- | --- | --- |
| `TALL_PORTRAIT` | dikey, genişlik ≥ 600 dp | EX30 12,3" dikey orta ekran |
| `PORTRAIT` | dikey, dar | Telefon dikey |
| `LANDSCAPE` | yatay | Telefon yatay (pistte en olası kullanım) |

Bütün ölçüler ekranın kısa kenarından türetilen tek bir birimle (`u`) büyür. Sistem çubukları gizlenmez.

## Kalıcılık (Faz 3–4)

`RecordBook` şimdilik bellekte. Planlanan: Room veritabanı, kategoriler `TRACK_SESSION` ve `TRIP` ayrı tablolar;
ham telemetri ayrı dosyalarda (sürümlü biçim). Sunucu yok, abonelik yok, internetsiz çalışır.
