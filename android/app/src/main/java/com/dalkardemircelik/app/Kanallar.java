package com.dalkardemircelik.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;

/** Bildirim kanalları: mesajlar (kayan) ve gelen aramalar (telefonun zil sesi). */
final class Kanallar {
    static final String MESAJ = "dalkar_mesaj";
    static final String ARAMA = "dalkar_arama";

    private Kanallar() {}

    static void olustur(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        if (nm.getNotificationChannel(MESAJ) == null) {
            NotificationChannel k = new NotificationChannel(MESAJ, "Mesajlar ve bildirimler", NotificationManager.IMPORTANCE_HIGH);
            k.setDescription("Mesajlar, onaylar ve uyarılar");
            k.enableVibration(true);
            k.setShowBadge(true);
            k.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(k);
        }
        if (nm.getNotificationChannel(ARAMA) == null) {
            NotificationChannel k = new NotificationChannel(ARAMA, "Gelen aramalar", NotificationManager.IMPORTANCE_HIGH);
            k.setDescription("Sesli ve görüntülü aramalar (telefonun zil sesi)");
            Uri zil = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
            AudioAttributes ses = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            k.setSound(zil, ses);
            k.enableVibration(true);
            k.setVibrationPattern(new long[]{0, 1000, 800, 1000, 800});
            k.setShowBadge(true);
            k.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(k);
        }
    }

    /** Uygulamanın bildirimleri açık mı (Android 13+ izni dahil). */
    static boolean bildirimAcik(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        return nm != null && nm.areNotificationsEnabled();
    }

    /** Kayan bildirim: iki kanal da "Yüksek/Acil" önemde mi. */
    static boolean kayanAcik(Context c) {
        if (!bildirimAcik(c)) return false;
        if (Build.VERSION.SDK_INT < 26) return true;
        olustur(c);
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel m = nm.getNotificationChannel(MESAJ), a = nm.getNotificationChannel(ARAMA);
        return m != null && a != null
                && m.getImportance() >= NotificationManager.IMPORTANCE_HIGH
                && a.getImportance() >= NotificationManager.IMPORTANCE_HIGH;
    }

    /** sw.js gelen aramada "Reddet / Yanıtla" düğmeleri koyar. */
    static boolean aramaMi(Notification n) {
        if (n.actions == null) return false;
        for (Notification.Action a : n.actions) {
            if (a == null || a.title == null) continue;
            String t = a.title.toString();
            if (t.startsWith("Yanıtla") || t.startsWith("Reddet")) return true;
        }
        return false;
    }
}
