# Zamanlama algoritmaları

Kod: `core/timing`. Testler: `core/timing/src/test`, `core/sim/src/test`, `core/hud/src/test`.

## 1. Yerel izdüşüm

Pist ölçeğinde eşdikdörtgen izdüşüm (`LocalProjection`): orta hattın ilk noktası çevresinde enlem/boylam → metre.
Birkaç km'lik pistte hata santimetre düzeyindedir.

## 2. Pist eşleştirme (`TrackMatcher`)

Her GPS noktası orta hattın en yakın segmentine izdüşürülür; çıkan değer **pist mesafesi**dir. Yanlış eşleşmeye karşı:

1. **Süreklilik penceresi:** Son eşleşme + hız × Δt çevresinde ±60 m içinde aranır. Paralel düzlükler ve firketelerin
   karşı kolu pencere dışında kalır.
2. **Yön süzgeci:** Hız ≥ 3 m/s ise segment yönü ile GPS yönü arasındaki fark > 70° olan segmentler elenir.
3. **Yeniden yakalama:** Pencerede aday yoksa tüm pistte (yön süzgeciyle) aranır.
4. Yanal uzaklık > 30 m ise eşleşme yok (pist dışı / pit yolu).

Mesafe tur sınırında sarmasın diye kesintisiz **ilerleme** tutulur: `ilerleme += işaretliFark(önceki, yeni)`.
Tur mesafesi = ilerleme − turun başladığı ilerleme.

Testler: `TrackMatcherTest` (firketede doğru kol, pencere, yeniden yakalama, sarma).

## 3. Çizgi geçişi ve interpolasyon (`LineCrossing`)

İki ardışık örnek (p0, t0) → (p1, t1) doğru parçası ile zamanlama çizgisi (a–b) kesişirse oran
`f = ((a−p0) × (b−a)) / ((p1−p0) × (b−a))`, geçiş zamanı `t0 + f·(t1−t0)`.
25 Hz'de örnekler 40 ms aralıklı; interpolasyonla geçiş zamanı örnek ızgarasından bağımsızdır
(`constantSpeedLapTimeIsExactWithInterpolation`: dört farklı faz kaymasında hata < 1 ms).

**Yön:** hareket vektörü · çizgideki pist ileri yönü > 0 olmalı. Ters geçiş tur başlatmaz; aktif turu geçersiz kılar.

## 4. Tur durumu

- **Out lap:** seans başı ya da pit çıkışından ilk başlangıç/bitiş geçişine kadar. Kaydedilir, zamanlı tur sayılmaz.
- **Zamanlı tur:** her ileri yönlü geçişte biter ve yenisi başlar. `minLapNanos`'tan (vars. 20 sn) kısa geçişler yok sayılır.
- **In lap:** pit çokgenine girilince aktif tur IN olarak kapanır (geçersiz). Pitten çıkınca out lap başlar.
- **Geçersiz tur:** GPS kaybı, ters yön, kaçırılan sektör çizgisi, pit. Geçersiz tur rekor olmaz, renk RED.

## 5. Sektörler

Sektör çizgileri sırayla beklenir. Sıradaki yerine sonraki bir çizgi geçilirse aradaki sektörler ölçülemez (RED) ve
tur geçersiz olur. Son sektör başlangıç/bitişte kapanır. Sektör süreleri toplamı tur süresine eşittir (test edildi).

### Renk (rekor güncellemesinden ÖNCE)

```
geçersiz            → RED
< tüm zamanlar en iyi (ya da ilk)  → PURPLE
< seans en iyi (ya da seansın ilki) → GREEN
diğer               → YELLOW
tamamlanmadı        → GRAY
```

Sonra rekorlar güncellenir. Bu sıra sayesinde ilk tur mordur (güncelleme önce yapılsaydı "eşit → sarı" olurdu).
Testler: `firstEverSectorsArePurple…`, `purpleGreenYellowAcrossSessions`, `recordsAreSeparatePerCarProfile`.

### Mini sektörler

Pist uzunluğu N'e (10/20/40) bölünür; sınır geçişi tur izinde doğrusal interpolasyonla bulunur; aynı renk kuralı.

## 6. Canlı delta

Her tur bir **iz** üretir: (tur mesafesi, geçen süre) kesin artan dizisi (`LapTrace`; geri giden GPS gürültüsü atlanır).

```
delta(d) = geçenSüre_şimdi − referansİzi.geçenSüreAt(d)   (ikili arama + doğrusal interpolasyon)
```

- Referans yoksa ya da tur GPS kaybıyla geçersizse delta **null** → "—".
- **Referans seçenekleri:** tüm zamanlar PB, seans en iyi, son geçerli tur, optimal, seans optimal, sabit (kayıtlı/içe aktarılmış).
- **Optimal referans izi:** en iyi sektörlerin izleri uç uca eklenir; her sektörün süresi bir öncekilerin toplamına kaydırılır.
- **Kilit:** referans tur başında seçilir; tur içinde yeni PB oluşsa da değişmez.

### Trend

Son ~1 sn'deki (zaman, delta) noktalarına en küçük kareler eğimi (sn/sn). < −0.02 kazanıyor, > +0.02 kaybediyor.
Toplam delta negatifken o an zaman kaybediliyorsa trend "kaybediyor" gösterir (test edildi).

### Tahmini tur

`tahmini = referans tur süresi + anlık delta`. Ekranda "~" ile gösterilir; kesin sonuç değildir.

### Optimal tur

En iyi geçerli sektörlerin toplamı; tüm zamanlar ve seans için ayrı (`BestSet.optimalNanos`).

## 7. Delta çubuğu

`oran = −delta / ölçek` (−1..1): pozitif = kazanç, merkezden sağa yeşil; negatif = kayıp, sola kırmızı.
±0.050 sn içi nötr renk. Ölçek ±0.5/1/2/5 sn sabit ya da otomatik: %90'ı aşınca hemen büyür, 3 sn boyunca bir
küçüğün %60'ının altında kalırsa küçülür (titreme yok). Çizim 90 ms doğrusal animasyon.

## 8. GPS kalitesi ve kaybı

- Fix yoksa ya da HDOP > 5 ise örnek zamanlamada kullanılmaz.
- İki kullanılabilir örnek arası > 500 ms ise (ya da `onTick` 500 ms veri görmezse) GPS kaybı: tur geçersiz,
  delta/tahmin gizlenir, tur süresi "—". Kayıp içinde geçen sektör RED; sonraki sektör temiz başlar.

## Bilinen sınırlar (Faz 3'te gerçek veriyle ele alınacak)

- Pist sınırı (track limits) ihlali değerlendirilmiyor; yalnızca 30 m'den uzak nokta eşleşmez.
- GPS zaman damgasının monotonik saate bağlanması kaynak katmanında yapılacak (Faz 2).
- Çizgi geçişinde konum gürültüsünün etkisi gerçek 25 Hz Dragy verisiyle ölçülecek.
