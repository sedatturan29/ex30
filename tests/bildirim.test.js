const test = require("node:test"), assert = require("node:assert/strict");
const { load } = require("./_load");
// Süren sürüş bildirimi: ilk satır (kapalı bildirimde görünen) ortalama batarya sıcaklığıyla başlar
const note = (vals, age, car) => {
  const f = load("panel.html", ["fresh", "noteTemp", "tripNoteTick"],
    `var out=[], tnT=0, tnOn=false, MIRROR=false, vals=${JSON.stringify(vals)}, valT={avg:Date.now()-${age}};
     var window={AndroidBle:{tripNote:(t,x)=>out.push([t,x])}}; window.parent=window;
     var aaos=()=>${JSON.stringify(car)};
     var journalNow=()=>({live:true,km:12.34,min:18,cons:17.2,avgSpd:41,out:2.5,reg:0.4,net:2.1});`, ["out"]);
  f.tripNoteTick(); return f.out[0][1].split("\n")[0];
};
test("bildirim: OBD ortalama sıcaklığı ilk satırın başında", () =>
  assert.equal(note({ avg: 21.44 }, 3000, 19), "Batarya ort. 21,4 °C · 17,2 kWh/100 km · 41 km/s"));
test("bildirim: OBD değeri yoksa aracın verisi", () => assert.match(note({}, 0, 19), /^Batarya ort\. 19,0 °C/));
test("bildirim: OBD değeri eskiyse aracın verisi", () => assert.match(note({ avg: 21.4 }, 300000, 19), /^Batarya ort\. 19,0 °C/));
test("bildirim: 0 °C ve eksi değer yazılır", () => { assert.match(note({ avg: 0 }, 0, null), /^Batarya ort\. 0,0 °C/); assert.match(note({ avg: -3.2 }, 0, null), /^Batarya ort\. -3,2 °C/); });
test("bildirim: hiç veri yoksa tire", () => assert.match(note({ avg: 21.4 }, 300000, null), /^Batarya ort\. – °C/));
