package com.dalkardemircelik.app;

import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Gelen arama bildirimindeki Reddet düğmesi (FCM yolu): "red" yazılır ve bildirim kapanır. */
public class FcmEylem extends BroadcastReceiver {
    static final String RED = "com.dalkardemircelik.app.FCM_RED";
    static final String KIMLIK = "kimlik", ETIKET = "etiket";

    @Override
    public void onReceive(final Context c, Intent i) {
        if (i == null || !RED.equals(i.getAction())) return;
        final String kimlik = i.getStringExtra(KIMLIK);
        final String etiket = i.getStringExtra(ETIKET);
        final BroadcastReceiver.PendingResult sonuc = goAsync();
        new Thread(() -> {
            try {
                Fcm.redYaz(c, kimlik);
            } finally {
                try {
                    ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE))
                            .cancel(etiket == null ? "" : etiket, Fcm.ARAMA_ID);
                } catch (Throwable ignored) {}
                sonuc.finish();
            }
        }).start();
    }
}
