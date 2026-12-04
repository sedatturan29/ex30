// Eko puanı: sınır değerler ve bileşenler
const test=require("node:test"), assert=require("node:assert"), {load}=require("./_load");
const L=load("panel.html", ["ecoScore","ecoCons","tripAvgSpeed"], "const MASS=1960, ECO_HI_KW=50, ECO_FAST=120; const r1=v=>v==null||!isFinite(v)?null:Math.round(v*10)/10;");
const base=()=>({st:{outT:{n:1,sum:20}}, movingMsCar:3600e3, kmCar:60, movingMs:0, km:0, eOut:9, eHi:0, eBrk:0, eBrkReg:1, hardBrk:0, msFast:0});
test("kısa yolculukta puan yok", ()=>{ assert.deepStrictEqual(L.ecoScore(base(), 1, 0.2), {}); });
test("örnek sakin sürüş yüksek puan", ()=>{ const o=L.ecoScore(base(), 60, 60*0.13); assert.ok(o.eko_puan>=95, JSON.stringify(o)); });
test("sert hızlanma ve hız düşürür", ()=>{ const a=Object.assign(base(),{eHi:4, msFast:900e3, eBrk:0.5, hardBrk:3}); const o=L.ecoScore(a, 60, 60*0.2);
  assert.ok(o.eko_puan<60, JSON.stringify(o)); assert.strictEqual(o.eko_hiz, 0); });
test("verisi olmayan bölüm atlanır", ()=>{ const a=Object.assign(base(),{eBrk:0, eBrkReg:0}); const o=L.ecoScore(a, 60, 60*0.13); assert.strictEqual(o.eko_yavaslama, undefined); assert.ok(o.eko_puan>0); });
test("yokuş yukarı beklentiyi artırır", ()=>{ const a=Object.assign(base(),{altStart:900, altEnd:1160}); const o=L.ecoScore(a, 37.6, 37.6*0.196); assert.ok(o.eko_beklenen_kWh100>18, JSON.stringify(o)); });
