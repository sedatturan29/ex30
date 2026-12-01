const test = require("node:test"), assert = require("node:assert/strict");
const { load } = require("./_load");

const P = load("panel.html", ["isoPayload", "parseDid", "srcVal"]);
const R = "1EC02E80";

test("parseDid: null cevap istisna atmaz, null döner", () => assert.equal(P.parseDid(null, "E301", R), null));
test("parseDid: boş cevap null", () => assert.equal(P.parseDid("", "E301", R), null));
test("parseDid: NO DATA null", () => assert.equal(P.parseDid("NO DATA\r>", "E301", R), null));
test("parseDid: olumsuz cevap (7F) null", () => assert.equal(P.parseDid("1EC02E80037F2231", "E301", R), null));
test("parseDid: veri baytı olmayan cevap null", () => assert.equal(P.parseDid("1EC02E800362E301", "E301", R), null));
test("parseDid: normal tek çerçeve", () => assert.deepEqual(P.parseDid("1EC02E800462E30107", "E301", R), [7]));

test("isoPayload: null cevap istisna atmaz, null döner", () => assert.equal(P.isoPayload(null, R), null));
test("isoPayload: ilk çerçevenin bildirdiğinden kısa veri null", () => assert.equal(P.isoPayload("1EC02E80100A62FEE7005B", R), null));

const S = o => Object.assign({ start: 0, len: 2, scale: 1, offset: 0 }, o);
test("srcVal: null bayt dizisi istisna atmaz, null döner", () => assert.equal(P.srcVal(S(), null, false), null));
test("srcVal: boş dizi null", () => assert.equal(P.srcVal(S(), [], false), null));
test("srcVal: negatif başlangıç null (dizinin dışını okumasın)", () => assert.equal(P.srcVal(S({ start: -1 }), [1, 2], false), null));
test("srcVal: işaretli en büyük negatif", () => assert.equal(P.srcVal(S({ len: 2 }), [0x80, 0x00], true), -32768));
test("srcVal: 4 bayttan uzun istek 4 bayta kırpılır", () => assert.equal(P.srcVal(S({ len: 99 }), [0, 0, 1, 0, 9], false), 256));

const A = load("app.html", ["consAt", "dvKwh"], "var WLTP_CONS=13.45; var cfg={capNew:64};");
const pp = s => load("app.html", ["parseNum", "parsePrice"]).parsePrice(s);
test("consAt: NaN hız sonlu tüketim verir", () => assert.ok(Number.isFinite(A.consAt(NaN))));
test("consAt: negatif hız pozitif hızla aynı", () => assert.equal(A.consAt(-80), A.consAt(80)));
test("consAt: sonsuz hız NaN/Infinity değil, sonlu", () => assert.ok(Number.isFinite(A.consAt(Infinity))));
test("dvKwh: boş durum null", () => assert.equal(A.dvKwh({}), null));
test("dvKwh: negatif kalan enerji null (negatif menzil gösterilmesin)", () => assert.equal(A.dvKwh({ kwhLeft: -3 }), null));

test("parsePrice: boş null", () => assert.equal(pp(""), null));
test("parsePrice: null null", () => assert.equal(pp(null), null));
test("parsePrice: virgüllü ondalık", () => assert.equal(pp("9,9"), 9.9));
test("parsePrice: noktalı ondalık ve boşluk", () => assert.equal(pp("  12.5 "), 12.5));
test("parsePrice: negatif null", () => assert.equal(pp("-5"), null));
test("parsePrice: çok büyük null", () => assert.equal(pp("1e9"), null));
test("parsePrice: metin null", () => assert.equal(pp("abc"), null));
