package com.ex30.batarya;

import android.companion.AssociationInfo;
import android.companion.CompanionDeviceService;
import android.os.Handler;
import android.os.Looper;

/** Sistem, kayıtlı OBD adaptörü yayına başlayınca (araç açılınca) bu hizmeti uyandırır. */
public class AutoStartService extends CompanionDeviceService {

    private void appeared() {
        new Handler(Looper.getMainLooper()).post(() -> {
            try { WebHost.onBoot(getApplicationContext()); } catch (Throwable ignored) { }
        });
    }

    @Override public void onDeviceAppeared(AssociationInfo info) { WebHost.startNote(getApplicationContext(), "adaptör göründü"); appeared(); }

    @SuppressWarnings("deprecation")
    @Override public void onDeviceAppeared(String address) { WebHost.startNote(getApplicationContext(), "adaptör göründü"); appeared(); }

    private void disappeared() {
        new Handler(Looper.getMainLooper()).post(() -> {
            try { WebHost.onAway(getApplicationContext()); } catch (Throwable ignored) { }
        });
    }

    @Override public void onDeviceDisappeared(AssociationInfo info) { disappeared(); }

    @SuppressWarnings("deprecation")
    @Override public void onDeviceDisappeared(String address) { disappeared(); }
}
