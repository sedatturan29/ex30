const test = require("node:test"), assert = require("node:assert/strict");
const { load } = require("./_load");
const J = () => load("app.html", ["jrPark"], "var jrAllCache=[]; var jrDate=s=>new Date(String(s).replace(' ','T')); var cfg={capNew:64}; var sessions=[]; var panelWin=null; globalThis.__set=a=>{jrAllCache=a};");
const A = { tur: "Otomatik", baslangic: "2026-11-30 18:55", bitis: "2026-11-30 19:30", sarj_bas: 53, sarj_bit: 44.12 };
const T = { tur: "Trip A", baslangic: "2026-11-20 08:00", bitis: "2026-12-01 07:40", sarj_bas: 80, sarj_bit: 41.9 };
const B = { tur: "Otomatik", baslangic: "2026-12-01 07:48", bitis: "2026-12-01 08:27", sarj_bas: 41.69, sarj_bit: 27.5 };

test("jrPark: araya giren Trip A değil, önceki otomatik yolculuk alınır", () => {
  const f = J(); __set([B, T, A]); const p = f.jrPark(B); assert.ok(Math.abs(p.hrs - 12.3) < 0.1); });
test("jrPark: şarj başlangıcı yoksa null", () => { const f = J(); __set([A]); assert.equal(f.jrPark({ ...B, sarj_bas: null }), null); });
test("jrPark: önceki yolculuk yoksa null", () => { const f = J(); __set([B]); assert.equal(f.jrPark(B), null); });
test("jrPark: bozuk tarih null (NaN saat döndürmez)", () => { const f = J(); __set([A]); assert.equal(f.jrPark({ ...B, baslangic: "bozuk" }), null); });
test("jrPark: şarj yükselmişse 'arada şarj' sayılır", () => { const f = J(); __set([A]); assert.equal(f.jrPark({ ...B, sarj_bas: 60 }).chg, true); });

const R = load("app.html", ["consAt", "dvKwh"], "var WLTP_CONS=13.45; var cfg={capNew:64}; var f1=(v,d)=>v.toFixed(d);");
test("rngv: bitmiş yolculuğun hızı kullanılmaz", () => {
  const src = require("./_load").read("app.html"), a = src.indexOf('  ["rngv"'), b = src.indexOf('  ["tire"', a);
  const cell = new Function("dvKwh", "consAt", "f1", "return " + src.slice(a, b).trim().replace(/,$/, ""))(R.dvKwh, R.consAt, (v, d) => v.toFixed(d));
  assert.equal(cell[2]({ kwhLeft: 40, jt: { live: false, min: 38, km: 38 } })[0], "–");
  assert.notEqual(cell[2]({ kwhLeft: 40, jt: { live: true, min: 10, km: 12 } })[0], "–");
});
