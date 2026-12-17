package com.dalkardemircelik.app;

import android.app.ActivityOptions;
import android.app.PendingIntent;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Bundle;

/** Çalan aramanın bilgileri: bildirim servisi doldurur, tam ekran arama sayfası okur. */
final class Cagri {
    static String tag;
    static int id;
    static String ad = "", metin = "";
    static Bitmap foto;
    static PendingIntent reddet, yanitla;
    static long zaman;
    static boolean video;
    /** Arayan kişinin uygulamadaki anahtarı (ör. k:uuid) — "Mesaj gönder" için; bildirim etiketinden okunur. */
    static String kisi = "";
    /** FCM ile gelen arama (tarayıcı bildirimi yok): Reddet ve Yanıtla uygulama tarafından yapılır. */
    static boolean fcm;
    static String fcmKimlik = "";

    /** Chrome'un bildirim etiketi "...a-k:uuid" biçimindedir (sw.js arama etiketi). */
    static String kisiBul(String platformTag) {
        if (platformTag == null) return "";
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("a-((?:k|y|m|g|grp):[A-Za-z0-9_-]+)").matcher(platformTag);
        return m.find() ? m.group(1) : "";
    }

    private Cagri() {}

    /** Reddet: tarayıcı yolunda Chrome'un eylemi; FCM yolunda sunucuya "red" yazılır. */
    static void reddetEt(Context c) {
        if (fcm) {
            final Context ac = c.getApplicationContext();
            final String kimlik = fcmKimlik;
            new Thread(() -> Fcm.redYaz(ac, kimlik)).start();
        } else {
            gonder(c, reddet);
        }
    }

    /** Yanıtla: tarayıcı yolunda Chrome'un eylemi; FCM yolunda kabul sayfası açılır. */
    static void yanitlaEt(Context c) {
        if (fcm) Fcm.kabulAc(c, fcmKimlik);
        else gonder(c, yanitla);
    }

    static Bitmap bitmap(Context c, Icon ikon) {
        if (ikon == null) return null;
        try {
            Drawable d = ikon.loadDrawable(c);
            if (d == null) return null;
            if (d instanceof BitmapDrawable && ((BitmapDrawable) d).getBitmap() != null) return ((BitmapDrawable) d).getBitmap();
            int w = Math.max(1, d.getIntrinsicWidth()), h = Math.max(1, d.getIntrinsicHeight());
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(b);
            d.setBounds(0, 0, w, h);
            d.draw(cv);
            return b;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Sitenin (Chrome'un) düğme eylemini çalıştırır; ön plandaki ekrandan pencere açabilmesine izin verilir. */
    static boolean gonder(Context c, PendingIntent pi) {
        if (pi == null) return false;
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                ActivityOptions o = ActivityOptions.makeBasic();
                o.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
                Bundle b = o.toBundle();
                pi.send(c, 0, null, null, null, null, b);
            } else {
                pi.send();
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }
}
