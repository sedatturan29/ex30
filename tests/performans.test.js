// Performans: ekranda görünmeyen ya da değişmeyen şey için iş yapılmaz
const test = require("node:test"), assert = require("node:assert/strict");
const { load, read } = require("./_load");

test("setH: aynı içerik ikinci kez yazılmaz", () => {
  const { setH } = load("app.html", ["setH"]); let n = 0;
  const el = { set innerHTML(v) { n++; } };
  setH(el, "a"); setH(el, "a"); assert.equal(n, 1); setH(el, "b"); assert.equal(n, 2); });

test("G noktası: Performans kapalıyken kare istenmez, açıkken yerine varınca durur", () => {
  const m = load("app.html", ["gKick", "gAnim", "f1", "setH"], `var gRaf=0, tab="drive", GV={tx:50,ty:20,x:0,y:0,on:true}, q=[], el={setAttribute(){}};
    var $=()=>el, requestAnimationFrame=f=>q.push(f), setTab=t=>{ tab=t; };`, ["GV", "q", "setTab"]);
  m.gKick(); assert.equal(m.q.length, 0);
  m.setTab("perf"); m.gKick(); m.gKick(); assert.equal(m.q.length, 1);
  let n = 0; while (m.q.length && n < 500) { m.q.shift()(); n++; }
  assert.ok(n > 5 && n < 100, "kare sayısı " + n); assert.equal(m.GV.x, 50); assert.equal(m.GV.y, 20); });

test("Rekorlar yalnız yeni rekorda diske yazılır", () => {
  const { pfUpdatePeaks, W } = load("app.html", ["pfUpdatePeaks", "pfMech"], "var W=[], pf={}, pfSeenT=0, pfPrev=null, pfZeroT=null, store={set:k=>W.push(k)};", ["W"]);
  const s = (t, kw) => pfUpdatePeaks({ t, kw, spd: 50 });
  s(1, 40); assert.equal(W.length, 1); s(2, 40); s(3, 30); assert.equal(W.length, 1); s(4, 41); assert.equal(W.length, 2); });

test("Şerit dolgusu: boş, yarım, dolu ve yön", () => {
  const { ribFill } = load("app.html", ["ribFill"]); let v; const el = { style: { setProperty: (k, x) => { v = x; } } };
  ribFill(el, 0); assert.equal(v, "-101%"); ribFill(el, null, true); assert.equal(v, "101%");
  ribFill(el, .5); assert.equal(v, "-50%"); ribFill(el, .25, true); assert.equal(v, "75%"); ribFill(el, 2, true); assert.equal(v, "0%"); });

test("Sürekli değişen şeritlerde left/width geçişi yok (her karede düzen hesaplatır)", () => {
  for (const l of read("app.html").split("\n")) if (/^\s*\.(dv|pv)-(rib|prib|led)\b/.test(l)) assert.doesNotMatch(l, /transition:[^}]*\b(left|width)\b/, l); });
