package com.ex30.batarya;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

/**
 * OBD bağlıyken çalışan ön plan hizmeti. Başka uygulamaya geçildiğinde ya da ekran
 * kapandığında Android'in uygulamayı dondurmasını/kapatmasını önler (bildirimde görünür).
 */
public class ReaderService extends Service {

    private static final String CH = "ex30_reader";
    static volatile boolean running;
    private PowerManager.WakeLock wl;

    static void start(Context c) {
        Intent i = new Intent(c, ReaderService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
        } catch (Exception ignored) { }
    }

    static void stop(Context c) {
        try { c.stopService(new Intent(c, ReaderService.class)); } catch (Exception ignored) { }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        running = true; WakeReceiver.schedule(this);
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26 && nm != null) {
            nm.createNotificationChannel(new NotificationChannel(CH, "Veri okuma", NotificationManager.IMPORTANCE_LOW));
        }
        Intent open = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this);
        Notification n = b.setContentTitle("EX30 Reader")
                .setContentText("Araç verileri okunuyor ve kaydediliyor")
                .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                int type = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE;
                if (checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)
                    type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION;
                startForeground(1, n, type);
            } else {
                startForeground(1, n);
            }
        } catch (Exception e) {
            // Arka planda başlarken (açılış, alarm, adaptör göründü) Android 14+ "konum" türünü arka plan konum izni olmadan
            // reddediyor; eskiden burada tür vermeden yeniden denenip yine reddediliyor ve hizmet sessizce kapanıyordu
            // (10.12: araç açılınca kayıt başlamıyordu). Yalnız "bağlı cihaz" türüyle başla; uygulama öne gelince konum eklenir.
            try {
                if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
                else startForeground(1, n);
                WebHost.startNote(this, "hizmet konumsuz başladı (" + e.getClass().getSimpleName() + ")");
            } catch (Exception e2) {
                WebHost.startNote(this, "hizmet başlatılamadı: " + e2.getClass().getSimpleName() + " " + e2.getMessage());
                stopSelf(); return START_NOT_STICKY;
            }
        }
        if (wl == null) {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ex30:reader");
            wl.setReferenceCounted(false);
            wl.acquire(12 * 60 * 60 * 1000L);
        }
        MainActivity.setKeepAlive(true);
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        MainActivity.setKeepAlive(false);
        running = false; WakeReceiver.schedule(this);   // bir sonraki uyanışta yeniden başlasın
        try { getSystemService(NotificationManager.class).cancel(2); } catch (Exception ignored) { }   // süren sürüş bildirimi de kalksın
        if (wl != null && wl.isHeld()) wl.release();
        wl = null;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
