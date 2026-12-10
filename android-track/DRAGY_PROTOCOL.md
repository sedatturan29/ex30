# Dragy Pro bağlantısı

> Bu belgede **doğrulanmamış UUID ya da paket yapısı yoktur.** Dragy Pro protokolü EX30 Track tarafından henüz
> gözlenmedi. Faz 2'de cihazın kendisinden ham kayıt alınarak doğrulanacak.

## Bilinenler (kaynaklı)

| Bilgi | Kaynak |
| --- | --- |
| Dragy Pro (DRG71): u-blox 10. nesil, **25 Hz** GPS, 6 eksen IMU, 128 MB hafıza, USB-C, ~20 saat pil, "Bluetooth 4.0" | Satıcı sayfası, örn. [Tegiwa](https://www.tegiwa.com/products/dragy-pro-gps-performance-monitoring-box-drg71) (BLE mi klasik mi yazmıyor) |
| Dragy'nin kendi tur uygulaması var: dragy·Lap | [App Store](https://apps.apple.com/us/app/dragy-lap-new-gps-lap-timer/id1617703369) |
| Bazı satıcılar "RaceChrono supported" diyor | Satıcı başlıkları; RaceChrono'nun kendi sayfalarında Dragy desteği **bulunamadı** |
| RaceChrono'nun herkese açık "DIY BLE" API'si var: servis `0x1FF8`, GPS özellikleri 0x0003/0x0004, 20 baytlık GPS paketi tanımlı | [aollin/racechrono-ble-diy-device](https://github.com/aollin/racechrono-ble-diy-device), [RaceChrono DIY eğitimi](https://racechrono.com/article/2572) |

**Önemli:** RaceChrono DIY API'si RaceChrono'nun kendi belgelenmiş protokolüdür; Dragy Pro'nun bu servisi yayınladığı
**doğrulanmadı.** Yalnızca Faz 2'de cihaz bu servisi gerçekten ilan ederse o belgeye göre ayrıştırıcı yazılır.

## Bulunamayanlar

- Dragy'nin herkese açık SDK'sı ya da BLE protokol belgesi bulunamadı (Faz 1 araştırması). Dragy'ye geliştirici
  belgesi için yazılması önerilir.

## Faz 2 yöntemi

1. **BLE Inspector** (uygulama içinde, tanı ekranı): tarama, cihaz adı/RSSI, bağlanma, tüm servis ve özelliklerin
   UUID + özellik bayrakları listesi; kullanıcı kopyalayıp paylaşabilir.
2. **Raw Packet Logger:** tüm NOTIFY/INDICATE özelliklerine abone olur; her paketi
   `monotonikZamanNs, özellikUUID, uzunluk, hex` olarak dosyaya yazar. Aynı anda telefonun kendi GNSS'i de kaydedilir.
3. **Doğrulama:** Kayıtta paket frekansı (25 Hz bekleniyor), bilinen sabit noktada konum, dahili GPS'le hız eşleşmesi,
   zaman alanının artışı karşılaştırılır. Ancak bu testlerden geçen alanlar ayrıştırıcıya girer; her alanın kaynağı
   (hangi kayıtla doğrulandığı) bu belgeye eklenir.
4. **Bağlantı yönetimi:** otomatik yeniden bağlanma (üstel bekleme), MTU isteği, bağlantı aralığı önceliği (HIGH),
   paket kaybı (beklenen 40 ms aralıkta boşluk) ve gecikme (alım zamanı − GPS zamanı) sayaçları HUD'da.

## Uygulamadaki karşılığı

- `DataSource.DRAGY_PRO` tanımlı ama Faz 1'de hiçbir kod bu kaynakla örnek üretmez.
- Motor kaynaktan bağımsızdır: `GpsSample` (monotonik zaman + doğrulanmış GPS zamanı) almak yeterli.
