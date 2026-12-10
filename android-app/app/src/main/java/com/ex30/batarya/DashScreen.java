package com.ex30.batarya;

import android.app.Presentation;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.os.Handler;
import android.os.Looper;
import android.view.Surface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.annotation.NonNull;
import androidx.car.app.AppManager;
import androidx.car.app.CarContext;
import androidx.car.app.Screen;
import androidx.car.app.SurfaceCallback;
import androidx.car.app.SurfaceContainer;
import androidx.car.app.model.Action;
import androidx.car.app.model.ActionStrip;
import androidx.car.app.model.CarIcon;
import androidx.core.graphics.drawable.IconCompat;
import androidx.car.app.model.ItemList;
import androidx.car.app.model.ListTemplate;
import androidx.car.app.model.Row;
import androidx.car.app.model.Template;
import androidx.car.app.navigation.model.NavigationTemplate;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleEventObserver;

/**
 * Android Auto ve orta ekran sürüş ekranı: telefondaki Panel'in AYNISI.
 * Navigasyon uygulamalarına verilen çizim yüzeyine bir sanal ekran bağlanır; üzerinde ayna modunda
 * (https://ex30.app/ex30-reader.html#mirror) açılan bir WebView, ana uygulamadaki panelin durumunu
 * yarım saniyede bir alıp aynı görünümü çizer. Kaydırma hareketleri sayfayı kaydırır.
 */
public class DashScreen extends Screen {

    private final Handler h = new Handler(Looper.getMainLooper());
    private VirtualDisplay vd;
    private Presentation pres;
    private WebView mirror;
    private String page = "drive";
    private int sw, sh, sdpi;
    private Rect visible;   // medya kartı ve düğmeler dışında kalan alan

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            final WebView m = mirror;
            if (m != null && !live) WebHost.mirrorState(v -> {
                if (v != null && !"null".equals(v) && mirror == m) m.evaluateJavascript("window.ex30MirrorApply&&ex30MirrorApply(" + v + ")", null);
            });
            if (++n % 4 == 0) WebHost.connState(v -> {
                Boolean on = ConnScreen.parse(v) == null ? null : ConnScreen.parse(v).optBoolean("on");
                if (on != null && !on.equals(connOn)) { connOn = on; invalidate(); }
            });
            h.postDelayed(this, 500);
        }
    };
    private int n;
    private float lastX, lastY;   // son dokunuş (kaydırma o noktadaki alana uygulanır)
    static volatile DashScreen cur;   // sayfadaki yazı alanı için klavye ekranı açabilmek
    private boolean ownPush;      // kendi menü/bağlantı ekranımız açıldı: sayfayı ayırma (beyaz parlama olmasın)

    /** Sentetik dokunuş: sanal ekrandaki WebView'a (yüzey pikseli = sanal ekran pikseli). */
    private static void tap(WebView w, float x, float y) {
        int[] o = new int[2]; w.getLocationOnScreen(o);
        float lx = x - o[0], ly = y - o[1];
        long t = android.os.SystemClock.uptimeMillis();
        android.view.MotionEvent d = android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, lx, ly, 0);
        android.view.MotionEvent u = android.view.MotionEvent.obtain(t, t + 60, android.view.MotionEvent.ACTION_UP, lx, ly, 0);
        d.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN); u.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
        w.dispatchTouchEvent(d); w.dispatchTouchEvent(u); d.recycle(); u.recycle();
    }
    void pushOwn(Screen s) { ownPush = true; getScreenManager().push(s); }
    private float gx, gy; private long gT; private boolean gSwiped;   // kaydırma hareketi
    private Boolean connOn;   // OBD bağlı mı (düğme rengi)

    private final SurfaceCallback cb = new SurfaceCallback() {
        @Override public void onSurfaceAvailable(@NonNull SurfaceContainer c) { h.post(() -> attach(c)); }
        @Override public void onSurfaceDestroyed(@NonNull SurfaceContainer c) { h.post(DashScreen.this::detach); }
        @Override public void onVisibleAreaChanged(@NonNull Rect r) { h.post(() -> { visible = new Rect(r); applyInset(); }); }
        @Override public void onStableAreaChanged(@NonNull Rect r) { }
        // Ekrana dokununca (sistem menü düğmelerini gösterirken) bağlantı ışıkları da belirsin
        // Canlı modda dokunuş sayfaya iletilir: düğmeler, sekmeler, ayarlar çalışır (tam uygulama da bu ekranda)
        @Override public void onClick(float x, float y) {
            h.post(() -> {
                if (mirror == null) return;
                lastX = x; lastY = y;
                // Dokunuş sayfada JS ile tıklamaya çevrilir (sanal ekrana yapay dokunma olayı güvenilir değil)
                if (live) mirror.evaluateJavascript("window.ex30CarTap&&ex30CarTap(" + Math.round(x) + "," + Math.round(y) + ")", null);
                mirror.evaluateJavascript("window.ex30ShowLeds&&ex30ShowLeds()", null);
            });
        }
        // Kaydırma: ekranın her yerinde. Yatay sürükleme genişliğin %15'ini geçince (hızlı fırlatma beklenmeden) sayfa değişir;
        // dikey sürükleme sayfayı kaydırır. Bir harekette tek sayfa geçişi (350 ms ara yeni hareket sayılır).
        @Override public void onScroll(float dx, float dy) {
            long now = android.os.SystemClock.uptimeMillis();
            if (now - gT > 350) { gx = 0; gy = 0; gSwiped = false; }
            gT = now; gx += dx; gy += dy;
            if (!gSwiped && !"full".equals(page) && Math.abs(gx) > Math.max(60, sw * 0.15f) && Math.abs(gx) > 1.5f * Math.abs(gy)) {
                gSwiped = true; final int dir = gx > 0 ? 1 : -1; h.post(() -> swipePage(dir)); return; }
            if (gSwiped || Math.abs(gx) > 1.5f * Math.abs(gy)) return;   // yatay hareket: sayfayı dikey kaydırma
            // Dikey: son dokunulan yerdeki kaydırılabilir alan (ayar penceresi, liste) ya da sayfa kayar
            h.post(() -> { if (mirror != null) mirror.evaluateJavascript("window.ex30CarScroll?ex30CarScroll(" + Math.round(dy) + "," + Math.round(lastX) + "," + Math.round(lastY) + "):window.scrollBy(0," + Math.round(dy) + ");window.ex30ShowLeds&&ex30ShowLeds()", null); });
        }
        @Override public void onFling(float vx, float vy) {
            if (gSwiped) return;
            // Belirgin yatay kaydırma: ekranlar arasında geç (sola kaydır → sonraki, sağa kaydır → önceki)
            if (!"full".equals(page) && Math.abs(vx) > 800 && Math.abs(vx) > 1.5f * Math.abs(vy)) { gSwiped = true; h.post(() -> swipePage(vx < 0 ? 1 : -1)); return; }
            h.post(() -> { if (mirror != null) mirror.evaluateJavascript("window.ex30CarScroll?ex30CarScroll(" + Math.round(-vy / 4) + "," + Math.round(lastX) + "," + Math.round(lastY) + ",1):window.scrollBy({top:" + Math.round(-vy / 4) + ",behavior:'smooth'})", null); });
        }
    };

    public DashScreen(@NonNull CarContext ctx) {
        super(ctx);
        try { ctx.getCarService(AppManager.class).setSurfaceCallback(cb); } catch (Throwable ignored) { }
        cur = this;
        WebHost.startNote(ctx.getApplicationContext(), "EX30 Sürüş açıldı");
        if (ReaderService.running) ReaderService.start(ctx.getApplicationContext());   // konum türünü ekle (ekran görünürken izinli)
        // Orta ekran: uygulamanın sayfası (WebView) yüzey gelmeden hazır olsun — yoksa canlı mod yerine ayna açılır
        if (ctx.getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_AUTOMOTIVE)) { WebHost.get(ctx); WakeReceiver.schedule(ctx.getApplicationContext()); }
        getLifecycle().addObserver((LifecycleEventObserver) (s, e) -> {
            if (e == Lifecycle.Event.ON_START) { h.removeCallbacks(tick); h.post(tick); WebHost.carPage(page); ownPush = false;
                WebHost w = WebHost.peek();
                if (live && pres != null && w != null && !w.inCar()) { w.attachCar(pres, "follow".equals(page) ? "drive" : page); mirror = w.web; h.postDelayed(this::applyInset, 300); } }
            else if (e == Lifecycle.Event.ON_STOP) { h.removeCallbacks(tick); WebHost.carPage(null);
                // Kendi menümüz açılırken sayfa yerinde kalır: geri dönünce yeniden kurulmaz, ekran parlamaz
                if (live && !ownPush) { WebHost w = WebHost.peek(); if (w != null) w.detachCar(); } }
            else if (e == Lifecycle.Event.ON_DESTROY) detach();
        });
    }

    private void attach(SurfaceContainer c) {
        detach();
        Surface s = c.getSurface();
        if (s == null || c.getWidth() <= 0) return;
        try {
            Context ctx = getCarContext();
            DisplayManager dm = (DisplayManager) ctx.getSystemService(Context.DISPLAY_SERVICE);
            vd = dm.createVirtualDisplay("ex30-dash", c.getWidth(), c.getHeight(), c.getDpi(), s,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY);
            pres = new Presentation(ctx, vd.getDisplay());
            try { pres.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xFF0E1116)); } catch (Throwable ignored) { }
            sw = c.getWidth(); sh = c.getHeight(); sdpi = c.getDpi();
            // Orta ekran (AAOS): uygulamanın kendi sayfası buraya taşınır — canlı, ayna değil
            WebHost host = WebHost.peek();
            if (ctx.getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_AUTOMOTIVE) && host != null) {
                live = true; mirror = host.web;
                host.attachCar(pres, "follow".equals(page) ? "drive" : page);
                pres.show();
                h.postDelayed(this::applyInset, 300);
                return;
            }
            live = false;
            mirror = new WebView(pres.getContext());
            mirror.setBackgroundColor(0xFF0E1116);
            WebSettings ws = mirror.getSettings();
            ws.setJavaScriptEnabled(true);
            ws.setDomStorageEnabled(true);
            sw = c.getWidth(); sh = c.getHeight(); sdpi = c.getDpi();
            mirror.setWebViewClient(new WebViewClient() {
                @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                    return WebHost.serveAsset(v.getContext(), r.getUrl());
                }
                @Override public void onPageFinished(WebView v, String url) { applyInset(); applyFollow(); }
            });
            pres.setContentView(mirror);
            pres.show();
            mirror.loadUrl("https://ex30.app/ex30-reader.html#mirror-" + ("follow".equals(page) ? "drive" : page));
        } catch (Throwable e) {
            detach();
            drawError(c, "Ekran açılamadı: " + e.getMessage());
        }
    }

    private boolean live = false;   // canlı mod: mirror = uygulamanın kendi WebView'u (yok edilmez)
    private void detach() {
        // Kendi menümüz açıkken yüzey yeniden kurulsa da sayfa araç düzeninde kalır (tam düzene dönüp geri gelmesi parlama yapıyordu)
        if (live) { WebHost w = WebHost.peek(); if (w != null && !ownPush) w.detachCar(); mirror = null; }
        try { if (pres != null) pres.dismiss(); } catch (Throwable ignored) { }
        try { if (mirror != null && !live) mirror.destroy(); } catch (Throwable ignored) { }
        try { if (vd != null) vd.release(); } catch (Throwable ignored) { }
        pres = null; mirror = null; vd = null;
    }

    private static final String[] ORDER = {"drive", "perf", "alper", "charge", "bat", "trip"};
    private void swipePage(int dir) {
        int i = 0;
        for (int k = 0; k < ORDER.length; k++) if (ORDER[k].equals(page)) i = k;
        if ("follow".equals(page)) i = 0;
        show(ORDER[(i + dir + ORDER.length) % ORDER.length]);
    }

    void show(String p) {
        page = p;
        WebHost.carPage(p);
        if (mirror == null) return;
        applyFollow();
        if ("full".equals(p)) mirror.evaluateJavascript("window.ex30CarFull&&ex30CarFull(true)", null);
        else if (!"follow".equals(p)) mirror.evaluateJavascript("window.ex30CarFull&&ex30CarFull(false);goTab('" + p + "');window.scrollTo(0,0)", null);
    }

    /** "Telefondaki ekran": ayna, telefonda açık sekmeyi izler. */
    private void applyFollow() {
        if (mirror != null) mirror.evaluateJavascript("window.ex30MirrorFollow&&ex30MirrorFollow(" + "follow".equals(page) + ")", null);
    }

    /** Görünür alanı CSS piksel olarak sayfaya ver: içerik medya kartının altında kalmasın. */
    private void applyInset() {
        if (mirror == null || visible == null || sw <= 0) return;
        float k = sdpi > 0 ? sdpi / 160f : 1f;
        int l = Math.max(0, Math.round(visible.left / k)), t = 0;   // üstteki menü düğmesi içeriğin üzerinde yüzer
        int r = Math.max(0, Math.round((sw - visible.right) / k)), b = Math.max(0, Math.round((sh - visible.bottom) / k));
        mirror.evaluateJavascript("window.ex30Inset&&ex30Inset(" + l + "," + t + "," + r + "," + b + ")", null);
    }

    private static void drawError(SurfaceContainer c, String msg) {
        try {
            Surface s = c.getSurface(); Canvas cv = s.lockCanvas(null);
            cv.drawColor(0xFF0E1116);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(0xFFE8ECF2); p.setTextSize(28);
            cv.drawText(msg, 40, 80, p);
            s.unlockCanvasAndPost(cv);
        } catch (Throwable ignored) { }
    }

    @NonNull
    @Override
    public Template onGetTemplate() {
        // Ekranı kaplamasın diye tek, küçük menü düğmesi; sayfalar listeden seçilir
        Action menu = new Action.Builder()
                .setIcon(new CarIcon.Builder(IconCompat.createWithResource(getCarContext(), R.drawable.ic_ex30_menu)).build())
                .setOnClickListener(() -> pushOwn(new MoreScreen(getCarContext(), this))).build();
        CarIcon.Builder ib = new CarIcon.Builder(IconCompat.createWithResource(getCarContext(), R.drawable.ic_ex30_obd));
        if (Boolean.TRUE.equals(connOn)) ib.setTint(androidx.car.app.model.CarColor.GREEN);
        else if (Boolean.FALSE.equals(connOn)) ib.setTint(androidx.car.app.model.CarColor.RED);
        Action obd = new Action.Builder().setIcon(ib.build())
                .setOnClickListener(() -> pushOwn(new ConnScreen(getCarContext()))).build();
        return new NavigationTemplate.Builder()
                .setActionStrip(new ActionStrip.Builder().addAction(obd).addAction(menu).build())
                .build();
    }

    /** OBD bağlantı ekranı: durum ve Bağlan / Kes düğmesi. */
    static final class ConnScreen extends Screen {
        private final Handler h = new Handler(Looper.getMainLooper());
        private org.json.JSONObject st;
        private String last = "";
        private final Runnable poll = new Runnable() {
            @Override public void run() {
                WebHost.connState(v -> {
                    String k = v == null ? "" : v;
                    if (!k.equals(last)) { last = k; st = parse(v); invalidate(); }
                });
                h.postDelayed(this, 1000);
            }
        };

        ConnScreen(@NonNull CarContext c) {
            super(c);
            getLifecycle().addObserver((LifecycleEventObserver) (s, e) -> {
                if (e == Lifecycle.Event.ON_START) { h.removeCallbacks(poll); h.post(poll); }
                else if (e == Lifecycle.Event.ON_STOP) h.removeCallbacks(poll);
            });
        }

        static org.json.JSONObject parse(String v) {
            if (v == null || "null".equals(v) || v.isEmpty()) return null;
            try { return new org.json.JSONObject(v); } catch (Throwable e) { return null; }
        }

        private static String cut(String s) { return s.length() > 120 ? s.substring(0, 117) + "…" : s; }

        @NonNull
        @Override
        public Template onGetTemplate() {
            androidx.car.app.model.Pane.Builder pb = new androidx.car.app.model.Pane.Builder();
            if (st == null) {
                pb.setLoading(true);
            } else {
                boolean on = st.optBoolean("on");
                String pill = st.optString("pill", ""), dev = st.optString("dev", ""), msg = st.optString("st", ""), lg = st.optString("log", "");
                pb.addRow(new Row.Builder().setTitle(on ? "OBD bağlı" : st.optBoolean("busy") ? "Bağlanıyor…" : st.optBoolean("hold") ? "OBD durduruldu" : "OBD bağlı değil")
                        .addText(cut(pill.isEmpty() ? "–" : pill)).build());
                pb.addRow(new Row.Builder().setTitle("Adaptör").addText(dev.isEmpty() ? "Kayıtlı adaptör yok" : dev).build());
                String leds = st.optString("leds", "");
                if (!leds.isEmpty()) pb.addRow(new Row.Builder().setTitle("Diğer bağlantılar").addText(cut(leds)).build());   // 📱 telefon, 📶 Bluetooth, 🚗 araç verisi, ⏺ kayıt
                String note = !msg.isEmpty() && !on ? msg : lg;
                if (!note.isEmpty()) pb.addRow(new Row.Builder().setTitle(!msg.isEmpty() && !on ? "Durum" : "Son olay").addText(cut(note)).build());
                String btn = st.optString("btn", "Bağlan");
                pb.addAction(new Action.Builder().setTitle(btn)
                        .setBackgroundColor("Bağlan".equals(btn) ? androidx.car.app.model.CarColor.GREEN : androidx.car.app.model.CarColor.RED)
                        .setOnClickListener(() -> {
                            // "Kes" yanlışlıkla basılınca kayıt biter: önce onay sorulur
                            if ("Kes".equals(btn)) { getScreenManager().push(new AskScreen(getCarContext(), "OBD bağlantısı kesilsin mi? Bu sürüşte otomatik bağlanma da durur; kayıt biter.", "Kes", () -> { WebHost.connToggle(); last = ""; })); return; }
                            WebHost.connToggle(); last = ""; }).build());
            }
            return new androidx.car.app.model.PaneTemplate.Builder(pb.build())
                    .setTitle("OBD bağlantısı").setHeaderAction(Action.BACK).build();
        }
    }

    /** Sürüş yüzeyinde klavye açılamıyor (sanal ekran): sayfadaki yazı alanına dokununca Volvo'nun kendi klavyeli giriş ekranı açılır.
     *  Klavye Volvo kuralı gereği yalnızca araç dururken kullanılabilir. */
    static void carInput(String label, String value, boolean secret) {
        final DashScreen d = cur; if (d == null) return;
        d.h.post(() -> { try { d.pushOwn(new InputScreen(d.getCarContext(), label, value, secret)); } catch (Throwable t) { WebHost.jsLog("Klavye ekranı açılamadı: " + t); } });
    }
    static final class InputScreen extends Screen {
        private final String label, value; private final boolean secret;
        InputScreen(@NonNull CarContext c, String label, String value, boolean secret) { super(c); this.label = label; this.value = value; this.secret = secret; }
        @NonNull
        @Override
        public Template onGetTemplate() {
            androidx.car.app.model.signin.InputSignInMethod.Builder ib = new androidx.car.app.model.signin.InputSignInMethod.Builder(new androidx.car.app.model.InputCallback() {
                @Override public void onInputSubmitted(@NonNull String text) {
                    WebHost w = WebHost.peek();
                    if (w != null) w.evalJs("window.ex30CarInputDone&&ex30CarInputDone(" + org.json.JSONObject.quote(text) + ")");
                    getScreenManager().pop();
                }
            }).setHint(label == null || label.isEmpty() ? "Yazın" : label).setShowKeyboardByDefault(true)
              .setInputType(secret ? androidx.car.app.model.signin.InputSignInMethod.INPUT_TYPE_PASSWORD : androidx.car.app.model.signin.InputSignInMethod.INPUT_TYPE_DEFAULT);
            if (value != null && !value.isEmpty()) ib.setDefaultValue(value);
            return new androidx.car.app.model.signin.SignInTemplate.Builder(ib.build())
                    .setTitle(label == null || label.isEmpty() ? "Giriş" : label).setHeaderAction(Action.BACK)
                    .setInstructions("Yazıp klavyedeki onay tuşuna basın. Klavye yalnızca araç dururken açılır.").build();
        }
    }

    /** Eksik izin varsa ilk açılışta gösterilir: tek düğmeyle hepsi istenir. */
    static java.util.List<String> missingPerms(Context c) {
        java.util.List<String> need = new java.util.ArrayList<>();
        if (android.os.Build.VERSION.SDK_INT >= 31) { need.add(android.Manifest.permission.BLUETOOTH_SCAN); need.add(android.Manifest.permission.BLUETOOTH_CONNECT); }
        if (android.os.Build.VERSION.SDK_INT >= 33) need.add(android.Manifest.permission.POST_NOTIFICATIONS);
        java.util.Collections.addAll(need, CarBridge.RUNTIME_PERMS);
        java.util.List<String> miss = new java.util.ArrayList<>();
        for (String q : need) if (c.checkSelfPermission(q) != android.content.pm.PackageManager.PERMISSION_GRANTED) miss.add(q);
        return miss;
    }
    /** İlk açılış ekranı yalnız olmazsa olmazlar için: Bluetooth ve bildirim. (Araç izinlerinden biri hiç verilemiyorsa
     *  ekran her açılışta çıkıyordu.) Volvo bu ekrandan izin penceresi açtırmayınca günde bir kezden fazla gösterilmez. */
    static boolean needPermScreen(Context c) {
        java.util.List<String> m = missingPerms(c); boolean ess = false;
        for (String q : m) if (q.contains("BLUETOOTH") || q.contains("NOTIFICATIONS")) { ess = true; break; }
        long t = c.getSharedPreferences("ex30", Context.MODE_PRIVATE).getLong("permScreenT", 0);
        return ess && System.currentTimeMillis() - t > 86400000L;
    }
    static final class PermScreen extends Screen {
        private boolean asked;
        private String note = "OBD adaptörüne bağlanmak (Bluetooth), kayıt bildirimi ve aracın hız, enerji, lastik, kilometre bilgilerini okumak için izin gerekli.";
        PermScreen(@NonNull CarContext c) { super(c); }
        @NonNull
        @Override
        public Template onGetTemplate() {
            androidx.car.app.model.MessageTemplate.Builder mb = new androidx.car.app.model.MessageTemplate.Builder(note).setTitle("EX30 Reader izinleri").setHeaderAction(Action.BACK);
            if (asked) return mb.addAction(new Action.Builder().setTitle("Tamam").setOnClickListener(() -> getScreenManager().pop()).build()).build();
            return mb
                    .addAction(new Action.Builder().setTitle("İzin ver").setBackgroundColor(androidx.car.app.model.CarColor.GREEN).setOnClickListener(() -> {
                        try {
                            getCarContext().requestPermissions(missingPerms(getCarContext()), (ok, no) -> {
                                WebHost.jsLog("İzinler: verilen " + ok.size() + ", reddedilen " + no.size() + (no.isEmpty() ? "" : " " + no));
                                if (missingPerms(getCarContext()).isEmpty()) { getScreenManager().pop(); WebHost.onCarStart(getCarContext()); }
                                else { note = "Bazı izinler verilmedi: " + no.size() + " adet. Tekrar deneyin ya da Ayarlar > Uygulamalar > EX30 Reader > İzinler."; invalidate(); }
                            });
                        } catch (Throwable t) {
                            // Volvo, araç ekranından izin penceresi açtırmıyor (SecurityException, 10.12). Tam uygulamaya yönlendir, tekrar deneme.
                            getCarContext().getSharedPreferences("ex30", Context.MODE_PRIVATE).edit().putLong("permScreenT", System.currentTimeMillis()).apply();
                            WebHost.jsLog("İzin penceresi bu ekrandan açılamadı: " + t.getClass().getSimpleName());
                            note = "Volvo izin penceresini bu ekrandan açtırmıyor. Araç P'deyken uygulama listesinden EX30 Reader'ı açın; izinler orada sorulur (Ayarlar > İzinler'den de verilebilir).";
                            asked = true; invalidate();
                        }
                    }).build())
                    .addAction(new Action.Builder().setTitle("Sonra").setOnClickListener(() -> getScreenManager().pop()).build())
                    .build();
        }
    }

    /** Onay ekranı: geri alınması zor işlemler için (Vazgeç / onay). */
    static final class AskScreen extends Screen {
        private final String msg, ok; private final Runnable run;
        AskScreen(@NonNull CarContext c, String msg, String ok, Runnable run) { super(c); this.msg = msg; this.ok = ok; this.run = run; }
        @NonNull
        @Override
        public Template onGetTemplate() {
            return new androidx.car.app.model.MessageTemplate.Builder(msg).setTitle("Emin misin?").setHeaderAction(Action.BACK)
                    .addAction(new Action.Builder().setTitle("Vazgeç").setOnClickListener(() -> getScreenManager().pop()).build())
                    .addAction(new Action.Builder().setTitle(ok).setBackgroundColor(androidx.car.app.model.CarColor.RED)
                            .setOnClickListener(() -> { getScreenManager().pop(); run.run(); }).build())
                    .build();
        }
    }

    /** Dört düğmeye sığmayan ekranlar: listeden seçilir, sonra aynaya dönülür. */
    static final class MoreScreen extends Screen {
        private final DashScreen dash;
        MoreScreen(@NonNull CarContext c, DashScreen d) { super(c); dash = d; }

        private Row row(String title, String sub, String p) {
            return new Row.Builder().setTitle(title).addText(sub).setOnClickListener(() -> { dash.show(p); getScreenManager().pop(); }).build();
        }

        @NonNull
        @Override
        public Template onGetTemplate() {
            // Araç sürerken liste en fazla 6 satır alabilir: sıra önem sırası, fazlası kesilir
            int lim = 6;
            try {
                lim = getCarContext().getCarService(androidx.car.app.constraints.ConstraintManager.class)
                        .getContentLimit(androidx.car.app.constraints.ConstraintManager.CONTENT_LIMIT_TYPE_LIST);
            } catch (Throwable ignored) { }
            Row[] rows = {
                row("Sürüş", "Güç, yolculuk, ekonomi çizgisi, sıcaklıklar", "drive"),
                row("Bağlantı", "OBD, Telegram, bağlantı adımları", "conn"),
                row("Performans", "Hız, kW, pedallar, G-metre", "perf"),
                row("Alper", "Aracın kendi verileri, tüm değerler", "alper"),
                row("Şarj", "Şarj gücü, şarj yüzdesi ve şarj eğrisi", "charge"),
                row("Batarya", "Sağlık, hücre dengesi, modül sıcaklıkları", "bat"),
                row("Yolculuklar", "Otomatik yolculuklar ve tüketim", "trip"),
                row("Telefondaki ekran", "Telefonda hangi sekme açıksa onu gösterir", "follow")
            };
            ItemList.Builder lb = new ItemList.Builder();
            // Orta ekran: tam uygulama bu ekranın içinde açılır (dokunuşlar sayfaya iletilir); araç 2 km/s'yi geçince Sürüş'e döner
            if (getCarContext().getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_AUTOMOTIVE)) {
                lb.addItem(row("Tam uygulama", "Tüm sekmeler ve ayarlar (araç dururken)", "full"));
                lim--;
            }
            for (int i = 0; i < rows.length && i < Math.max(1, lim); i++) lb.addItem(rows[i]);
            ItemList list = lb.build();
            return new ListTemplate.Builder().setTitle("EX30 ekranları").setHeaderAction(Action.BACK).setSingleList(list).build();
        }
    }
}
