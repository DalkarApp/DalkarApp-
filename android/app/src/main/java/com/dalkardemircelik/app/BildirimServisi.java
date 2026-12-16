package com.dalkardemircelik.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.os.Build;

import com.google.androidbrowserhelper.locationdelegation.LocationDelegationExtraCommandHandler;
import com.google.androidbrowserhelper.trusted.DelegationService;

/** Siteden gelen bildirimleri Dalkar uygulaması adına gösterir. */
public class BildirimServisi extends DelegationService {

    @Override
    public void onCreate() {
        super.onCreate();
        registerExtraCommandHandler(new LocationDelegationExtraCommandHandler());
        Kanallar.olustur(this);
    }

    @Override
    public boolean onAreNotificationsEnabled(String channelName) {
        if (!Kanallar.bildirimAcik(this)) return false;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            Kanallar.olustur(this);
            NotificationChannel k = nm.getNotificationChannel(Kanallar.MESAJ);
            return k == null || k.getImportance() != NotificationManager.IMPORTANCE_NONE;
        }
        return true;
    }

    @Override
    public boolean onNotifyNotificationWithChannel(String platformTag, int platformId,
                                                   Notification notification, String channelName) {
        if (!Kanallar.bildirimAcik(this)) return false;
        Kanallar.olustur(this);
        Notification son = notification;
        if (Build.VERSION.SDK_INT >= 26) {
            boolean arama = Kanallar.aramaMi(notification);
            Notification.Builder b = Notification.Builder.recoverBuilder(this, notification);
            b.setChannelId(arama ? Kanallar.ARAMA : Kanallar.MESAJ);
            if (arama) b.setCategory(Notification.CATEGORY_CALL);
            son = b.build();
            if (arama) son.flags |= Notification.FLAG_INSISTENT; // açılana ya da kapanana kadar çalar
        }
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.notify(platformTag, platformId, son);
        return true;
    }
}
