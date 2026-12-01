const test = require("node:test"), assert = require("node:assert/strict");
const { load } = require("./_load"), { fakeElm } = require("./fake-elm");

// ---- Geniş alım filtresi (panel.html) ----
const M = () => load("panel.html", ["maskFits", "maskCheck"],
  `var pcfg={}; var curRx="MASK", curEcu="x"; var maskOff=false, maskOk=false, maskFails=0, maskTrial=0; var LOG=[]; var log=s=>LOG.push(s);
   var st = { get:()=>({curRx,maskOff,maskOk,maskFails,maskTrial,LOG}), set:o=>{ if('curRx' in o) curRx=o.curRx; if('mask' in o) pcfg.mask=o.mask; } };`, ["st"]);
const empty = { "4801": null }, good = { "4801": [1, 2] };

test("maskFits: beş ünitenin cevap adresi geçer", () => { const m = M(); for (const r of ["1EC6AE80","1EC6EE80","1EC02E80","1EE02E80","1ECA0E80"]) assert.equal(m.maskFits(r), true, r); });
test("maskFits: istek adresi ve boş girdi geçmez", () => { const m = M(); assert.equal(m.maskFits("1DD01635"), false); assert.equal(m.maskFits(""), false); assert.equal(m.maskFits(null), false); });
test("maskFits: ayarda kapalıysa geçmez", () => { const m = M(); m.st.set({ mask: false }); assert.equal(m.maskFits("1EC6AE80"), false); });
test("maskCheck: maskeyle cevap gelirse çalışıyor sayılır", () => { const m = M(); m.maskCheck(good); assert.equal(m.st.get().maskOk, true); assert.equal(m.st.get().maskFails, 0); });
test("maskCheck: araç uykudaysa (ünite başına filtreyle de cevap yok) maske kalıcı kapanmaz", () => {
  const m = M(); for (let i = 0; i < 3; i++) m.maskCheck(empty);           // maskeyle 3 boş → ünite başına filtreyle dene
  m.st.set({ curRx: "1EC6AE80" }); for (let i = 0; i < 3; i++) m.maskCheck(empty);  // ünite başına filtreyle de boş → uyku
  assert.equal(m.st.get().maskOff, false); assert.ok(!m.st.get().LOG.some(s => /çalışmadı/.test(s)));
});
test("maskCheck: maske gerçekten bozuksa (ünite başına filtreyle cevap var) kapanır ve kaydedilir", () => {
  const m = M(); for (let i = 0; i < 3; i++) m.maskCheck(empty);
  m.st.set({ curRx: "1EC6AE80" }); m.maskCheck(good);
  assert.equal(m.st.get().maskOff, true); assert.ok(m.st.get().LOG.some(s => /çalışmadı/.test(s)));
});

// ---- Cevap başlığı: başka ünitenin tek çerçevesi kabul edilmez ----
const P = load("panel.html", ["isoPayload", "parseDid"]);
test("parseDid: başka ünitenin (motor) cevabı VCU için kabul edilmez", () => assert.equal(P.parseDid("1EC6EE800462E30107", "E301", "1EC02E80"), null));
test("parseDid: başlıksız (ATH0) cevap hâlâ çözülür", () => assert.deepEqual(P.parseDid("62E30107", "E301", "1EC02E80"), [7]));

// ---- El sıkışma: ayar komutları (sahte ELM) ----
const A = () => load("app.html", ["runInit", "svcSkipNext"]);
const CMDS = ["ATE0", "ATL0", "ATS0", "ATH1"];
test("runInit: hepsi OK → bad 0, her komut bir kez", async () => { const f = fakeElm({}); const bad = await A().runInit(CMDS, f.io); assert.equal(bad, 0); assert.deepEqual(f.sent, CMDS); });
test("runInit: geç cevap waitLate ile alınır, komut tekrar yollanmaz", async () => {
  const f = fakeElm({ ATL0: ["TIMEOUT"] }, { ATL0: "OK" }); const bad = await A().runInit(CMDS, f.io);
  assert.equal(bad, 0); assert.equal(f.sent.filter(c => c === "ATL0").length, 1); });
test("runInit: geç cevap da gelmezse komut bir kez tekrar yollanır", async () => {
  const f = fakeElm({ ATL0: ["TIMEOUT", "OK"] }, {}); const bad = await A().runInit(CMDS, f.io);
  assert.equal(bad, 0); assert.equal(f.sent.filter(c => c === "ATL0").length, 2); });
test("runInit: STOPPED → bekle ve bir kez dene; yine STOPPED ise bad sayılır", async () => {
  const f = fakeElm({ ATE0: ["STOPPED", "OK"], ATS0: ["STOPPED", "STOPPED"] }); const bad = await A().runInit(CMDS, f.io);
  assert.equal(bad, 1); });
test("runInit: '?' (bilinmeyen komut) bad sayılır", async () => { const f = fakeElm({ ATH1: ["?"] }); assert.equal(await A().runInit(CMDS, f.io), 1); });

// ---- El sıkışma: hangi seri kanalın atlanacağı ----
const E78 = "e7810a71-73ae-499d-8c15-faa9aef0c3f2";
test("svcSkipNext: E78'de hiç cevap yoksa sonraki sefer E78 atlanır", () => assert.equal(A().svcSkipNext(E78, E78, ["ATI→boş 1500ms", "ATWS→TIMEOUT 3000ms"], false, false), true));
test("svcSkipNext: E78 cevap verdi ama tutmadıysa (STOPPED) tercih değişmez", () => assert.equal(A().svcSkipNext(E78, E78, ["ATI→STOPPED 2600ms"], false, false), false));
test("svcSkipNext: telefon adaptörü tutuyorsa tercih değişmez", () => assert.equal(A().svcSkipNext(E78, E78, ["ATI→boş 1500ms"], true, false), false));
test("svcSkipNext: 18F0'da da olmadıysa E78'e geri dönülür", () => assert.equal(A().svcSkipNext(0x18f0, E78, ["ATI→STOPPED 2600ms"], false, true), false));
test("svcSkipNext: kanal bilinmiyorsa tercih değişmez", () => assert.equal(A().svcSkipNext(null, E78, ["ATI→boş"], false, true), true));
