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

    static String cihaz(Context c) {
        SharedPreferences p = c.getSharedPreferences("dalkar", Context.MODE_PRIVATE);
        String id = p.getString("cihaz_id", null);
        if (id == null) { id = UUID.randomUUID().toString().substring(0, 8); p.edit().putString("cihaz_id", id).apply(); }
        return Build.MANUFACTURER + " " + Build.MODEL + " #" + id;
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

    static void yaz(Context c, String olay, JSONObject veri) {
        final Context ac = c.getApplicationContext();
        final String cihaz = cihaz(ac);
        new Thread(() -> {
            HttpURLConnection h = null;
            try {
                JSONObject g = new JSONObject();
                g.put("p_cihaz", cihaz);
                g.put("p_olay", olay);
                g.put("p_veri", veri != null ? veri : new JSONObject());
                h = (HttpURLConnection) new URL(URL_).openConnection();
                h.setConnectTimeout(8000);
                h.setReadTimeout(8000);
                h.setRequestMethod("POST");
                h.setDoOutput(true);
                h.setRequestProperty("apikey", ANAHTAR);
                h.setRequestProperty("Authorization", "Bearer " + ANAHTAR);
                h.setRequestProperty("Content-Type", "application/json");
                try (OutputStream os = h.getOutputStream()) { os.write(g.toString().getBytes(StandardCharsets.UTF_8)); }
                h.getResponseCode();
            } catch (Throwable ignored) {
            } finally {
                if (h != null) h.disconnect();
            }
        }).start();
    }

    static void yaz(Context c, String olay) { yaz(c, olay, durum(c)); }
}

/** Xiaomi yardımcıları (kurulum ekranı ve tanı kaydı ortak kullanır). */
final class Kurulum {
    private Kurulum() {}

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
