const test = require("node:test"), assert = require("node:assert/strict");
const { load } = require("./_load");
// Süren sürüş bildirimi: ilk satır (kapalı bildirimde görünen) ortalama batarya sıcaklığıyla başlar
const note = (vals, age, car) => {
  const f = load("panel.html", ["fresh", "noteTemp", "noteAlt", "tripNoteTick"],
    `var out=[], tnT=0, tnOn=false, MIRROR=false, CARAPI=null, running=true, geo={alt:145.4,altT:Date.now()}, vals=${JSON.stringify(vals)}, valT={avg:Date.now()-${age}};
     var window={AndroidBle:{tripNote:(t,x)=>out.push([t,x])}}; window.parent=window;
     var aaos=()=>${JSON.stringify(car)};
     var journalNow=()=>({live:true,km:12.34,min:18,cons:17.2,avgSpd:41,out:2.5,reg:0.4,net:2.1});`, ["out"]);
  f.tripNoteTick(); return f.out[0][1].split("\n")[0];
};
test("bildirim: OBD ortalama sıcaklığı ilk satırın başında", () =>
  assert.equal(note({ avg: 21.44 }, 3000, 19), "Batarya ort. 21,4 °C · Rakım 145 m · 17,2 kWh/100 km · 41 km/s"));
test("bildirim: OBD değeri yoksa aracın verisi", () => assert.match(note({}, 0, 19), /^Batarya ort\. 19,0 °C/));
test("bildirim: OBD değeri eskiyse aracın verisi", () => assert.match(note({ avg: 21.4 }, 300000, 19), /^Batarya ort\. 19,0 °C/));
test("bildirim: 0 °C ve eksi değer yazılır", () => { assert.match(note({ avg: 0 }, 0, null), /^Batarya ort\. 0,0 °C/); assert.match(note({ avg: -3.2 }, 0, null), /^Batarya ort\. -3,2 °C/); });
test("bildirim: hiç veri yoksa tire", () => assert.match(note({ avg: 21.4 }, 300000, null), /^Batarya ort\. – °C/));

// P → D: bildirim silinmez (eskiden P'de siliniyor, D'den sonra ilk 50 m'ye kadar geri gelmiyordu)
const seq = (car, steps) => {
  const f = load("panel.html", ["fresh", "noteTemp", "noteAlt", "tripNoteTick"],
    `var out=[], tnT=0, tnOn=false, MIRROR=false, CARAPI=${car ? "{}" : "null"}, running=true, geo={alt:null,altT:0}, vals={}, valT={}, j=null;
     var window={AndroidBle:{tripNote:(t,x)=>out.push([t,x])}}; window.parent=window;
     var aaos=()=>null, journalNow=()=>j;
     function step(s){ out.length=0; tnT=0; j=s.j; running=s.running!==false; if (s.alt) geo={alt:s.alt[0],altT:Date.now()-s.alt[1]}; tripNoteTick(); return out[0]||null; }`, ["step"]);
  return steps.map(f.step);
};
const live = km => ({ live: true, km, min: 5 }), last = { live: false, km: 12.3, min: 18 };
test("bildirim: orta ekranda P'de Son sürüş kalır, D'den sonra boşluk olmaz", () => {
  const r = seq(true, [{ j: live(12.3) }, { j: last, running: false }, { j: live(0), running: false }, { j: live(0.3) }]).map(x => x[0]);
  assert.match(r[0], /^Süren sürüş · 12,3 km/); assert.match(r[1], /^Son sürüş · 12,3 km/);
  assert.match(r[2], /^Süren sürüş · 0,0 km/); assert.match(r[3], /^Süren sürüş · 0,3 km/);
});
test("bildirim: telefonda OBD kopunca kalkar, sürüş görülmeden eski yolculuk gösterilmez", () => {
  assert.equal(seq(false, [{ j: last }])[0], null);
  const r = seq(false, [{ j: live(1) }, { j: last }, { j: last, running: false }, { j: last, running: false }]);
  assert.match(r[1][0], /^Son sürüş/); assert.deepEqual(r[2], ["", ""]); assert.equal(r[3], null);
});
test("bildirim: rakım 2 dk'dan eskiyse tire, 0 ve eksi değer yazılır", () => {
  const r = seq(true, [{ j: live(1), alt: [820, 60000] }, { j: live(1), alt: [820, 130000] }, { j: live(1), alt: [0, 0] }, { j: live(1), alt: [-12, 0] }]).map(x => x[1]);
  assert.match(r[0], /Rakım 820 m/); assert.match(r[1], /Rakım – m/); assert.match(r[2], /Rakım 0 m/); assert.match(r[3], /Rakım -12 m/);
});
