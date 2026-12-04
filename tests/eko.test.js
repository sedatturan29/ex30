// Eko puanı: sınır değerler, yol tipi, güvenlik tavanı
const test=require("node:test"), assert=require("node:assert"), {load}=require("./_load");
const L=load("panel.html", ["ecoScore","ecoCons","tripAvgSpeed"], "const MASS=1960, ECO_HI_KW=50, ECO_FAST=120, ECO_W={verim:[40,40,40], hiz:[10,20,35], hizlanma:[20,15,10], yavaslama:[15,10,5], ongoru:[10,10,5], klima:[5,5,5]}; const r1=v=>v==null||!isFinite(v)?null:Math.round(v*10)/10;");
const base=()=>({st:{outT:{n:1,sum:20}}, movingMsCar:3600e3, kmCar:60, movingMs:0, km:0, eOut:9, eIn:1.5, eHi:0, eBrk:0, eBrkReg:1, hardBrk:0, msFast:0, stops:10, msHw:1000e3, osc:900, kmCr:30});
test("kısa yolculukta puan yok", ()=>{ assert.deepStrictEqual(L.ecoScore(base(), 1, 0.2), {}); });
test("sakin sürüş yüksek puan", ()=>{ const o=L.ecoScore(base(), 60, 60*0.13); assert.ok(o.eko_puan>=95, JSON.stringify(o)); });
test("sert hızlanma, hız ve sert fren düşürür", ()=>{ const a=Object.assign(base(),{eHi:4, msFast:900e3, eBrk:0.5, hardBrk:3}); const o=L.ecoScore(a, 60, 60*0.2);
  assert.ok(o.eko_puan<60, JSON.stringify(o)); });
test("verisi olmayan bölüm atlanır", ()=>{ const a=Object.assign(base(),{eBrk:0, eBrkReg:0}); const o=L.ecoScore(a, 60, 60*0.13); assert.strictEqual(o.eko_yavaslama, undefined); assert.ok(o.eko_puan>0); });
test("yokuş yukarı beklentiyi artırır", ()=>{ const a=Object.assign(base(),{altStart:900, altEnd:1160}); const o=L.ecoScore(a, 37.6, 37.6*0.196); assert.ok(o.eko_beklenen_kWh100>18, JSON.stringify(o)); });
test("140+ km/s puanı tavanlar", ()=>{ const a=Object.assign(base(),{ms140:360e3}); const o=L.ecoScore(a, 60, 60*0.13); assert.ok(o.eko_puan<=70, JSON.stringify(o)); });
test("gereksiz rejen döngüsü öngörüyü düşürür", ()=>{ const a=Object.assign(base(),{eIn:4.5}); const o=L.ecoScore(a, 60, 60*0.13); assert.ok(o.eko_ongoru<50, JSON.stringify(o)); });
test("yavaş ve sık duruşlu yol şehir sayılır", ()=>{ const a=Object.assign(base(),{kmCar:20, stops:40, msHw:0}); const o=L.ecoScore(a, 20, 20*0.14); assert.strictEqual(o.eko_yol, "şehir"); });
test("eski yolculuk (yaklaşık): hızlanma ve hız atlanır", ()=>{ const a=Object.assign(base(),{eHi:null}); const o=L.ecoScore(a, 60, 60*0.13, {approx:true});
  assert.strictEqual(o.eko_hizlanma, undefined); assert.strictEqual(o.eko_hiz, undefined); assert.ok(o.eko_puan>0); });
