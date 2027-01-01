package com.ex30.batarya;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.MutableContextWrapper;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.ViewGroup;
import android.webkit.GeolocationPermissions;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Uygulamanın tek WebView'u. Telefon ekranı açıkken MainActivity'de görünür; Android Auto'dan
 * başlatıldığında ekransız çalışır ve son adaptöre kendiliğinden bağlanır. Böylece okuma, kayıt ve
 * otomatik yolculuk telefondaki ile aynı kodla yürür; ekran sonradan açılırsa aynı oturum görünür.
 */
final class WebHost {

    private static WebHost inst;
    private static volatile boolean autoReq;
    private static volatile boolean keepAlive;
    private static volatile boolean carSession;
    private static volatile boolean linkHold;
    private PhoneLink link;

    final WebView web;
    final BleBridge ble;
    private final MutableContextWrapper wrap;
    private final Context app;
    private final Handler h = new Handler(Looper.getMainLooper());
    private Activity act;
    private CarBridge carBridge;
    private GeolocationPermissions.Callback geoCb;
    private String geoOrigin;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!keepAlive) return;
            web.evaluateJavascript("window.__ex30tick&&__ex30tick()", null);
            h.postDelayed(this, 100);
        }
    };

    static boolean autoRequested() { return autoReq; }

    static WebHost get(Context c) {
        if (inst == null) inst = new WebHost(c.getApplicationContext());
        return inst;
    }

    static WebHost peek() { return inst; }

    /** Android Auto ekranı açıldı: ekran yoksa ekransız başlat ve bağlan. */
    void evalJs(String js) { h.post(() -> { try { web.evaluateJavascript(js, null); } catch (Throwable ignored) { } }); }

    /** Başlatma geçmişi (son 15): uygulamanın ne zaman, neyle başladığı — hata raporunda görünür.
     *  Nedenler: açılış (BOOT), güncelleme, alarm (uykudan dönüş), adaptör göründü (eşleştirme), uygulama açıldı. */
    static void startNote(Context c, String why) {
        try {
            android.content.SharedPreferences p = c.getSharedPreferences("ex30", Context.MODE_PRIVATE);
            String old = p.getString("startLog", "");
            String line = new java.text.SimpleDateFormat("dd.MM HH:mm:ss", java.util.Locale.US).format(new java.util.Date()) + " " + why
                    + (ReaderService.running ? " (zaten çalışıyordu)" : "");
            String[] a = (line + "\n" + old).split("\n");
            StringBuilder b = new StringBuilder(); for (int i = 0; i < Math.min(15, a.length); i++) { if (a[i].isEmpty()) continue; if (b.length() > 0) b.append('\n'); b.append(a[i]); }
            p.edit().putString("startLog", b.toString()).apply();
        } catch (Throwable ignored) { }
    }

    /** Olay kaydına bir satır (WebView varsa). */
    static void jsLog(String m) {
        final WebHost w = inst; if (w == null) return;
        w.h.post(() -> w.web.evaluateJavascript("typeof log==='function'&&log(" + org.json.JSONObject.quote(m) + ")", null));
    }

    static void onCarStart(Context c) {
        carSession = true;
        autoReq = true;
        WebHost w = get(c);
        w.web.evaluateJavascript("window.ex30AutoConnect&&ex30AutoConnect()", null);
    }

    /** Uygulamaya (yeniden) tıklandı ya da ekran öne geldi: bağlantı düzenini hemen yeniden kontrol et. */
    static void onCarShow() {
        WebHost w = inst;
        if (w != null) w.h.post(() -> w.web.evaluateJavascript("window.ex30Open&&ex30Open()", null));
    }

    /** Android Auto oturumu kapandı. Bağlantı sürüyorsa okumaya devam edilir (araç kapanınca biter). */
    /** Araç ekranında (Android Auto / orta ekran EX30 Sürüş) hangi sayfa açık: OBD okuma önceliği buna göre ayarlanır. */
    static void carPage(String p) {
        WebHost w = inst;
        if (w == null) return;
        final String js = "window.ex30CarPage&&ex30CarPage(" + (p == null ? "null" : org.json.JSONObject.quote(p)) + ")";
        w.h.post(() -> w.web.evaluateJavascript(js, null));
    }

    static void onCarStop() {
        carPage(null);
        carSession = false;
        autoReq = false;
        maybeRelease();
    }

    // ---- Orta ekran açılışı: 10 dk boyunca son adaptöre bağlanmayı dene ----
    private static volatile long bootUntil;
    static volatile boolean connected;
    static boolean bootHold() { return System.currentTimeMillis() < bootUntil; }
    /** Orta ekran: uygulama elle açılıp OBD'ye bağlandıysa da (onBoot hiç çağrılmadan) hizmet araç açık kaldıkça sürsün.
     *  Yoksa P'de adaptör kopunca ya da D'de yeniden bağlanma başarısız olunca hizmet duruyor, bildirimler de siliniyordu (01.01). */
    static void holdInCar(Context c) {
        if (c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE)) bootUntil = Long.MAX_VALUE;
    }
    static void onBoot(Context c) {
        // Orta ekranda araç açık kaldıkça çalış: OBD olmasa da aracın kendi verileriyle kayıt tutulur.
        // Araç kapanınca sistem uykuya geçer ve hizmet onunla durur.
        // Telefonda (adaptör yayına başlayınca uyanma) sınırsız değil: 15 dk içinde bağlanamazsa arka planı bırak
        boolean car = c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE);
        bootUntil = car ? Long.MAX_VALUE : System.currentTimeMillis() + 15 * 60_000L;
        autoReq = true;
        ReaderService.start(c);   // açılış yayınından ön plan hizmeti başlatmaya izin var; sonrasında olmayabilir
        WebHost w = get(c);
        w.web.evaluateJavascript("window.ex30CarStart?ex30CarStart('araç açıldı'):(window.ex30AutoConnect&&ex30AutoConnect())", null);
        if (!car) { final long until = bootUntil; w.h.postDelayed(() -> { if (bootUntil == until && !connected) onAway(c); }, 15 * 60_000L + 1000); }
    }

    /** Telefon: adaptör kayboldu (araç kapandı / uzaklaşıldı) ya da 15 dk bağlanılamadı → otomatik denemeyi ve ön plan hizmetini bırak. */
    static void onAway(Context c) {
        if (c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE)) return;
        bootUntil = 0;
        if (carSession) return;
        autoReq = false;
        if (!connected) { ReaderService.stop(c); setKeepAlive(false); maybeRelease(); }
    }

    /** Telefon: araçtaki uygulamaya bağlanınca ekran kapalı olsa da sayfa çalışsın (eşitleme ve canlı veri). */
    static void onLink(Context c, boolean up) {
        linkHold = up;
        if (up) get(c);
        else {
            if (inst != null) inst.endGpsBackup.run();
            maybeRelease();
        }
    }

    // Bluetooth yedeği yeni izin istemez. İstekler kesilince dinleyiciyi bırak.
    private boolean gpsBackup;
    private final Runnable endGpsBackup = () -> {
        if (!gpsBackup) return;
        gpsBackup = false;
        if (!keepAlive) geo(false);
    };

    void requestGpsBackup(boolean enabled) {
        h.removeCallbacks(endGpsBackup);
        if (!enabled || !linkHold) { endGpsBackup.run(); return; }
        if (!gpsBackup && !keepAlive) geo(true);
        gpsBackup = true;
        h.postDelayed(endGpsBackup, 6000);
    }

    static void setKeepAlive(boolean on) {
        keepAlive = on;
        WebHost w = inst;
        if (w != null) w.h.post(() -> { w.h.removeCallbacks(w.tick); if (on) w.h.post(w.tick); w.geo(on || w.gpsBackup); });
        if (!on) maybeRelease();
    }

    /** Ekran, Android Auto ve bağlantı yoksa WebView'u kapat. */
    private static void maybeRelease() {
        WebHost w = inst;
        if (w == null) return;
        w.h.postDelayed(() -> {
            if (inst == w && w.act == null && !carSession && !keepAlive && !linkHold) w.destroy();
        }, 30_000);
    }

    // Ekran kilitliyken WebView konumu durur; bağlıyken konumu doğrudan Android'den alıp sayfaya veririz
    private android.location.LocationListener geoL;
    private void requestGeoPermission() {
        if (geoCb == null || MainActivity.asking) return;
        if (act != null) {
            act.requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, MainActivity.REQ_GEO);
        } else {
            geoCb.invoke(geoOrigin, false, false);
            geoCb = null;
        }
    }

    private void gpsState(String code) {
        web.evaluateJavascript("window.__gpsState='" + code + "'", null);
    }

    private void geo(boolean on) {
        android.location.LocationManager lm = (android.location.LocationManager) app.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) { if (on) gpsState("missing"); return; }
        if (geoL != null) { try { lm.removeUpdates(geoL); } catch (Exception ignored) { } geoL = null; }
        if (!on) { gpsState(""); return; }
        if (app.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            gpsState("permission");
            return;
        }
        geoL = loc -> {
            String js = "window.__ex30geo&&__ex30geo({t:" + loc.getTime() + ",lat:" + loc.getLatitude() + ",lon:" + loc.getLongitude()
                    + ",spd:" + (loc.hasSpeed() ? String.valueOf(loc.getSpeed()) : "null")
                    + ",hdg:" + (loc.hasBearing() ? String.valueOf(loc.getBearing()) : "null")
                    + ",acc:" + (loc.hasAccuracy() ? String.valueOf(loc.getAccuracy()) : "99")
                    + ",alt:" + (loc.hasAltitude() ? String.valueOf(loc.getAltitude()) : "null")
                    + ",vacc:" + (Build.VERSION.SDK_INT >= 26 && loc.hasVerticalAccuracy() ? String.valueOf(loc.getVerticalAccuracyMeters()) : "null") + "})";
            web.evaluateJavascript(js, null);
        };
        try {
            String provider = android.location.LocationManager.GPS_PROVIDER;
            if (!lm.getAllProviders().contains(provider)) { geoL = null; gpsState("missing"); return; }
            gpsState(lm.isProviderEnabled(provider) ? "waiting" : "disabled");
            lm.requestLocationUpdates(provider, 500, 0, geoL, Looper.getMainLooper());
        } catch (Exception e) { geoL = null; gpsState("error"); }
    }

    private final Runnable beat = new Runnable() { @Override public void run() {
        try { web.evaluateJavascript("window.ex30Beat&&ex30Beat()", null); } catch (Throwable ignored) { }
        h.postDelayed(this, 5000);
    } };

    private WebHost(Context app) {
        this.app = app;
        wrap = new MutableContextWrapper(app);
        web = new WebView(wrap);
        web.setBackgroundColor(0xFF0E1116);   // ilk çizimde ve taşınırken beyaz görünmesin
        if (Build.VERSION.SDK_INT >= 26) web.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false);
        web.setBackgroundColor(0xFF0E1116);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setGeolocationEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);

        ble = new BleBridge(app, web);
        web.addJavascriptInterface(ble, "AndroidBle");
        // Telefon ile orta ekran arasındaki Bluetooth köprüsü
        link = PhoneLink.get(app);
        web.addJavascriptInterface(link, "AndroidLink");
        link.attach(web);
        link.start();

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
                if (app.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                    callback.invoke(origin, true, false);
                } else if (act != null) {
                    geoCb = callback;
                    geoOrigin = origin;
                    requestGeoPermission();
                } else {
                    callback.invoke(origin, false, false);
                }
            }

            // Test modu: kayıt dosyası (CSV) seçme
            @Override
            public boolean onShowFileChooser(WebView v, android.webkit.ValueCallback<android.net.Uri[]> cb, FileChooserParams params) {
                if (act == null) { cb.onReceiveValue(null); return true; }
                if (fileCb != null) fileCb.onReceiveValue(null);
                fileCb = cb;
                android.content.Intent i = new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(android.content.Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                i.putExtra(android.content.Intent.EXTRA_MIME_TYPES, new String[]{"text/csv", "text/comma-separated-values", "text/plain", "application/octet-stream"});
                try { act.startActivityForResult(i, MainActivity.REQ_FILE); }
                catch (Exception e) { fileCb = null; cb.onReceiveValue(null); }
                return true;
            }
        });

        // https://ex30.app/<dosya> adresleri uygulamanın içindeki dosyalardan sunulur
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                if (!"ex30.app".equals(u.getHost())) return null;
                String path = u.getPath();
                String name = (path == null || path.equals("/") || path.isEmpty()) ? "ex30-reader.html" : path.substring(1);
                if (name.endsWith(".html")) {
                    String html = withPolyfill(readAsset(name));
                    return new WebResourceResponse("text/html", "UTF-8", new ByteArrayInputStream(html.getBytes(StandardCharsets.UTF_8)));
                }
                try {
                    String mime = name.endsWith(".js") ? "text/javascript" : name.endsWith(".css") ? "text/css" : "application/octet-stream";
                    return new WebResourceResponse(mime, "UTF-8", app.getAssets().open(name));
                } catch (Exception e) {
                    return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", null, new ByteArrayInputStream(new byte[0]));
                }
            }
        });
        // Orta ekranda araç verileri köprüsü baştan kurulur: sürüş ekranı ya da arka plan da aracın verilerini alır
        if (app.getPackageManager().hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE)) {
            try { carBridge = new CarBridge(app, web); web.addJavascriptInterface(carBridge, "AndroidCar"); } catch (Throwable ignored) { }
        }
        web.loadUrl("https://ex30.app/ex30-reader.html");
        // Arka plan nabzı: sayfa zamanlayıcıları dursa da (uygulama görünmezken) Telegram, kayıt, yolculuk/şarj bitişi işlesin
        h.postDelayed(beat, 5000);
    }

    /** Ayna (Android Auto / sürüş ekranı) için: ana sayfadaki panel durumunu JSON olarak al. */
    static void mirrorState(android.webkit.ValueCallback<String> cb) {
        WebHost w = inst;
        if (w == null) { cb.onReceiveValue(null); return; }
        w.web.evaluateJavascript("window.ex30MirrorState?ex30MirrorState():null", cb);
    }

    /** Araç ekranı bağlantı ekranı: OBD bağlantı durumu (JSON nesnesi). */
    static void connState(android.webkit.ValueCallback<String> cb) {
        WebHost w = inst;
        if (w == null) { cb.onReceiveValue(null); return; }
        w.h.post(() -> w.web.evaluateJavascript("window.ex30ConnState?ex30ConnState():null", cb));
    }

    /** Araç ekranı bağlantı ekranı: Bağlan / Kes / Durdur. */
    static void connToggle() {
        WebHost w = inst;
        if (w == null) return;
        w.h.post(() -> w.web.evaluateJavascript("window.ex30ConnToggle&&ex30ConnToggle()", null));
    }

    /** Ayna WebView'u için https://ex30.app/… adreslerini uygulama içinden sun (Bluetooth köprüsü olmadan). */
    static WebResourceResponse serveAsset(Context c, Uri u) {
        if (!"ex30.app".equals(u.getHost())) return null;
        String path = u.getPath();
        String name = (path == null || path.equals("/") || path.isEmpty()) ? "ex30-reader.html" : path.substring(1);
        try {
            String mime = name.endsWith(".html") ? "text/html" : name.endsWith(".js") ? "text/javascript" : name.endsWith(".css") ? "text/css" : "application/octet-stream";
            return new WebResourceResponse(mime, "UTF-8", c.getAssets().open(name));
        } catch (Exception e) {
            return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", null, new ByteArrayInputStream(new byte[0]));
        }
    }

    private android.webkit.ValueCallback<android.net.Uri[]> fileCb;
    void onFileResult(int resultCode, android.content.Intent data) {
        if (fileCb == null) return;
        android.net.Uri u = (resultCode == Activity.RESULT_OK && data != null) ? data.getData() : null;
        fileCb.onReceiveValue(u != null ? new android.net.Uri[]{u} : null);
        fileCb = null;
    }

    /** Telefon ekranı açıldı: WebView'u ekrana yerleştir. */
    void attach(Activity a, ViewGroup parent) {
        act = a; actParent = parent;
        ble.setActivity(a);
        if (carBridge != null) carBridge.setActivity(a);
        if (inCar) return;   // araç ekranı (EX30 Sürüş) görünürken sayfa orada kalır; çıkınca geri gelir
        wrap.setBaseContext(a);
        if (web.getParent() instanceof ViewGroup) ((ViewGroup) web.getParent()).removeView(web);
        parent.addView(web, new ViewGroup.LayoutParams(-1, -1));
    }

    // ---- Orta ekran EX30 Sürüş, canlı mod: aynı WebView araç ekranındaki sanal ekrana taşınır (ayna ve eşitleme gecikmesi yok) ----
    private ViewGroup actParent;
    private boolean inCar = false;
    boolean inCar() { return inCar; }
    void attachCar(android.app.Presentation pres, String page) {
        if (web.getParent() instanceof ViewGroup) ((ViewGroup) web.getParent()).removeView(web);
        wrap.setBaseContext(pres.getContext());
        android.widget.FrameLayout box = new android.widget.FrameLayout(pres.getContext());
        box.setBackgroundColor(0xFF0E1116);   // sayfa geçişlerinde beyaz parlama olmasın
        web.setBackgroundColor(0xFF0E1116);
        box.addView(web, new ViewGroup.LayoutParams(-1, -1));
        pres.setContentView(box);
        inCar = true;
        web.evaluateJavascript("window.ex30CarMode&&ex30CarMode(true," + org.json.JSONObject.quote(page == null ? "drive" : page) + ")", null);
    }
    void detachCar() {
        if (!inCar) return;
        inCar = false;
        if (web.getParent() instanceof ViewGroup) ((ViewGroup) web.getParent()).removeView(web);
        web.evaluateJavascript("window.ex30CarMode&&ex30CarMode(false)", null);
        if (act != null && actParent != null) { wrap.setBaseContext(act); actParent.addView(web, new ViewGroup.LayoutParams(-1, -1)); }
        else wrap.setBaseContext(app);
    }

    /** Ekran öne geldi: araç zaten sürüşteyse EX30 Sürüş'e devretmeyi kontrol et. */
    void onActivityResume() {
        if (keepAlive || gpsBackup) geo(true);
        if (carBridge != null) carBridge.checkUxNow();
    }

    /** Telefon ekranı kapandı: bağlantı ya da Android Auto sürüyorsa WebView yaşamaya devam eder. */
    void detach(Activity a) {
        if (act != a) return;
        if (!inCar && web.getParent() instanceof ViewGroup) ((ViewGroup) web.getParent()).removeView(web);
        act = null; actParent = null;
        ble.setActivity(null);
        if (carBridge != null) carBridge.setActivity(null);
        if (!inCar) wrap.setBaseContext(app);
        if (!keepAlive && !carSession && !inCar && !linkHold) destroy();
    }

    void onPermissionResult(int requestCode) {
        if ((keepAlive || gpsBackup) && (requestCode == MainActivity.REQ_FIRST || requestCode == MainActivity.REQ_GEO)) geo(true);
        if (requestCode == MainActivity.REQ_FIRST) {
            // İlk izin penceresi açıkken Android ikinci isteği iptal edebilir.
            requestGeoPermission();
            if (carBridge != null) carBridge.onPermissionResult();
            ble.onPermissionResult();
        } else if (requestCode == CarBridge.REQ_CAR) {
            if (carBridge != null) carBridge.onPermissionResult();
        } else if (requestCode == MainActivity.REQ_BLE) {
            ble.onPermissionResult();
        } else if (requestCode == MainActivity.REQ_GEO && geoCb != null) {
            boolean ok = app.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                    || app.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
            geoCb.invoke(geoOrigin, ok, false);
            geoCb = null;
        }
    }

    private void destroy() {
        if (inst == this) inst = null;
        h.removeCallbacksAndMessages(null);
        geo(false);
        ReaderService.stop(app);
        try { ble.shutdown(); } catch (Exception ignored) { }
        if (carBridge != null) try { carBridge.shutdown(); } catch (Exception ignored) { }
        if (link != null) link.detach(web);
        try { web.destroy(); } catch (Exception ignored) { }
    }

    boolean canGoBack() { return web.canGoBack(); }

    void goBack() { web.goBack(); }

    private String withPolyfill(String html) {
        String inject = "<script>" + readAsset("ble-polyfill.js") + "</script>";
        int i = html.indexOf("<head>");
        return i >= 0 ? html.substring(0, i + 6) + inject + html.substring(i + 6) : inject + html;
    }

    private String readAsset(String name) {
        try (InputStream in = app.getAssets().open(name)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "<html><body style='color:#fff;background:#000'>Dosya okunamadı: " + name + "</body></html>";
        }
    }
}
