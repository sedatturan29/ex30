package com.ex30.batarya;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.BluetoothSocket;
import android.bluetooth.BluetoothStatusCodes;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Web Bluetooth'un küçük bir alt kümesini Android BLE ile sağlar.
 * JS tarafı: assets/ble-polyfill.js (navigator.bluetooth). Yalnızca OBD adaptörüyle
 * konuşmak için gereken işlemler var: cihaz seçme, bağlanma, bildirim açma, yazma.
 */
@SuppressWarnings({"deprecation", "MissingPermission"})
public class BleBridge {

    private static final UUID CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");

    // Klasik Bluetooth (SPP, ör. "Android-Vlink"): sayfaya sahte bir BLE servisi gibi görünür
    private static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb");
    private static final String SPP_PREFIX = "spp:";
    private static final String SPP_SVC = "0000fff0-0000-1000-8000-00805f9b34fb";
    private static final String SPP_CHR = "0000fff1-0000-1000-8000-00805f9b34fb";
    private final Map<String, BluetoothSocket> sockets = new ConcurrentHashMap<>();
    private final ExecutorService sppWriter = Executors.newSingleThreadExecutor();

    /** Seçim listesindeki bir satır. */
    private static final class Entry {
        final String id, name, label;
        Entry(String id, String name, String label) { this.id = id; this.name = name; this.label = label; }
    }

    private final Context ctx;          // uygulama bağlamı (her zaman var)
    private volatile Activity act;      // telefon ekranı açıkken; Android Auto'dan başlatılınca null olabilir
    private final WebView web;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<String, BluetoothGatt> gatts = new HashMap<>();

    private String connectCb, connectingId, notifyCb, writeCb;
    private Runnable afterPermission;
    private String permissionCb;
    private BluetoothLeScanner scanner;
    private ScanCallback scanCb;
    private AlertDialog dialog;

    BleBridge(Context ctx, WebView web) {
        this.ctx = ctx.getApplicationContext();
        this.web = web;
    }

    void setActivity(Activity a) { this.act = a; }

    private android.content.SharedPreferences prefs() { return ctx.getSharedPreferences("ex30", Context.MODE_PRIVATE); }

    /** Son seçilen adaptör (Android Auto'dan otomatik bağlanmak için). {"id","name"} ya da "". */
    @JavascriptInterface
    public String lastDevice() {
        String id = prefs().getString("lastId", null);
        if (id == null) return "";
        try {
            JSONObject o = new JSONObject();
            o.put("id", id);
            o.put("name", prefs().getString("lastName", ""));
            return o.toString();
        } catch (Exception e) { return ""; }
    }

    /** Uygulama Android Auto'dan başlatıldıysa sayfa kendiliğinden bağlanır. */
    @JavascriptInterface
    public boolean autoRequested() { return WebHost.autoRequested(); }

    @JavascriptInterface
    public boolean hasScreen() { return act != null; }

    /** Arabaya binince otomatik başlat: "on" | "off" | "unsupported" */
    @JavascriptInterface
    public String autoStartState() { return AutoStart.state(ctx); }

    /** Sistem eşleştirme penceresini açar; sonuç window.ex30AutoStartResult("ok" | "hata: …") ile döner. */
    @JavascriptInterface
    public void autoStartSetup() {
        main.post(() -> {
            Activity a = act;
            if (a == null) { js("window.ex30AutoStartResult&&ex30AutoStartResult('hata: telefonda uygulamayı açın')"); return; }
            AutoStart.setup(a, prefs().getString("lastId", null), r -> main.post(() ->
                    js("window.ex30AutoStartResult&&ex30AutoStartResult(" + JSONObject.quote(r) + ")")));
        });
    }

    @JavascriptInterface
    public void autoStartDisable() { AutoStart.disable(ctx); }


    /** Bağlıyken arka planda okumaya devam etmek için ön plan hizmetini aç/kapat. */
    @JavascriptInterface
    public void keepAlive(final boolean on) {
        main.post(() -> {
            WebHost.connected = on;
            if (on || !WebHost.bootHold()) WebHost.setKeepAlive(on);
            if (on) {
                Activity a = act;
                if (a != null && !MainActivity.asking && Build.VERSION.SDK_INT >= 33 && a.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    try { a.requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 31); } catch (Exception ignored) { }
                }
                ReaderService.start(ctx);
            } else if (!WebHost.bootHold()) {
                ReaderService.stop(ctx);
            }
        });
    }

    // ---------------------------------------------------------------- JS yardımcıları
    private static String q(String s) { return JSONObject.quote(s == null ? "" : s); }

    private int bleLogN = 0, notifyN = 0, writeNoAck = 0;
    private void blog(String m) { if (bleLogN++ < 60) js("window.ex30BleLog&&ex30BleLog(" + q(m) + ")"); }
    private void js(final String code) { main.post(() -> web.evaluateJavascript(code, null)); }

    private void resolve(String cb, String jsonValue) {
        if (cb != null) js("window.__ble&&__ble._resolve(" + q(cb) + "," + jsonValue + ")");
    }

    private void reject(String cb, String name, String msg) {
        if (cb != null) js("window.__ble&&__ble._reject(" + q(cb) + "," + q(name) + "," + q(msg) + ")");
    }

    private BluetoothAdapter adapter() {
        BluetoothManager m = (BluetoothManager) ctx.getSystemService(Context.BLUETOOTH_SERVICE);
        return m == null ? null : m.getAdapter();
    }

    private String[] permissions() {
        if (Build.VERSION.SDK_INT >= 31)
            return new String[]{Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT};
        return new String[]{Manifest.permission.ACCESS_FINE_LOCATION};
    }

    private boolean hasPermissions() {
        for (String p : permissions())
            if (ctx.checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) return false;
        return true;
    }

    void onPermissionResult() {
        Runnable r = afterPermission;
        String cb = permissionCb;
        afterPermission = null;
        permissionCb = null;
        if (r == null) return;
        if (hasPermissions()) r.run();
        else reject(cb, "NotAllowedError", "Bluetooth izni verilmedi. Ayarlar > Uygulamalar > EX30 Reader > İzinler'den 'Yakındaki cihazlar' iznini açın.");
    }

    // ---------------------------------------------------------------- JS'ten çağrılanlar
    @JavascriptInterface
    public boolean available() {
        BluetoothAdapter a = adapter();
        return a != null && a.isEnabled();
    }

    @JavascriptInterface
    public void requestDevice(final String opts, final String cb) {
        main.post(() -> {
            if (act == null) {
                // Ekran (seçim penceresi) yok — ör. orta ekranda yalnız sürüş ekranı açık: IOS-Vlink'i arayıp kendisi seçer
                if (!hasPermissions()) { reject(cb, "NotFoundError", "Bluetooth izni yok: EX30 Reader'ı açıp izin verin"); return; }
                autoPick(cb); return;
            }
            if (!hasPermissions()) {
                afterPermission = () -> startPicker(opts, cb);
                permissionCb = cb;
                act.requestPermissions(permissions(), MainActivity.REQ_BLE);
                return;
            }
            startPicker(opts, cb);
        });
    }

    /** Bağlantı biçimi (tanı/deneme): 0 = MTU 247 + yüksek öncelik + bildirim, 1 = sade (MTU/öncelik isteği yok) + bildirim,
     *  2 = sade + gösterge (indication). iCar bazı bağlantılarda hiç bayt yollamıyor; sayfa sırayla dener. */
    private volatile int mode = 0;
    @JavascriptInterface
    public void setMode(int m) { mode = Math.max(0, Math.min(2, m)); }
    @JavascriptInterface
    public int rxCount() { return notifyN; }

    @JavascriptInterface
    public String startLog() { return prefs().getString("startLog", ""); }

    /** Gemini / asistan hazırlığı: sayfanın ürettiği güncel özet (konumsuz) cihazda saklanır; ileride AppFunctions buradan okur. */
    @JavascriptInterface
    public void aiCache(String json) { if (json != null && json.length() < 20000) prefs().edit().putString("aiSummary", json).putLong("aiSummaryT", System.currentTimeMillis()).apply(); }
    static String aiSummary(Context c) { return c.getSharedPreferences("ex30", Context.MODE_PRIVATE).getString("aiSummary", "{}"); }

    /** Ayar yedeği: kayıtlı adaptör ("{id,name}" ya da boş) */
    @JavascriptInterface
    public String savedDevice() {
        try { String id = prefs().getString("lastId", null); if (id == null) return "";
            JSONObject o = new JSONObject(); o.put("id", id); o.put("name", prefs().getString("lastName", "")); return o.toString(); } catch (Exception e) { return ""; }
    }
    @JavascriptInterface
    public void restoreDevice(String id, String name) {
        if (id == null || !id.matches("([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}")) return;
        prefs().edit().putString("lastId", id).putString("lastName", name == null ? "" : name).apply();
    }

    // ---- Ayarlar > İzinler: durum listesi, eksikleri yeniden iste, sistem ayarını aç ----
    private java.util.LinkedHashMap<String, String> permNames() {
        java.util.LinkedHashMap<String, String> m = new java.util.LinkedHashMap<>();
        if (Build.VERSION.SDK_INT >= 31) { m.put(Manifest.permission.BLUETOOTH_SCAN, "Bluetooth: adaptörü bulma"); m.put(Manifest.permission.BLUETOOTH_CONNECT, "Bluetooth: adaptöre bağlanma"); }
        m.put(Manifest.permission.ACCESS_FINE_LOCATION, "Konum (GPS: yolculuk, irtifa, rota)");
        if (Build.VERSION.SDK_INT >= 29) m.put(Manifest.permission.ACCESS_BACKGROUND_LOCATION, "Konum, her zaman (uygulama kendiliğinden başlayınca da harita ve yükseklik)");
        if (Build.VERSION.SDK_INT >= 33) m.put(Manifest.permission.POST_NOTIFICATIONS, "Bildirimler (arka planda okuma, süren sürüş)");
        if (ctx.getPackageManager().hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE)) {
            m.put("android.car.permission.CAR_SPEED", "Araç: hız, vites");
            m.put("android.car.permission.CAR_ENERGY", "Araç: batarya, şarj, menzil");
            m.put("android.car.permission.CAR_TIRES_3P", "Araç: lastik basınçları");
            m.put("android.car.permission.CAR_MILEAGE_3P", "Araç: kilometre sayacı");
            m.put("android.car.permission.CAR_ENGINE_DETAILED_3P", "Araç: motor ayrıntıları");
        }
        return m;
    }
    @JavascriptInterface
    public String permList() {
        JSONArray a = new JSONArray();
        try { for (java.util.Map.Entry<String, String> e : permNames().entrySet()) {
            JSONObject o = new JSONObject(); o.put("id", e.getKey()); o.put("name", e.getValue());
            o.put("ok", ctx.checkSelfPermission(e.getKey()) == PackageManager.PERMISSION_GRANTED); a.put(o); }
            if (WakeReceiver.car(ctx)) { JSONObject o = new JSONObject(); o.put("id", "exact"); o.put("name", "Alarm (araç açılınca kendiliğinden başlama)"); o.put("ok", WakeReceiver.exactOk(ctx)); a.put(o); }
        } catch (Exception ignored) { }
        return a.toString();
    }
    /** Eksikleri ister; sistem artık sormuyorsa (iki kez reddedildi) uygulamanın izin ayarını açar. Dönüş: "ask" | "settings" | "ok" | "noact" */
    @JavascriptInterface
    public String permAsk() {
        java.util.List<String> miss = new java.util.ArrayList<>();
        for (String p : permNames().keySet()) if (ctx.checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) miss.add(p);
        if (miss.isEmpty()) {
            if (WakeReceiver.car(ctx) && !WakeReceiver.exactOk(ctx) && Build.VERSION.SDK_INT >= 31) {
                try { Intent x = new Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, android.net.Uri.fromParts("package", ctx.getPackageName(), null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    (act != null ? act : ctx).startActivity(x); return "settings"; } catch (Exception e) { permSettings(); return "settings"; }
            }
            return "ok";
        }
        final Activity a = act;
        if (a == null) { permSettings(); return "noact"; }
        android.content.SharedPreferences sp = prefs();
        boolean blocked = false;
        for (String p : miss) if (sp.getBoolean("asked:" + p, false) && !a.shouldShowRequestPermissionRationale(p)) { blocked = true; break; }
        android.content.SharedPreferences.Editor ed = sp.edit(); for (String p : miss) ed.putBoolean("asked:" + p, true); ed.apply();
        if (blocked) { permSettings(); return "settings"; }
        // Android, arka plan konumunu diğerleriyle birlikte istemeye izin vermez: önce ötekiler, sonra tek başına (ikinci basışta)
        if (Build.VERSION.SDK_INT >= 29 && miss.size() > 1) miss.remove(Manifest.permission.ACCESS_BACKGROUND_LOCATION);
        main.post(() -> { try { a.requestPermissions(miss.toArray(new String[0]), 18); } catch (Exception e) { permSettings(); } });
        return "ask";
    }
    @JavascriptInterface
    public void permSettings() {
        try {
            Intent i = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", ctx.getPackageName(), null));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            (act != null ? act : ctx).startActivity(i);
        } catch (Exception ignored) { }
    }

    /** Bildirimlerde ayrı "süren sürüş" bildirimi (sessiz, kalıcı). Boş başlık: kaldır. */
    @JavascriptInterface
    public void tripNote(String title, String text) {
        try {
            android.app.NotificationManager nm = ctx.getSystemService(android.app.NotificationManager.class);
            if (nm == null) return;
            if (title == null || title.isEmpty()) { nm.cancel(2); return; }
            if (android.os.Build.VERSION.SDK_INT >= 26)
                nm.createNotificationChannel(new android.app.NotificationChannel("ex30_trip", "Süren sürüş", android.app.NotificationManager.IMPORTANCE_LOW));
            android.content.Intent open = new android.content.Intent(ctx, MainActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP | android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            android.app.PendingIntent pi = android.app.PendingIntent.getActivity(ctx, 2, open, android.app.PendingIntent.FLAG_IMMUTABLE | android.app.PendingIntent.FLAG_UPDATE_CURRENT);
            android.app.Notification.Builder b = android.os.Build.VERSION.SDK_INT >= 26 ? new android.app.Notification.Builder(ctx, "ex30_trip") : new android.app.Notification.Builder(ctx);
            String first = text == null ? "" : text.split("\n")[0];
            nm.notify(2, b.setContentTitle(title).setContentText(first).setStyle(new android.app.Notification.BigTextStyle().bigText(text))
                    .setSmallIcon(android.R.drawable.ic_menu_directions).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
                    .setContentIntent(pi).build());
        } catch (Throwable ignored) { }
    }

    @JavascriptInterface
    public void connect(final String id, final String cb) {
        if (id.startsWith(SPP_PREFIX)) { classicConnect(id, cb); return; }
        main.post(() -> {
            BluetoothAdapter a = adapter();
            if (a == null || !a.isEnabled()) { reject(cb, "NetworkError", "Bluetooth kapalı"); return; }
            BluetoothGatt old = gatts.remove(id);
            if (old != null) { try { old.close(); } catch (Exception ignored) { } }
            connectCb = cb;
            connectingId = id;
            notifyN = 0;
            final BluetoothGatt g = a.getRemoteDevice(id).connectGatt(ctx, false, gattCb, BluetoothDevice.TRANSPORT_LE);
            gatts.put(id, g);
            main.postDelayed(() -> {
                if (cb.equals(connectCb)) {
                    connectCb = null;
                    gatts.remove(id);
                    try { g.disconnect(); g.close(); } catch (Exception ignored) { }
                    reject(cb, "NetworkError", "Bağlantı zaman aşımına uğradı. Adaptör başka bir uygulamaya bağlı olabilir.");
                }
            }, 15000);
        });
    }

    @JavascriptInterface
    public void startNotifications(final String id, final String svc, final String chr, final String cb) {
        if (id.startsWith(SPP_PREFIX)) { resolve(cb, "null"); return; }
        // Servis aramasından hemen sonra yazılan CCCD bazı araç Bluetooth yığınlarında kayboluyor: kısa bekle, cevap gelmezse bir kez daha dene
        main.postDelayed(() -> enableNotify(id, svc, chr, cb, 0), 350);
    }

    private void enableNotify(final String id, final String svc, final String chr, final String cb, final int attempt) {
        BluetoothGatt g = gatts.get(id);
        BluetoothGattCharacteristic c = find(g, svc, chr);
        if (g == null || c == null) { reject(cb, "NotFoundError", "Karakteristik bulunamadı"); return; }
        g.setCharacteristicNotification(c, true);
        BluetoothGattDescriptor d = c.getDescriptor(CCCD);
        if (d == null) { blog("bildirim: CCCD yok"); resolve(cb, "null"); return; }
        int pr = c.getProperties();
        boolean ind = (pr & BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0 && (mode == 2 || (pr & BluetoothGattCharacteristic.PROPERTY_NOTIFY) == 0);
        if (ind) blog("bildirim: gösterge (indication) açılıyor");
        byte[] val = !ind
                ? BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE : BluetoothGattDescriptor.ENABLE_INDICATION_VALUE;
        notifyCb = cb;
        boolean ok;
        if (Build.VERSION.SDK_INT >= 33) ok = g.writeDescriptor(d, val) == BluetoothStatusCodes.SUCCESS;
        else { d.setValue(val); ok = g.writeDescriptor(d); }
        if (!ok) {
            notifyCb = null;
            blog("bildirim: CCCD yazma isteği reddedildi (deneme " + (attempt + 1) + ")");
            if (attempt < 3) main.postDelayed(() -> enableNotify(id, svc, chr, cb, attempt + 1), 300);
            else reject(cb, "NetworkError", "Bildirimler açılamadı");
            return;
        }
        main.postDelayed(() -> {
            if (cb.equals(notifyCb)) {
                notifyCb = null;
                blog("bildirim: CCCD yazma onayı 3 sn içinde gelmedi (deneme " + (attempt + 1) + ")");
                if (attempt < 1) enableNotify(id, svc, chr, cb, attempt + 1); else resolve(cb, "null");
            }
        }, 3000);
    }

    @JavascriptInterface
    public void write(final String id, final String svc, final String chr, final String b64, final boolean withResponse, final String cb) {
        final byte[] data = Base64.decode(b64, Base64.DEFAULT);
        if (id.startsWith(SPP_PREFIX)) {
            sppWriter.execute(() -> {
                BluetoothSocket s = sockets.get(id);
                if (s == null) { reject(cb, "NetworkError", "Bağlı değil"); return; }
                try {
                    OutputStream out = s.getOutputStream();
                    out.write(data);
                    out.flush();
                    resolve(cb, "null");
                } catch (Exception e) {
                    reject(cb, "NetworkError", "Yazılamadı: " + e.getMessage());
                }
            });
            return;
        }
        main.post(() -> doWrite(id, svc, chr, data, withResponse, cb, 0));
    }

    @JavascriptInterface
    public void disconnect(final String id) {
        if (id.startsWith(SPP_PREFIX)) {
            BluetoothSocket s = sockets.remove(id);
            if (s != null) { try { s.close(); } catch (Exception ignored) { } }
            js("window.__ble&&__ble._disconnected(" + q(id) + ")");
            return;
        }
        main.post(() -> {
            BluetoothGatt g = gatts.remove(id);
            if (g != null) { try { g.disconnect(); g.close(); } catch (Exception ignored) { } }
            rejectPending("Bağlantı kesildi");
            js("window.__ble&&__ble._disconnected(" + q(id) + ")");
        });
    }

    /** Sayfa her ölçümde son değerleri gönderir; Android Auto ekranı bunları gösterir. */
    @JavascriptInterface
    public void publish(final String json) {
        CarData.update(json);
    }

    /**
     * Telegram Bot API çağrısı (yolculuk özeti / CSV). Yalnızca api.telegram.org'a gider; anahtar
     * sayfadan gelir, burada saklanmaz ve loga yazılmaz. Sonuç window.__tgDone(id, ok, cevap) ile döner.
     */
    @JavascriptInterface
    public void tg(final String id, final String token, final String method, final String paramsJson, final String fileName, final String fileText) {
        new Thread(() -> {
            boolean ok = false; String body;
            java.net.HttpURLConnection c = null;
            try {
                if (token == null || !token.matches("[0-9]+:[A-Za-z0-9_-]{20,}") || !method.matches("[A-Za-z]+")) throw new IllegalArgumentException("Geçersiz anahtar");
                java.net.URL u = new java.net.URL("https://api.telegram.org/bot" + token + "/" + method);
                c = (java.net.HttpURLConnection) u.openConnection();
                c.setConnectTimeout(20000); c.setReadTimeout(120000); c.setDoOutput(true); c.setRequestMethod("POST");
                JSONObject p = new JSONObject(paramsJson == null || paramsJson.isEmpty() ? "{}" : paramsJson);
                if (fileName != null && !fileName.isEmpty()) {
                    String bd = "ex30" + System.nanoTime();
                    c.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + bd);
                    java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
                    java.util.Iterator<String> it = p.keys();
                    while (it.hasNext()) {
                        String k = it.next();
                        o.write(("--" + bd + "\r\nContent-Disposition: form-data; name=\"" + k + "\"\r\n\r\n" + p.get(k) + "\r\n").getBytes(StandardCharsets.UTF_8));
                    }
                    // Görsel (rota haritası): "base64:" ile gelen PNG, sendPhoto'nun "photo" alanına
                    if (fileText != null && fileText.startsWith("base64:") && fileName.endsWith(".png")) {
                        byte[] img = android.util.Base64.decode(fileText.substring(7), android.util.Base64.DEFAULT);
                        o.write(("--" + bd + "\r\nContent-Disposition: form-data; name=\"photo\"; filename=\"" + fileName.replaceAll("[\"\\r\\n]", "_") + "\"\r\nContent-Type: image/png\r\n\r\n").getBytes(StandardCharsets.UTF_8));
                        o.write(img);
                        o.write(("\r\n--" + bd + "--\r\n").getBytes(StandardCharsets.UTF_8));
                        byte[] data = o.toByteArray();
                        c.setFixedLengthStreamingMode(data.length);
                        try (java.io.OutputStream os = c.getOutputStream()) { os.write(data); }
                    } else {
                    // 1 MB üstü CSV sıkıştırılır (.csv.gz): mobil veride daha hızlı ve güvenilir yüklenir
                    byte[] raw = fileText.getBytes(StandardCharsets.UTF_8);
                    boolean gz = raw.length > 1_000_000;
                    String fn = fileName.replaceAll("[\"\\r\\n]", "_") + (gz ? ".gz" : "");
                    if (gz) { java.io.ByteArrayOutputStream zb = new java.io.ByteArrayOutputStream(); try (java.util.zip.GZIPOutputStream z = new java.util.zip.GZIPOutputStream(zb)) { z.write(raw); } raw = zb.toByteArray(); }
                    o.write(("--" + bd + "\r\nContent-Disposition: form-data; name=\"document\"; filename=\"" + fn + "\"\r\nContent-Type: " + (gz ? "application/gzip" : "text/csv") + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
                    o.write(raw);
                    o.write(("\r\n--" + bd + "--\r\n").getBytes(StandardCharsets.UTF_8));
                    byte[] data = o.toByteArray();
                    c.setFixedLengthStreamingMode(data.length);
                    try (java.io.OutputStream os = c.getOutputStream()) { os.write(data); }
                    }
                } else {
                    byte[] data = p.toString().getBytes(StandardCharsets.UTF_8);
                    c.setRequestProperty("Content-Type", "application/json");
                    c.setFixedLengthStreamingMode(data.length);
                    try (java.io.OutputStream os = c.getOutputStream()) { os.write(data); }
                }
                int code = c.getResponseCode();
                InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
                java.io.ByteArrayOutputStream r = new java.io.ByteArrayOutputStream();
                if (in != null) { byte[] buf = new byte[8192]; int n; while ((n = in.read(buf)) > 0) r.write(buf, 0, n); in.close(); }
                body = r.toString("UTF-8");
                ok = code < 400;
            } catch (Exception e) {
                body = "{\"ok\":false,\"description\":" + JSONObject.quote("Bağlantı yok: " + e.getClass().getSimpleName()) + "}";
            } finally { if (c != null) c.disconnect(); }
            js("window.__tgDone&&__tgDone(" + JSONObject.quote(id) + "," + ok + "," + JSONObject.quote(body) + ")");
        }, "ex30-tg").start();
    }

    /** Kayıt dosyasını İndirilenler/EX30 klasörüne yazar ve paylaşma menüsünü açar. */
    @JavascriptInterface
    public void saveFile(final String name, final String mime, final String text) {
        if (ctx.getPackageManager().hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE)) {
            // Orta ekran: paylaşım menüsü yok; dosyayı aynı Wi-Fi'deki telefona QR ile sun
            LogShare.onHit = from -> js("window.ex30ShareHit&&ex30ShareHit(" + JSONObject.quote(from) + ")");
            final String r = LogShare.serve(name, text.getBytes(StandardCharsets.UTF_8));
            js("window.ex30Share&&ex30Share(" + r + ")");
        }
        main.post(() -> {
            try {
                byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues v = new ContentValues();
                    v.put(MediaStore.Downloads.DISPLAY_NAME, name);
                    v.put(MediaStore.Downloads.MIME_TYPE, mime);
                    v.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/EX30");
                    Uri uri = ctx.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                    if (uri == null) throw new IllegalStateException("dosya oluşturulamadı");
                    try (OutputStream o = ctx.getContentResolver().openOutputStream(uri)) { o.write(bytes); }
                    Toast.makeText(ctx, "İndirilenler/EX30 klasörüne kaydedildi", Toast.LENGTH_LONG).show();
                    Intent share = new Intent(Intent.ACTION_SEND);
                    share.setType(mime);
                    share.putExtra(Intent.EXTRA_STREAM, uri);
                    share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    Activity a = act;
                    if (a != null) a.startActivity(Intent.createChooser(share, "Kaydı paylaş"));
                } else {
                    File dir = ctx.getExternalFilesDir(null);
                    File f = new File(dir, name);
                    try (FileOutputStream o = new FileOutputStream(f)) { o.write(bytes); }
                    Toast.makeText(ctx, "Kaydedildi: " + f.getAbsolutePath(), Toast.LENGTH_LONG).show();
                }
            } catch (Exception e) {
                Toast.makeText(ctx, "Kaydedilemedi: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    @JavascriptInterface
    public void copy(final String text) {
        main.post(() -> {
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("EX30", text));
            Toast.makeText(ctx, "Panoya kopyalandı", Toast.LENGTH_SHORT).show();
        });
    }

    // ---------------------------------------------------------------- iç işler
    /** Seçim penceresi açılamıyorsa: 15 sn tara, adı "IOS-Vlink" (ya da "Vlink") ile başlayan ilk BLE cihazı seç ve kaydet. */
    private void autoPick(final String cb) {
        BluetoothAdapter a = adapter();
        if (a == null || !a.isEnabled()) { reject(cb, "NotFoundError", "Bluetooth kapalı"); return; }
        stopScan();
        scanner = a.getBluetoothLeScanner();
        if (scanner == null) { reject(cb, "NotFoundError", "Bluetooth tarayıcı kullanılamıyor"); return; }
        final boolean[] done = {false};
        scanCb = new ScanCallback() {
            @Override
            public void onScanResult(int callbackType, ScanResult r) {
                if (done[0]) return;
                BluetoothDevice d = r.getDevice();
                String name = d.getName();
                if (name == null && r.getScanRecord() != null) name = r.getScanRecord().getDeviceName();
                if (name == null) return;
                String ln = name.toLowerCase();
                if (!(ln.startsWith("ios-vlink") || ln.contains("vlink"))) return;
                done[0] = true; stopScan();
                prefs().edit().putString("lastId", d.getAddress()).putString("lastName", name).apply();
                try { JSONObject res = new JSONObject(); res.put("id", d.getAddress()); res.put("name", name); resolve(cb, res.toString()); }
                catch (Exception e) { reject(cb, "NotFoundError", String.valueOf(e.getMessage())); }
            }
        };
        android.bluetooth.le.ScanSettings ss = new android.bluetooth.le.ScanSettings.Builder()
                .setScanMode(android.bluetooth.le.ScanSettings.SCAN_MODE_LOW_LATENCY).build();
        try { scanner.startScan(null, ss, scanCb); } catch (Exception e) { try { scanner.startScan(scanCb); } catch (Exception e2) { reject(cb, "NotFoundError", "Tarama başlatılamadı"); return; } }
        main.postDelayed(() -> { if (!done[0]) { done[0] = true; stopScan(); reject(cb, "NotFoundError", "IOS-Vlink bulunamadı (araç açık, adaptör takılı mı?)"); } }, 15000);
    }

    private void startPicker(final String opts, final String cb) {
        BluetoothAdapter a = adapter();
        if (a == null) { reject(cb, "NotFoundError", "Bu cihazda Bluetooth yok"); return; }
        if (!a.isEnabled()) { reject(cb, "NotFoundError", "Bluetooth kapalı. Telefonun Bluetooth'unu açın."); return; }

        boolean all = false;
        final List<String> prefixes = new ArrayList<>();
        final List<String> services = new ArrayList<>();
        try {
            JSONObject o = new JSONObject(opts);
            all = o.optBoolean("acceptAllDevices", false);
            JSONArray f = o.optJSONArray("filters");
            if (f != null) for (int i = 0; i < f.length(); i++) {
                JSONObject fi = f.getJSONObject(i);
                if (fi.has("namePrefix")) prefixes.add(fi.getString("namePrefix").toLowerCase());
                if (fi.has("name")) prefixes.add(fi.getString("name").toLowerCase());
                JSONArray s = fi.optJSONArray("services");
                if (s != null) for (int j = 0; j < s.length(); j++) services.add(s.getString(j).toLowerCase());
            }
        } catch (Exception e) { all = true; }
        final boolean acceptAll = all || (prefixes.isEmpty() && services.isEmpty());

        final List<Entry> found = new ArrayList<>();
        final List<String> labels = new ArrayList<>();
        final ArrayAdapter<String> listAdapter = new ArrayAdapter<>(act, android.R.layout.simple_list_item_1, labels);

        stopScan();
        scanner = a.getBluetoothLeScanner();
        if (scanner == null) { reject(cb, "NotFoundError", "Bluetooth tarayıcı kullanılamıyor"); return; }
        scanCb = new ScanCallback() {
            @Override
            public void onScanResult(int callbackType, ScanResult r) {
                final BluetoothDevice d = r.getDevice();
                String name = d.getName();
                if (name == null && r.getScanRecord() != null) name = r.getScanRecord().getDeviceName();
                boolean match = acceptAll;
                if (!match && name != null) {
                    String ln = name.toLowerCase();
                    for (String p : prefixes) if (ln.startsWith(p)) { match = true; break; }
                }
                if (!match && r.getScanRecord() != null && r.getScanRecord().getServiceUuids() != null) {
                    for (ParcelUuid u : r.getScanRecord().getServiceUuids())
                        if (services.contains(u.getUuid().toString().toLowerCase())) { match = true; break; }
                }
                if (!match) return;
                final String nm = name;
                final String label = (name != null ? name : "(isimsiz)") + "   Bluetooth LE" + (name != null && name.toLowerCase().contains("vlink") ? "  ✓ önerilen" : "");
                main.post(() -> {
                    for (Entry x : found) if (x.id.equals(d.getAddress())) return;
                    found.add(new Entry(d.getAddress(), nm, label));
                    labels.add(label);
                    listAdapter.notifyDataSetChanged();
                    if (dialog != null) dialog.setTitle("OBD adaptörünü seçin");
                });
            }

            @Override
            public void onScanFailed(int errorCode) {
                main.post(() -> { if (dialog != null) dialog.setTitle("Tarama başarısız (kod " + errorCode + ")"); });
            }
        };
        // Bizim uygulamanın açık bıraktığı BLE bağlantısı adaptörün yayınını keser (listede görünmez): kapat
        synchronized (gatts) {
            for (BluetoothGatt g : gatts.values()) { try { g.disconnect(); g.close(); } catch (Exception ignored) { } }
            gatts.clear();
        }
        // Son kullanılan BLE adaptörü: tarama sonuç vermese de (Android sık taramayı kısıtlar) doğrudan bağlanılabilir
        try {
            String lastId = prefs().getString("lastId", null);
            if (lastId != null && !lastId.startsWith(SPP_PREFIX)) {
                String ln = prefs().getString("lastName", "");
                String label = (ln.isEmpty() ? lastId : ln) + "   Bluetooth LE  ★ son kullanılan";
                found.add(new Entry(lastId, ln, label));
                labels.add(label);
            }
        } catch (Exception ignored) { }
        // Telefona zaten bağlı BLE cihazları (başka uygulama tutuyor olabilir)
        try {
            BluetoothManager bm = (BluetoothManager) ctx.getSystemService(Context.BLUETOOTH_SERVICE);
            for (BluetoothDevice d : bm.getConnectedDevices(BluetoothProfile.GATT)) {
                String name = d.getName();
                if (name == null || !name.toLowerCase().contains("vlink")) continue;
                boolean dup = false; for (Entry x : found) if (x.id.equals(d.getAddress())) dup = true;
                if (dup) continue;
                String label = name + "   Bluetooth LE  (şu an bağlı)";
                found.add(new Entry(d.getAddress(), name, label));
                labels.add(label);
            }
        } catch (Exception ignored) { }
        android.bluetooth.le.ScanSettings ss = new android.bluetooth.le.ScanSettings.Builder()
                .setScanMode(android.bluetooth.le.ScanSettings.SCAN_MODE_LOW_LATENCY).build();
        try { scanner.startScan(null, ss, scanCb); } catch (Exception e) { scanner.startScan(scanCb); }

        // Telefonda eşleşmiş klasik Bluetooth adaptörleri (ör. Android-Vlink)
        try {
            Set<BluetoothDevice> bonded = a.getBondedDevices();
            if (bonded != null) for (BluetoothDevice d : bonded) {
                if (d.getType() == BluetoothDevice.DEVICE_TYPE_LE) continue;
                String name = d.getName();
                boolean match = acceptAll;
                if (!match && name != null) {
                    String ln = name.toLowerCase();
                    for (String p : prefixes) if (ln.startsWith(p)) { match = true; break; }
                }
                if (!match) continue;
                String label = (name != null ? name : d.getAddress()) + "   klasik Bluetooth (eşleşmiş, yedek)";
                found.add(new Entry(SPP_PREFIX + d.getAddress(), name, label));
                labels.add(label);
            }
        } catch (Exception ignored) { }

        final boolean[] picked = {false};
        dialog = new AlertDialog.Builder(act)
                .setTitle(found.isEmpty() ? "Aranıyor… (adaptör takılı, araç açık olmalı)" : "OBD adaptörünü seçin")
                .setAdapter(listAdapter, (dlg, which) -> {
                    picked[0] = true;
                    stopScan();
                    Entry d = found.get(which);
                    prefs().edit().putString("lastId", d.id).putString("lastName", d.name == null ? "" : d.name).apply();
                    try {
                        JSONObject res = new JSONObject();
                        res.put("id", d.id);
                        res.put("name", d.name == null ? JSONObject.NULL : d.name);
                        resolve(cb, res.toString());
                    } catch (Exception e) {
                        reject(cb, "NotFoundError", String.valueOf(e.getMessage()));
                    }
                })
                .setNegativeButton("İptal", (dlg, w) -> { })
                .setOnDismissListener(dlg -> {
                    stopScan();
                    dialog = null;
                    if (!picked[0]) reject(cb, "NotFoundError", "Cihaz seçilmedi");
                })
                .create();
        dialog.show();
        main.postDelayed(this::stopScan, 30000);
    }

    private void classicConnect(final String id, final String cb) {
        final String addr = id.substring(SPP_PREFIX.length());
        new Thread(() -> {
            BluetoothAdapter a = adapter();
            if (a == null || !a.isEnabled()) { reject(cb, "NetworkError", "Bluetooth kapalı"); return; }
            try { a.cancelDiscovery(); } catch (Exception ignored) { }
            BluetoothDevice d = a.getRemoteDevice(addr);
            BluetoothSocket s = null;
            String error = null;
            // Vgate iCar Pro aynı anda tek bağlantı kabul eder: bizim açık bıraktığımız BLE bağlantısı varsa kapat
            synchronized (gatts) {
                for (BluetoothGatt g : gatts.values()) { try { g.disconnect(); g.close(); } catch (Exception ignored) { } }
                gatts.clear();
            }
            BluetoothSocket prev = sockets.remove(id);
            if (prev != null) { try { prev.close(); } catch (Exception ignored) { } try { Thread.sleep(600); } catch (InterruptedException ignored) { } }
            for (int attempt = 0; attempt < 4 && s == null; attempt++) {
                BluetoothSocket t = null;
                try {
                    if (attempt > 0) Thread.sleep(attempt == 3 ? 1500 : 400);
                    if (attempt == 0) t = d.createRfcommSocketToServiceRecord(SPP);
                    else if (attempt == 1) t = d.createInsecureRfcommSocketToServiceRecord(SPP);
                    else t = (BluetoothSocket) d.getClass().getMethod("createRfcommSocket", int.class).invoke(d, 1);   // SDP'siz, kanal 1
                    t.connect();
                    s = t;
                } catch (Exception e) {
                    error = e.getMessage();
                    if (t != null) { try { t.close(); } catch (Exception ignored) { } }
                }
            }
            if (s == null) {
                reject(cb, "NetworkError", "Klasik Bluetooth bağlantısı kurulamadı (" + error + "). Adaptör başka bir telefona/uygulamaya bağlı olabilir; ya da 'IOS-Vlink' (BLE) ile deneyin");
                return;
            }
            BluetoothSocket old = sockets.put(id, s);
            if (old != null) { try { old.close(); } catch (Exception ignored) { } }
            startReader(id, s);
            resolve(cb, "[{\"uuid\":\"" + SPP_SVC + "\",\"chars\":[{\"uuid\":\"" + SPP_CHR
                    + "\",\"props\":{\"read\":false,\"write\":true,\"writeWithoutResponse\":true,\"notify\":true,\"indicate\":false}}]}]");
        }).start();
    }

    private void startReader(final String id, final BluetoothSocket s) {
        new Thread(() -> {
            byte[] buf = new byte[512];
            try {
                InputStream in = s.getInputStream();
                int n;
                while ((n = in.read(buf)) > 0) {
                    byte[] chunk = Arrays.copyOf(buf, n);
                    js("window.__ble&&__ble._notify(" + q(id) + "," + q(SPP_SVC) + "," + q(SPP_CHR) + ","
                            + q(Base64.encodeToString(chunk, Base64.NO_WRAP)) + ")");
                }
            } catch (Exception ignored) { }
            if (sockets.remove(id, s)) {
                try { s.close(); } catch (Exception ignored) { }
                js("window.__ble&&__ble._disconnected(" + q(id) + ")");
            }
        }).start();
    }

    private void stopScan() {
        if (scanner != null && scanCb != null) {
            try { scanner.stopScan(scanCb); } catch (Exception ignored) { }
        }
        scanCb = null;
    }

    private BluetoothGattCharacteristic find(BluetoothGatt g, String svc, String chr) {
        if (g == null) return null;
        try {
            BluetoothGattService s = g.getService(UUID.fromString(svc));
            return s == null ? null : s.getCharacteristic(UUID.fromString(chr));
        } catch (Exception e) {
            return null;
        }
    }

    private void doWrite(final String id, final String svc, final String chr, final byte[] data,
                         final boolean withResponse, final String cb, final int attempt) {
        BluetoothGatt g = gatts.get(id);
        BluetoothGattCharacteristic c = find(g, svc, chr);
        if (g == null || c == null) { reject(cb, "NetworkError", "Bağlı değil"); return; }
        int type = withResponse ? BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT : BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE;
        writeCb = cb;
        boolean ok;
        if (Build.VERSION.SDK_INT >= 33) ok = g.writeCharacteristic(c, data, type) == BluetoothStatusCodes.SUCCESS;
        else { c.setWriteType(type); c.setValue(data); ok = g.writeCharacteristic(c); }
        if (!ok) {
            writeCb = null;
            if (attempt < 15) main.postDelayed(() -> doWrite(id, svc, chr, data, withResponse, cb, attempt + 1), 20);
            else reject(cb, "NetworkError", "Adaptör meşgul, yazılamadı");
            return;
        }
        main.postDelayed(() -> { if (cb.equals(writeCb)) { writeCb = null; if (writeNoAck++ < 3) blog("yazma onayı 1 sn içinde gelmedi (" + (withResponse ? "onaylı" : "onaysız") + ")"); resolve(cb, "null"); } }, 1000);
    }

    private void rejectPending(String msg) {
        String n = notifyCb, w = writeCb;
        notifyCb = null;
        writeCb = null;
        reject(n, "NetworkError", msg);
        reject(w, "NetworkError", msg);
    }

    private void onNotify(BluetoothGatt g, BluetoothGattCharacteristic c, byte[] v) {
        if (v == null) return;
        if (notifyN++ == 0) blog("ilk bildirim alındı (" + v.length + " bayt)");
        js("window.__ble&&__ble._notify(" + q(g.getDevice().getAddress()) + "," + q(c.getService().getUuid().toString())
                + "," + q(c.getUuid().toString()) + "," + q(Base64.encodeToString(v, Base64.NO_WRAP)) + ")");
    }

    private volatile Runnable mtuNext;
    private final BluetoothGattCallback gattCb = new BluetoothGattCallback() {
        @Override
        public void onConnectionStateChange(final BluetoothGatt g, final int status, int newState) {
            final String id = g.getDevice().getAddress();
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                if (mode > 0) { blog("sade bağlantı (biçim " + mode + "): MTU/öncelik istenmedi"); main.postDelayed(g::discoverServices, 300); return; }
                g.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH);
                // Büyük paket (MTU): uzun çok çerçeveli cevaplar tek bildirimde gelir; olmazsa 1,5 sn sonra yine servisler aranır
                final boolean[] done = {false};
                mtuNext = () -> { if (!done[0]) { done[0] = true; main.postDelayed(g::discoverServices, 150); } };
                boolean asked = false;
                try { asked = g.requestMtu(247); } catch (Exception ignored) { }
                if (!asked) mtuNext.run(); else main.postDelayed(() -> { if (mtuNext != null) mtuNext.run(); }, 1500);
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                main.post(() -> {
                    String cb = connectCb;
                    if (cb != null && id.equals(connectingId)) {
                        connectCb = null;
                        reject(cb, "NetworkError", "Bağlanamadı (kod " + status + "). Car Scanner gibi başka bir uygulama adaptöre bağlı olabilir.");
                    } else if (gatts.get(id) == g) {
                        js("window.__ble&&__ble._disconnected(" + q(id) + ")");
                    }
                    rejectPending("Bağlantı koptu");
                    if (gatts.get(id) == g) gatts.remove(id);
                    try { g.close(); } catch (Exception ignored) { }
                });
            }
        }

        @Override
        public void onServicesDiscovered(BluetoothGatt g, int status) {
            String json;
            try {
                JSONArray arr = new JSONArray();
                for (BluetoothGattService s : g.getServices()) {
                    JSONObject so = new JSONObject();
                    so.put("uuid", s.getUuid().toString().toLowerCase());
                    JSONArray chars = new JSONArray();
                    for (BluetoothGattCharacteristic c : s.getCharacteristics()) {
                        int p = c.getProperties();
                        JSONObject pr = new JSONObject();
                        pr.put("read", (p & BluetoothGattCharacteristic.PROPERTY_READ) != 0);
                        pr.put("write", (p & BluetoothGattCharacteristic.PROPERTY_WRITE) != 0);
                        pr.put("writeWithoutResponse", (p & BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0);
                        pr.put("notify", (p & BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0);
                        pr.put("indicate", (p & BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0);
                        JSONObject co = new JSONObject();
                        co.put("uuid", c.getUuid().toString().toLowerCase());
                        co.put("props", pr);
                        chars.put(co);
                    }
                    so.put("chars", chars);
                    arr.put(so);
                }
                json = arr.toString();
            } catch (Exception e) {
                json = null;
            }
            final String result = json;
            main.post(() -> {
                String cb = connectCb;
                connectCb = null;
                if (cb == null) return;
                if (result != null) resolve(cb, result);
                else reject(cb, "NetworkError", "Servisler okunamadı");
            });
        }

        @Override
        public void onMtuChanged(BluetoothGatt g, int mtu, int status) {
            blog("MTU " + mtu + " (kod " + status + ")");
            Runnable r = mtuNext; mtuNext = null;
            if (r != null) main.post(r);
        }

        @Override
        public void onDescriptorWrite(BluetoothGatt g, BluetoothGattDescriptor d, final int status) {
            main.post(() -> {
                String cb = notifyCb;
                notifyCb = null;
                if (cb == null) return;
                blog("bildirim: CCCD yazma sonucu kod " + status);
                if (status == BluetoothGatt.GATT_SUCCESS) resolve(cb, "null");
                else reject(cb, "NetworkError", "Bildirimler açılamadı (kod " + status + ")");
            });
        }

        @Override
        public void onCharacteristicWrite(BluetoothGatt g, BluetoothGattCharacteristic c, final int status) {
            main.post(() -> {
                String cb = writeCb;
                writeCb = null;
                if (cb == null) return;
                if (status == BluetoothGatt.GATT_SUCCESS) resolve(cb, "null");
                else reject(cb, "NetworkError", "Yazılamadı (kod " + status + ")");
            });
        }

        @Override
        public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c, byte[] value) {
            onNotify(g, c, value);
        }

        @Override
        public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c) {
            if (Build.VERSION.SDK_INT < 33) onNotify(g, c, c.getValue());
        }
    };

    void shutdown() {
        stopScan();
        for (BluetoothGatt g : gatts.values()) {
            try { g.disconnect(); g.close(); } catch (Exception ignored) { }
        }
        gatts.clear();
        for (BluetoothSocket s : sockets.values()) {
            try { s.close(); } catch (Exception ignored) { }
        }
        sockets.clear();
        sppWriter.shutdownNow();
    }
}
