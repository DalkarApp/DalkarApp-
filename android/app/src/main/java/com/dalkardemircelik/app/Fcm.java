package com.dalkardemircelik.app;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Person;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;

import org.json.JSONObject;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * FCM yolu (yalnızca APK): bildirim belirtecini sunucuya yazar; gelen arama ve mesajları
 * uygulamanın kendi logosu ve arama ekranıyla gösterir. Sunucu tarafı: api/bildirim.js.
 */
final class Fcm {
    private static final String RPC = "https://nmssrsvjskbzzrvopiqq.supabase.co/rest/v1/rpc/";
    private static final String ANAHTAR = "sb_publishable_aToLwXadNvRI8zFcIRiSfA_pEeZiOu9";
    private static final String SITE = "https://dalkarapp.vercel.app/";
    /** Arama bildirimi kimliği; etiketle birlikte aynı aramanın bildirimini bulmaya yarar. */
    static final int ARAMA_ID = 4711;

    private Fcm() {}

    /** Uygulama açılışında belirteci ister. Firebase yapılandırılmamışsa (google-services.json yok) sessizce geçer. */
    static void tokenAl(final Context c) {
        try {
            com.google.firebase.messaging.FirebaseMessaging.getInstance().getToken()
                    .addOnSuccessListener(t -> tokenYaz(c, t))
                    .addOnFailureListener(e -> teshis(c, "fcm-hata", String.valueOf(e)));
        } catch (Throwable t) {
            teshis(c, "fcm-yok", String.valueOf(t));
        }
    }

    /** Belirteci sunucuya yazar (dk_fcm_kaydet: cihaz kimliği ve belirteç). */
    static void tokenYaz(final Context c, final String token) {
        final Context ac = c.getApplicationContext();
        new Thread(() -> {
            try {
                JSONObject g = new JSONObject().put("p_cihaz", Kayit.kimlik(ac)).put("p_token", token);
                teshis(ac, "fcm-token", rpc("dk_fcm_kaydet", g.toString()) ? "ok" : "red");
            } catch (Throwable t) {
                teshis(ac, "fcm-hata", String.valueOf(t));
            }
        }).start();
    }

    /** Reddet (senkron): sunucuya "red" yazılır. Çağıran iş parçacığı ağ işini yapmalıdır. */
    static void redYaz(Context c, String kimlik) {
        if (kimlik == null || kimlik.isEmpty()) return;
        try {
            JSONObject g = new JSONObject().put("p_id", kimlik);
            teshis(c, "fcm-red", rpc("dk_arama_red", g.toString()) ? "ok" : "red");
        } catch (Throwable t) {
            teshis(c, "fcm-hata", String.valueOf(t));
        }
    }

    /** Yanıtla: arama kabul sayfası (site ?arama=kabul&id=...) uygulamanın TWA ekranında açılır. */
    static void kabulAc(Context c, String kimlik) {
        try {
            c.startActivity(kabulIntent(c, kimlik));
        } catch (Throwable t) {
            teshis(c, "fcm-hata", String.valueOf(t));
        }
    }

    static Intent kabulIntent(Context c, String kimlik) {
        return new Intent(Intent.ACTION_VIEW, Uri.parse(SITE + "?arama=kabul&id=" + Uri.encode(kimlik)), c, KurulumActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    /** Gelen arama: kilitliyken tam ekran arama sayfası, kullanılırken Reddet / Yanıtla düğmeli arama kartı. */
    static void aramaGoster(Context c, Map<String, String> d) {
        if (!Kanallar.bildirimAcik(c)) { teshis(c, "fcm-arama", "kapali"); return; }
        Kanallar.olustur(c);
        String kimlik = s(d, "kimlik"), kisi = s(d, "kisi"), ad = s(d, "baslik"), etiket = s(d, "etiket");
        boolean video = "1".equals(d.get("video"));

        Cagri.tag = etiket.isEmpty() ? "a-" + kisi : etiket;
        Cagri.id = ARAMA_ID;
        Cagri.ad = ad.isEmpty() ? "Dalkar" : ad;
        Cagri.metin = video ? "Gelen görüntülü arama" : "Gelen sesli arama";
        Cagri.foto = null;
        Cagri.reddet = null;
        Cagri.yanitla = null;
        Cagri.zaman = System.currentTimeMillis();
        Cagri.video = video;
        Cagri.kisi = kisi;
        Cagri.fcm = true;
        Cagri.fcmKimlik = kimlik;

        PendingIntent tamEkran = PendingIntent.getActivity(c, 7,
                new Intent(c, AramaActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent reddetNiyet = PendingIntent.getBroadcast(c, 11,
                new Intent(c, FcmEylem.class).setAction(FcmEylem.RED)
                        .putExtra(FcmEylem.KIMLIK, kimlik).putExtra(FcmEylem.ETIKET, Cagri.tag),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent yanitlaNiyet = PendingIntent.getActivity(c, 12, kabulIntent(c, kimlik),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(c, Kanallar.ARAMA) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_bildirim)
                .setContentTitle(Cagri.ad)
                .setContentText(Cagri.metin)
                .setCategory(Notification.CATEGORY_CALL)
                .setPriority(Notification.PRIORITY_MAX)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentIntent(tamEkran)
                .setFullScreenIntent(tamEkran, true)
                .setWhen(Cagri.zaman)
                .setShowWhen(true);
        if (Build.VERSION.SDK_INT >= 26) b.setTimeoutAfter(60000); // cevaplanmazsa bir dakikada kendiliğinden kapanır
        else b.setDefaults(Notification.DEFAULT_ALL);

        if (Build.VERSION.SDK_INT >= 31) {
            Person p = new Person.Builder().setName(Cagri.ad).setImportant(true).build();
            b.setStyle(Notification.CallStyle.forIncomingCall(p, reddetNiyet, yanitlaNiyet).setIsVideo(video));
        } else {
            b.addAction(new Notification.Action.Builder(null, "Reddet", reddetNiyet).build());
            b.addAction(new Notification.Action.Builder(null, "Yanıtla", yanitlaNiyet).build());
        }
        Notification n = b.build();
        n.flags |= Notification.FLAG_INSISTENT; // açılana ya da kapanana kadar zil çalar
        ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).notify(Cagri.tag, Cagri.id, n);
        teshis(c, "fcm-arama", video ? "goruntulu" : "sesli");
    }

    /** Mesaj ve genel bildirimler: MESAJ kanalında, uygulamanın kendi logosuyla. */
    static void bildirimGoster(Context c, Map<String, String> d) {
        if (!Kanallar.bildirimAcik(c)) { teshis(c, "fcm-bildirim", "kapali"); return; }
        Kanallar.olustur(c);
        String tip = s(d, "tip"), etiket = s(d, "etiket"), kisi = s(d, "kisi");
        String baslik = s(d, "baslik"), govde = s(d, "govde");
        String url = SITE + ("mesaj".equals(tip) && !kisi.isEmpty() ? "?sohbet=" + Uri.encode(kisi) : "");
        String tag = etiket.isEmpty() ? tip : etiket;
        PendingIntent niyet = PendingIntent.getActivity(c, 13,
                new Intent(Intent.ACTION_VIEW, Uri.parse(url), c, KurulumActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(c, Kanallar.MESAJ) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_bildirim)
                .setContentTitle(baslik.isEmpty() ? "DALKAR" : baslik)
                .setContentText(govde.isEmpty() ? "Yeni bildirim" : govde)
                .setAutoCancel(true)
                .setContentIntent(niyet)
                .setWhen(System.currentTimeMillis())
                .setShowWhen(true);
        if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_HIGH);
        ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).notify(tag, tag.hashCode(), b.build());
        teshis(c, "fcm-bildirim", tip);
    }

    private static boolean rpc(String fn, String govde) {
        HttpURLConnection h = null;
        try {
            h = (HttpURLConnection) new URL(RPC + fn).openConnection();
            h.setConnectTimeout(8000);
            h.setReadTimeout(8000);
            h.setRequestMethod("POST");
            h.setDoOutput(true);
            h.setRequestProperty("apikey", ANAHTAR);
            h.setRequestProperty("Authorization", "Bearer " + ANAHTAR);
            h.setRequestProperty("Content-Type", "application/json");
            try (OutputStream os = h.getOutputStream()) { os.write(govde.getBytes(StandardCharsets.UTF_8)); }
            int r = h.getResponseCode();
            return r >= 200 && r < 300;
        } catch (Throwable t) {
            return false;
        } finally {
            if (h != null) h.disconnect();
        }
    }

    /** Teşhis kaydı: yalnızca olay adı, kısa not ve izin durumu (kişisel veri yok). */
    static void teshis(Context c, String olay, String not) {
        try {
            JSONObject d = Kayit.durum(c);
            d.put("not", not == null ? "" : (not.length() > 160 ? not.substring(0, 160) : not));
            Kayit.yaz(c, olay, d);
        } catch (Throwable ignored) {}
    }

    private static String s(Map<String, String> d, String k) {
        String v = d == null ? null : d.get(k);
        return v == null ? "" : v;
    }
}
