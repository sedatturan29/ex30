package com.ex30.batarya;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

/**
 * Orta ekran: araç açılınca uygulamaya basmadan başlamak için.
 * Volvo orta ekranı araç kapanınca tamamen kapanmayıp uykuya geçiyor; uykudan dönüşte açılış (BOOT_COMPLETED)
 * yayını gelmiyor. Bu yüzden uyandırmayan (RTC) kesin bir alarm 3 dakikada bir kurulur: ekran uyurken çalmaz,
 * pil harcamaz; ekran uyanınca gecikmiş alarm hemen çalar ve okuma hizmeti başlar. Kesin alarm, arka planda
 * ön plan hizmeti başlatmaya izin verilen durumlardan biridir.
 */
public class WakeReceiver extends BroadcastReceiver {
    static final long EVERY = 3 * 60_000L;

    static boolean car(Context c) { return c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE); }

    /** Kesin alarm izni (Android 13+ kullanıcı verir; 12'de varsayılan açık). */
    static boolean exactOk(Context c) {
        if (Build.VERSION.SDK_INT < 31) return true;
        AlarmManager am = c.getSystemService(AlarmManager.class);
        return am != null && am.canScheduleExactAlarms();
    }

    static void schedule(Context c) {
        if (!car(c)) return;
        try {
            AlarmManager am = c.getSystemService(AlarmManager.class);
            if (am == null) return;
            Intent i = new Intent(c, WakeReceiver.class).setAction("com.ex30.batarya.WAKE");
            PendingIntent pi = PendingIntent.getBroadcast(c, 7, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            long at = System.currentTimeMillis() + EVERY;
            if (exactOk(c)) am.setExact(AlarmManager.RTC, at, pi);   // RTC: uyandırmaz, uyanınca çalar
            else am.set(AlarmManager.RTC, at, pi);                     // izin yoksa yaklaşık (hizmeti başlatamayabilir)
        } catch (Throwable ignored) { }
    }

    @Override
    public void onReceive(Context c, Intent i) {
        if (!car(c)) return;
        Context a = c.getApplicationContext();
        if (!ReaderService.running) WebHost.startNote(a, "alarm" + (exactOk(a) ? "" : " (kesin alarm izni yok)"));
        try { if (!ReaderService.running) WebHost.onBoot(a); } catch (Throwable ignored) { }
        schedule(a);
    }
}
