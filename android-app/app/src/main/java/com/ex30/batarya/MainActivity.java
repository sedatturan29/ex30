package com.ex30.batarya;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.WindowManager;
import android.widget.FrameLayout;

/**
 * EX30 Reader telefon ekranı. Asıl iş WebHost'taki tek WebView'da döner (HTML uygulaması +
 * Bluetooth köprüsü); bu ekran onu gösterir. Ekran kapansa da bağlantı sürüyorsa okuma devam eder.
 */
public class MainActivity extends Activity {

    static final int REQ_BLE = 10;
    static final int REQ_GEO = 11;
    static final int REQ_FILE = 12;
    static final int REQ_LINK = 14;

    private WebHost host;
    private volatile boolean foreground;
    private volatile long lastResumeMs;
    private boolean switchingDrive;
    /** Surus basladigi icin EX30 Surus ekranina kendiliginden mi gecildi (durunca tam uygulamaya donmek icin) */
    static volatile boolean autoDrive = false;

    /** ReaderService'ten: bağlantı açık/kapalı. */
    static void setKeepAlive(boolean on) { WebHost.setKeepAlive(on); }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(0xFF0E1116);
        getWindow().setNavigationBarColor(0xFF0E1116);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0E1116);
        setContentView(root);
        // Sistem çubuklarının altında kalmamak için kenar boşlukları
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets i = insets.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout() | android.view.WindowInsets.Type.ime());
                v.setPadding(i.left, i.top, i.right, i.bottom);
            } else {
                v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(), insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            }
            return insets;
        });

        host = WebHost.get(this);
        host.attach(this, root);
        // Telefon–orta ekran köprüsü için Bluetooth izni (OBD için de gerekiyor)
        if (android.os.Build.VERSION.SDK_INT >= 31 && checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{android.Manifest.permission.BLUETOOTH_CONNECT}, REQ_LINK);
    }

    @Override
    public void onBackPressed() {
        if (host != null && host.canGoBack()) host.goBack();
        else super.onBackPressed();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (host != null) host.onPermissionResult(requestCode);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, android.content.Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == AutoStart.REQ_ASSOC) AutoStart.onActivityResult(this, resultCode, data);
        if (requestCode == REQ_FILE && host != null) host.onFileResult(resultCode, data);
    }

    @Override
    protected void onStart() {
        super.onStart();
        foreground = true;
        switchingDrive = false;
    }

    @Override
    protected void onResume() {
        super.onResume();
        foreground = true;
        lastResumeMs = SystemClock.elapsedRealtime();
        if (host != null) host.onActivityResume();
    }

    @Override
    protected void onPause() {
        lastResumeMs = SystemClock.elapsedRealtime();
        super.onPause();
    }

    @Override
    protected void onStop() {
        foreground = false;
        super.onStop();
    }

    /**
     * Orta ekranda (AAOS) EX30 Reader öndeyken araç harekete geçer / sürüş vitesine alınırsa
     * sürüşte açık kalabilen EX30 Sürüş (CarAppActivity) ekranına kendiliğinden geçer.
     */
    void openDriveScreen() {
        runOnUiThread(() -> {
            if (switchingDrive || isFinishing() || isDestroyed()) return;
            if (!foreground && SystemClock.elapsedRealtime() - lastResumeMs > 2500) return;
            if (!getPackageManager().hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE)) return;
            Intent i = new Intent();
            i.setClassName(getPackageName(), "androidx.car.app.activity.CarAppActivity");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            if (i.resolveActivity(getPackageManager()) == null) return;
            switchingDrive = true;
            try {
                autoDrive = true;
                startActivity(i);
                WebHost.onCarStart(this);
                finish();
            } catch (Throwable t) {
                switchingDrive = false;
                autoDrive = false;   // geçiş olmadı: durunca geri dönüş tetiklenmesin
                android.util.Log.w("EX30Main", "EX30 Sürüş açılamadı", t);
            }
        });
    }

    @Override
    protected void onDestroy() {
        if (host != null) host.detach(this);
        host = null;
        super.onDestroy();
    }
}
