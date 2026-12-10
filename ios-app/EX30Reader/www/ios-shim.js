// EX30 Reader iPhone: Android uygulamasının window.AndroidBle köprüsünü CoreBluetooth'a bağlar.
// Ardından yüklenen ble-polyfill.js (Android'deki ile aynı dosya) bunun üstüne navigator.bluetooth kurar.
(function () {
  var post = function (fn, args, id) { try { window.webkit.messageHandlers.ble.postMessage({ fn: fn, args: args, id: id || "" }); } catch (e) {} };
  // Promise dönen çağrılar: son argüman polyfill'in verdiği çağrı kimliği
  function async(fn) { return function () { var a = Array.prototype.slice.call(arguments); var id = a.pop(); post(fn, a, id); }; }
  window.__iosAvail = true;
  window.__iosRx = 0;
  window.AndroidBle = {
    requestDevice: async("requestDevice"),
    connect: async("connect"),
    startNotifications: async("startNotifications"),
    write: async("write"),
    available: function () { return !!window.__iosAvail; },
    lastDevice: function () { return window.__iosLast || ""; },
    savedDevice: function () { return window.__iosLast || ""; },
    restoreDevice: function (id, name) { post("restoreDevice", [id, name || ""]); },
    rxCount: function () { return window.__iosRx || 0; },
    disconnect: function (id) { post("disconnect", [id]); },
    copy: function (t) { post("copy", [String(t)]); },
    saveFile: function (name, mime, text) { post("saveFile", [name, mime, text]); },
    keepAlive: function (on) { post("keepAlive", [!!on]); },
    publish: function () {}, setMode: function () {}
  };
  window.EX30_IOS = true;
})();
