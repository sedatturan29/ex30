const test = require("node:test"), assert = require("node:assert/strict");
const { load, lazy } = require("./_load");
const J = (list, sessions = []) => { const f = load("app.html", ["jrPark"],
  "var jrAllCache=[]; var jrDate=s=>new Date(String(s).replace(' ','T')); var cfg={capNew:64}; var sessions=[]; var panelWin=null; var set=(a,s)=>{ jrAllCache=a; sessions=s; };", ["set"]);
  f.set(list, sessions); return f; };
const A = { tur: "Otomatik", baslangic: "2026-11-30 18:55", bitis: "2026-11-30 19:30", sarj_bas: 53, sarj_bit: 44.12 };
const T = { tur: "Trip A", baslangic: "2026-11-20 08:00", bitis: "2026-12-01 07:40", sarj_bas: 80, sarj_bit: 41.9 };
const B = { tur: "Otomatik", baslangic: "2026-12-01 07:48", bitis: "2026-12-01 08:27", sarj_bas: 41.69, sarj_bit: 27.5 };

test("jrPark: araya giren Trip A değil, önceki otomatik yolculuk; süre, yüzde ve kWh doğru", () => {
  const p = J([B, T, A]).jrPark(B);
  assert.ok(Math.abs(p.hrs - 12.3) < 0.01); assert.ok(Math.abs(p.d - 2.43) < 0.001); assert.ok(Math.abs(p.kwh - 1.5552) < 0.001); });
test("jrPark: şarj başlangıcı yoksa null", () => assert.equal(J([A]).jrPark({ ...B, sarj_bas: null }), null));
test("jrPark: önceki yolculuk yoksa null", () => assert.equal(J([B]).jrPark(B), null));
test("jrPark: bozuk tarih null", () => assert.equal(J([A]).jrPark({ ...B, baslangic: "bozuk" }), null));
test("jrPark: şarj yükselmişse 'arada şarj' sayılır", () => assert.equal(J([A]).jrPark({ ...B, sarj_bas: 60 }).chg, true));
test("jrPark: park süresiyle çakışan şarj oturumu varsa 'arada şarj'", () => {
  const t1 = new Date("2026-11-30T22:00").getTime(), t2 = new Date("2026-11-30T23:00").getTime();
  assert.equal(J([A], [{ type: "charge", start: t1, end: t2 }]).jrPark(B).chg, true); });
test("jrPark: park dışındaki şarj oturumu sayılmaz", () => {
  const t1 = new Date("2026-11-29T22:00").getTime(), t2 = new Date("2026-11-29T23:00").getTime();
  assert.equal(J([A], [{ type: "charge", start: t1, end: t2 }]).jrPark(B).chg, undefined); });

// Menzil (ortalama hız): hesap ayrı fonksiyonda (rangeAtAvg), hücre yalnızca biçimler
const R = lazy(() => load("app.html", ["consAt", "dvKwh", "rangeAtAvg"], "var WLTP_CONS=13.45; var cfg={capNew:64};"));
test("rangeAtAvg: 30 dk'da 30 km (60 km/s), 40 kWh → 40·100/consAt(60)", () => {
  const r = R.rangeAtAvg({ kwhLeft: 40, jt: { live: true, min: 30, km: 30 } });
  assert.equal(r.v, 60); assert.equal(Math.round(r.km), Math.round(4000 / R.consAt(60))); });
test("rangeAtAvg: bitmiş yolculuk null", () => assert.equal(R.rangeAtAvg({ kwhLeft: 40, jt: { live: false, min: 38, km: 38 } }), null));
test("rangeAtAvg: 3 dk'dan kısa ya da 0,5 km'den az null", () => {
  assert.equal(R.rangeAtAvg({ kwhLeft: 40, jt: { live: true, min: 2.9, km: 5 } }), null);
  assert.equal(R.rangeAtAvg({ kwhLeft: 40, jt: { live: true, min: 10, km: 0.5 } }), null); });
test("rangeAtAvg: kalan enerji yoksa null", () => assert.equal(R.rangeAtAvg({ jt: { live: true, min: 10, km: 10 } }), null));
