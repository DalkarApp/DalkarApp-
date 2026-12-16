package com.dalkardemircelik.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Person;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.os.Build;

import com.google.androidbrowserhelper.locationdelegation.LocationDelegationExtraCommandHandler;
import com.google.androidbrowserhelper.trusted.DelegationService;

/** Siteden gelen bildirimleri Dalkar uygulaması adına gösterir. Gelen arama: WhatsApp gibi tam ekran / arama kartı. */
public class BildirimServisi extends DelegationService {

    @Override
    public void onCreate() {
        super.onCreate();
        registerExtraCommandHandler(new LocationDelegationExtraCommandHandler());
        Kanallar.olustur(this);
        Kayit.yaz(this, "servis"); // Chrome uygulamaya bağlanabildi
    }

    @Override
    public boolean onAreNotificationsEnabled(String channelName) {
        boolean acik = bildirimlerAcik();
        try { org.json.JSONObject d = Kayit.durum(this); d.put("sonuc", acik); d.put("kanal", channelName); Kayit.yaz(this, "izin-sorgu", d); } catch (Throwable ignored) {}
        return acik;
    }

    private boolean bildirimlerAcik() {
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
        Notification son = null;
        boolean arama = Kanallar.aramaMi(notification);
        String hata = null;
        if (arama) {
            try { son = aramaBildirimi(platformTag, platformId, notification); } catch (Throwable t) { son = null; hata = String.valueOf(t); }
        }
        try {
            org.json.JSONObject d = Kayit.durum(this);
            d.put("arama", arama); d.put("ozel", son != null);
            if (arama) { d.put("etiket", platformTag); d.put("video", Cagri.video); }
            if (hata != null) d.put("hata", hata.length() > 300 ? hata.substring(0, 300) : hata);
            Kayit.yaz(this, "bildirim", d);
        } catch (Throwable ignored) {}
        if (son == null) {
            son = notification;
            if (Build.VERSION.SDK_INT >= 26) {
                Notification.Builder b = Notification.Builder.recoverBuilder(this, notification);
                b.setChannelId(Kanallar.MESAJ);
                son = b.build();
            }
        }
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.notify(platformTag, platformId, son);
        if (arama && son != notification) dogrudanAc();
        return true;
    }

    /** Ekran kilitli / kapalıysa arama sayfasını ayrıca doğrudan açmayı dene (tam ekran bildirimi çalışmayan telefonlar için). */
    private void dogrudanAc() {
        try {
            android.app.KeyguardManager km = (android.app.KeyguardManager) getSystemService(KEYGUARD_SERVICE);
            android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
            boolean kilitli = km != null && km.isKeyguardLocked(), kapali = pm != null && !pm.isInteractive();
            if (!kilitli && !kapali) return; // telefon kullanılıyorsa üstte arama kartı yeter
            startActivity(new Intent(this, AramaActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION));
        } catch (Throwable t) {
            try { org.json.JSONObject d = new org.json.JSONObject(); d.put("hata", String.valueOf(t)); Kayit.yaz(this, "dogrudan-hata", d); } catch (Throwable ignored) {}
        }
    }

    /** Gelen arama: kilitliyken tam ekran arama sayfası, kullanılırken Reddet / Yanıtla düğmeli arama kartı. */
    private Notification aramaBildirimi(String tag, int id, Notification n) {
        CharSequence baslik = n.extras != null ? n.extras.getCharSequence(Notification.EXTRA_TITLE) : null;
        CharSequence metin = n.extras != null ? n.extras.getCharSequence(Notification.EXTRA_TEXT) : null;
        PendingIntent reddet = null, yanitla = null;
        boolean video = false;
        for (Notification.Action a : n.actions) {
            if (a == null || a.title == null) continue;
            if (a.title.toString().startsWith("Reddet")) reddet = a.actionIntent;
            else if (yanitla == null) { yanitla = a.actionIntent; video = a.title.toString().startsWith("Video"); }
        }
        if (metin != null && metin.toString().toLowerCase(new java.util.Locale("tr")).contains("görüntülü")) video = true;
        if (reddet == null || yanitla == null) return null;
        Icon foto = Build.VERSION.SDK_INT >= 23 ? n.getLargeIcon() : null;

        Cagri.tag = tag; Cagri.id = id;
        Cagri.ad = baslik != null ? baslik.toString() : "Dalkar";
        Cagri.metin = metin != null ? metin.toString().replace("📹 ", "") : "Gelen arama";
        Cagri.foto = Cagri.bitmap(this, foto);
        Cagri.reddet = reddet; Cagri.yanitla = yanitla;
        Cagri.zaman = System.currentTimeMillis();
        Cagri.video = video;
        Cagri.kisi = Cagri.kisiBul(tag);
        Cagri.metin = video ? "Gelen görüntülü arama" : "Gelen sesli arama";

        // Arama kartındaki "Yanıtla": doğrudan site eylemi yerine önce uygulamanın ekranı (ön planda olduğu için uygulama açılabilir)
        Intent yi = new Intent(this, AramaActivity.class).setAction("dalkar.yanitla")
                .putExtra("eylem", "yanitla").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent yanitlaBizden = PendingIntent.getActivity(this, 8, yi,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent i = new Intent(this, AramaActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
        PendingIntent tamEkran = PendingIntent.getActivity(this, 7, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) b = new Notification.Builder(this, Kanallar.ARAMA);
        else b = new Notification.Builder(this);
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
                .setWhen(System.currentTimeMillis())
                .setShowWhen(true);
        if (n.deleteIntent != null) b.setDeleteIntent(n.deleteIntent);
        if (foto != null && Build.VERSION.SDK_INT >= 23) b.setLargeIcon(foto);
        if (Build.VERSION.SDK_INT < 26) b.setDefaults(Notification.DEFAULT_ALL);

        if (Build.VERSION.SDK_INT >= 31) {
            Person.Builder p = new Person.Builder().setName(Cagri.ad).setImportant(true);
            if (foto != null) p.setIcon(foto);
            b.setStyle(Notification.CallStyle.forIncomingCall(p.build(), reddet, yanitlaBizden).setIsVideo(video));
        } else {
            b.addAction(new Notification.Action.Builder(null, "Reddet", reddet).build());
            b.addAction(new Notification.Action.Builder(null, "Yanıtla", yanitlaBizden).build());
        }
        Notification son = b.build();
        son.flags |= Notification.FLAG_INSISTENT; // açılana ya da kapanana kadar telefonun zil sesi çalar
        return son;
    }
}
