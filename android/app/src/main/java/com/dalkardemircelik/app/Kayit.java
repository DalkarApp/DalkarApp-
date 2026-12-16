package com.dalkardemircelik.app;

import android.app.AppOpsManager;
import android.app.KeyguardManager;
import android.app.NotificationManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;

import org.json.JSONObject;

import java.io.OutputStream;
import java.lang.reflect.Method;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Tanı kaydı: telefonda bildirim / arama ekranı neden çalışmıyor, sunucuya kısa bir satır yazar
 * (dk_cihaz_log). Kişisel bilgi yazılmaz: yalnız telefon modeli, izin durumları ve olaylar.
 */
final class Kayit {
    private static final String URL_ = "https://nmssrsvjskbzzrvopiqq.supabase.co/rest/v1/rpc/dk_cihaz_log_yaz";
    private static final String ANAHTAR = "sb_publishable_aToLwXadNvRI8zFcIRiSfA_pEeZiOu9";

    private Kayit() {}

    static String kimlik(Context c) {
        SharedPreferences p = c.getSharedPreferences("dalkar", Context.MODE_PRIVATE);
        String id = p.getString("cihaz_id", null);
        if (id == null) { id = UUID.randomUUID().toString().substring(0, 8); p.edit().putString("cihaz_id", id).apply(); }
        return id;
    }

    static String cihaz(Context c) {
        return Build.MANUFACTURER + " " + Build.MODEL + " #" + kimlik(c);
    }

    /** Telefonun o anki izin durumları. */
    static JSONObject durum(Context c) {
        JSONObject o = new JSONObject();
        try {
            o.put("sdk", Build.VERSION.SDK_INT);
            o.put("surum", BuildConfigBilgi.surum(c));
            o.put("bildirim", Kanallar.bildirimAcik(c));
            o.put("kayan", Kanallar.kayanAcik(c));
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 34) o.put("tamEkran", nm.canUseFullScreenIntent());
            if (Build.VERSION.SDK_INT >= 23) o.put("ustte", Settings.canDrawOverlays(c));
            PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
            if (Build.VERSION.SDK_INT >= 23 && pm != null) o.put("pil", pm.isIgnoringBatteryOptimizations(c.getPackageName()));
            if (pm != null) o.put("ekranAcik", pm.isInteractive());
            KeyguardManager km = (KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE);
            if (km != null) o.put("kilitli", km.isKeyguardLocked());
            if (Kurulum.xiaomi()) {
                o.put("m_kilit", Kurulum.miuiOp(c, 10020));
                o.put("m_pencere", Kurulum.miuiOp(c, 10021));
                o.put("m_oto", Kurulum.miuiOp(c, 10008));
            }
        } catch (Throwable ignored) {}
        return o;
    }

    private static final Object KILIT = new Object();

    static void yaz(Context c, String olay, JSONObject veri) {
        final Context ac = c.getApplicationContext();
        try {
            JSONObject g = new JSONObject();
            g.put("p_cihaz", cihaz(ac));
            g.put("p_olay", olay);
            JSONObject v = veri != null ? veri : new JSONObject();
            v.put("an", System.currentTimeMillis());
            g.put("p_veri", v);
            synchronized (KILIT) {
                SharedPreferences p = ac.getSharedPreferences("dalkar_kayit", Context.MODE_PRIVATE);
                org.json.JSONArray k = new org.json.JSONArray(p.getString("kuyruk", "[]"));
                k.put(g);
                while (k.length() > 40) k.remove(0);
                p.edit().putString("kuyruk", k.toString()).commit();
            }
        } catch (Throwable ignored) {}
        gonder(ac);
    }

    /** Kuyruktaki kayıtları sırayla gönderir; gönderilemeyen kalır (internet/arka plan kısıtı), sonra yeniden denenir. */
    static void gonder(Context c) {
        final Context ac = c.getApplicationContext();
        new Thread(() -> {
            synchronized (KILIT) {
                try {
                    SharedPreferences p = ac.getSharedPreferences("dalkar_kayit", Context.MODE_PRIVATE);
                    org.json.JSONArray k = new org.json.JSONArray(p.getString("kuyruk", "[]"));
                    org.json.JSONArray kalan = new org.json.JSONArray();
                    boolean koptu = false;
                    for (int i = 0; i < k.length(); i++) {
                        if (koptu || !postEt(k.getJSONObject(i))) { koptu = true; kalan.put(k.get(i)); }
                    }
                    p.edit().putString("kuyruk", kalan.toString()).commit();
                } catch (Throwable ignored) {}
            }
        }).start();
    }

    private static boolean postEt(JSONObject g) {
        HttpURLConnection h = null;
        try {
            {
                h = (HttpURLConnection) new URL(URL_).openConnection();
                h.setConnectTimeout(8000);
                h.setReadTimeout(8000);
                h.setRequestMethod("POST");
                h.setDoOutput(true);
                h.setRequestProperty("apikey", ANAHTAR);
                h.setRequestProperty("Authorization", "Bearer " + ANAHTAR);
                h.setRequestProperty("Content-Type", "application/json");
                try (OutputStream os = h.getOutputStream()) { os.write(g.toString().getBytes(StandardCharsets.UTF_8)); }
                int r = h.getResponseCode();
                return r >= 200 && r < 300;
            }
        } catch (Throwable t) {
            return false;
        } finally {
            if (h != null) h.disconnect();
        }
    }

    static void yaz(Context c, String olay) { yaz(c, olay, durum(c)); }
}

/** Xiaomi yardımcıları (kurulum ekranı ve tanı kaydı ortak kullanır). */
final class Kurulum {
    private Kurulum() {}

    static final String ALAN = "dalkarapp.vercel.app";

    /**
     * Site bağlantısı bu uygulamaya ait mi (Android 12+): 1 = doğrulandı ya da kullanıcı seçti,
     * 0 = hayır, -1 = okunamadı. Chrome bildirimleri uygulama adına ancak bu durumda verir.
     */
    static int alanDurumu(Context c) {
        if (Build.VERSION.SDK_INT < 31) return -1;
        try {
            android.content.pm.verify.domain.DomainVerificationManager m =
                    c.getSystemService(android.content.pm.verify.domain.DomainVerificationManager.class);
            android.content.pm.verify.domain.DomainVerificationUserState st = m.getDomainVerificationUserState(c.getPackageName());
            if (st == null) return -1;
            Integer v = st.getHostToStateMap().get(ALAN);
            if (v == null) return -1;
            boolean onayli = v == android.content.pm.verify.domain.DomainVerificationUserState.DOMAIN_STATE_VERIFIED
                    || v == android.content.pm.verify.domain.DomainVerificationUserState.DOMAIN_STATE_SELECTED;
            return onayli && st.isLinkHandlingAllowed() ? 1 : 0;
        } catch (Throwable t) {
            return -1;
        }
    }

    /** Chrome'un uygulamayı "bildirim gösterebilir" saymadan önce yaptığı denetimlerin aynısı (teşhis). */
    static void chromeDenetimi(Context c, org.json.JSONObject d) {
        try {
            android.content.pm.PackageManager pm = c.getPackageManager();
            android.net.Uri u = android.net.Uri.parse("https://" + ALAN + "/");
            android.content.Intent t = new android.content.Intent(android.content.Intent.ACTION_VIEW, u)
                    .setPackage(c.getPackageName()).addCategory(android.content.Intent.CATEGORY_BROWSABLE);
            d.put("tw_acar", pm.resolveActivity(t, 0) != null);
            boolean listede = false;
            for (android.content.pm.ResolveInfo r : pm.queryIntentActivities(new android.content.Intent(android.content.Intent.ACTION_VIEW, u),
                    android.content.pm.PackageManager.MATCH_ALL)) {
                if (r.activityInfo != null && c.getPackageName().equals(r.activityInfo.packageName)) listede = true;
            }
            d.put("tw_listede", listede);
            android.content.Intent s = new android.content.Intent("android.support.customtabs.trusted.TRUSTED_WEB_ACTIVITY_SERVICE").setPackage(c.getPackageName());
            d.put("tw_servis", pm.resolveService(s, android.content.pm.PackageManager.MATCH_ALL) != null);
            if (Build.VERSION.SDK_INT >= 31) {
                android.content.pm.verify.domain.DomainVerificationUserState st =
                        c.getSystemService(android.content.pm.verify.domain.DomainVerificationManager.class).getDomainVerificationUserState(c.getPackageName());
                if (st != null) {
                    Integer v = st.getHostToStateMap().get(ALAN);
                    d.put("alan", v == null ? -9 : v);   // 0 yok, 1 seçildi, 2 doğrulandı
                    d.put("alanIzin", st.isLinkHandlingAllowed());
                }
            }
        } catch (Throwable t) {
            try { d.put("tw_hata", String.valueOf(t)); } catch (Throwable ignored) {}
        }
    }

    static boolean xiaomi() {
        String m = (Build.MANUFACTURER + " " + Build.BRAND).toLowerCase();
        return m.contains("xiaomi") || m.contains("redmi") || m.contains("poco");
    }

    /** Xiaomi'nin "Diğer izinler" ayarları (AppOps). 0 = izinli, -1 = okunamadı. */
    static int miuiOp(Context c, int op) {
        try {
            AppOpsManager m = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
            Method md = AppOpsManager.class.getMethod("checkOpNoThrow", int.class, int.class, String.class);
            Object r = md.invoke(m, op, android.os.Process.myUid(), c.getPackageName());
            return r instanceof Integer ? (Integer) r : -1;
        } catch (Throwable t) {
            return -1;
        }
    }
}
