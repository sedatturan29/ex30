// BLE köprüsü: durum ekranları lastDevice() çağırınca bağlı kanalın bildirimleri kaybolmamalı
const test = require("node:test"), assert = require("node:assert"), fs = require("fs"), vm = require("vm");
test("lastDevice() sonrası bildirim hâlâ dinleyiciye ulaşır", async () => {
  const calls = {};
  const AndroidBle = {
    available: () => true,
    lastDevice: () => JSON.stringify({ id: "AA:BB", name: "IOS-Vlink" }),
    connect: (id, cb) => setTimeout(() => ctx.window.__ble._resolve(cb, [{ uuid: "s1", chars: [{ uuid: "c1", props: { notify: true, write: true } }] }])),
    startNotifications: (d, s, c, cb) => setTimeout(() => ctx.window.__ble._resolve(cb)),
  };
  const ctx = { window: { AndroidBle }, navigator: {}, atob: s => Buffer.from(s, "base64").toString("binary"), btoa: s => Buffer.from(s, "binary").toString("base64"), console, setTimeout, Promise, JSON, Object, Uint8Array, DataView, String, Error, Array };
  ctx.window.window = ctx.window; ctx.AndroidBle = AndroidBle;
  vm.runInNewContext(fs.readFileSync("android-app/app/src/main/assets/ble-polyfill.js", "utf8"), Object.assign(ctx, { window: ctx.window }));
  const bt = ctx.navigator.bluetooth;
  const dev = bt.lastDevice(); await dev.gatt.connect();
  const ch = await (await dev.gatt.getPrimaryService("s1")).getCharacteristic("c1");
  let got = 0; ch.addEventListener("characteristicvaluechanged", e => { got += e.target.value.byteLength; });
  await ch.startNotifications();
  bt.lastDevice(); bt.lastDevice();                       // durum ekranı her saniye çağırıyor
  ctx.window.__ble._notify("AA:BB", "s1", "c1", Buffer.from("ELM327\r>").toString("base64"));
  assert.strictEqual(got, 8);
});
