const test = require("node:test"), assert = require("node:assert/strict");
const { load, lazy } = require("./_load");

// consAt: değer kontrolü (yalnızca "sonlu" değil)
const C = lazy(() => load("app.html", ["consAt", "wltpUpd"], "var WLTP_CONS=13.45; var cfg={capNew:64}; var get=()=>WLTP_CONS;", ["get"]));
test("consAt: WLTP hızında (46,5) WLTP tüketimi", () => assert.ok(Math.abs(C.consAt(46.5) - 13.45) < 1e-9));
test("consAt: 74 km/s ≈ 16,5 (30.11 sürüşünün düz yol karşılığı ~16,4)", () => assert.ok(Math.abs(C.consAt(74) - 16.5) < 0.15));
test("consAt: hız arttıkça tüketim artar", () => assert.ok(C.consAt(110) > C.consAt(90) && C.consAt(90) > C.consAt(60)));
test("consAt: hiçbir hızda 11'in altına inmez", () => { for (const v of [0, 5, 10, 20, 30]) assert.ok(C.consAt(v) >= 11, String(v)); });
test("wltpUpd: araç kapasitesi 60 → 12,61", () => { C.wltpUpd({ kwhCap: 60 }); assert.equal(C.get(), 12.61); });
test("wltpUpd: saçma kapasite (30 / 95) değeri değiştirmez", () => { C.wltpUpd({ kwhCap: 66 }); C.wltpUpd({ kwhCap: 30 }); C.wltpUpd({ kwhCap: 95 }); assert.equal(C.get(), 13.87); });

// parseNum / parsePrice: sıkı ayrıştırma; şarj kaydı da aynı ayrıştırıcıyı kullanır
const N = lazy(() => load("app.html", ["parseNum", "parsePrice"]));
test("parseNum: binlik nokta + ondalık virgül", () => assert.equal(N.parseNum("1.234,5"), 1234.5));
test("parseNum: '12abc' null (yarım sayı kabul edilmez)", () => assert.equal(N.parseNum("12abc"), null));
test("parseNum: boş/null null", () => { assert.equal(N.parseNum(""), null); assert.equal(N.parseNum(null), null); });
test("parsePrice: '1.234,5' 200 TL üstü → null", () => assert.equal(N.parsePrice("1.234,5"), null));
test("parsePrice: '12abc' null", () => assert.equal(N.parsePrice("12abc"), null));
test("cjSave aynı ayrıştırıcıyı kullanır (kendi parseFloat'ı yok)", () => {
  const src = require("./_load").read("app.html"), i = src.indexOf("function cjSave("), j = src.indexOf("\nfunction ", i + 10);
  assert.ok(/parseNum\(/.test(src.slice(i, j)) && !/parseFloat\(/.test(src.slice(i, j))); });

// İstasyon fiyatı: AC/DC ayrımı; bilinmiyorsa iki fiyat varken tahmin edilmez
const S = (sum) => load("app.html", ["isDc", "stPrice"], "var summarize=" + sum + ";");
const ok = lazy(() => S("s=>({peakIn:s.p})")), bad = lazy(() => S("s=>{ throw new Error('bozuk') }"));
test("isDc: 50 kW DC, 11 kW AC, tam 22 kW AC", () => { assert.equal(ok.isDc({ p: 50 }), true); assert.equal(ok.isDc({ p: 11 }), false); assert.equal(ok.isDc({ p: 22 }), false); });
test("isDc: özet hata verirse bilinmiyor (null), AC sayılmaz", () => assert.equal(bad.isDc({}), null));
test("isDc: tepe güç yoksa bilinmiyor (null)", () => assert.equal(ok.isDc({ p: null }), null));
test("stPrice: DC ve AC fiyatı seçilir", () => { assert.equal(ok.stPrice({ ac: 9.9, dc: 14.5 }, { p: 50 }), 14.5); assert.equal(ok.stPrice({ ac: 9.9, dc: 14.5 }, { p: 11 }), 9.9); });
test("stPrice: tip bilinmiyor ve iki fiyat varsa null", () => assert.equal(bad.stPrice({ ac: 9.9, dc: 14.5 }, {}), null));
test("stPrice: tip bilinmiyor, tek fiyat varsa o", () => assert.equal(bad.stPrice({ ac: 9.9 }, {}), 9.9));

// Okuma modu: hata yutulmaz, kaydedilir
const RM = (pw, tab, carPage) => load("app.html", ["applyReadMode"], `var LOG=[]; var log=s=>LOG.push(s); var panelWin=${pw}; var tab=${JSON.stringify(tab)}; var carPage=${JSON.stringify(carPage)}; var setPw=p=>{ panelWin=p; };`, ["LOG", "setPw"]);
test("applyReadMode: araçta Sürüş açıkken telefonda Performans olsa da Sürüş önceliği", () => {
  const c = [], f = RM("null", "perf", "drive"); f.setPw({ ex30Perf: v => c.push(["p", v]), ex30Drive: v => c.push(["d", v]) }); f.applyReadMode();
  assert.deepEqual(c, [["p", false], ["d", true]]); });
test("applyReadMode: panel yoksa istisna yok", () => assert.doesNotThrow(() => RM("null", "drive", null).applyReadMode()));
test("applyReadMode: panel hata verirse olay kaydına yazılır", () => {
  const f = RM("{ ex30Perf: () => { throw new Error('patladı') } }", "drive", null); f.applyReadMode();
  assert.ok(f.LOG.some(s => /Okuma modu ayarlanamadı/.test(s))); });
