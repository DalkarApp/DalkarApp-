package com.dalkardemircelik.app;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.androidbrowserhelper.trusted.LauncherActivity;

import java.util.ArrayList;
import java.util.List;

/**
 * DalkarApp kurulum ekranı: her cihazda bir kez gösterilir. Tüm izinler gerçekten verilmeden
 * uygulama açılmaz. Daha sonra bir izin kapatılırsa yalnızca o adım yeniden sorulur.
 */
public class KurulumActivity extends LauncherActivity {

    private static final int ARKA = 0xFF0D1016, YAZI = 0xFFF2F3F5, IKINCIL = 0xFF9AA3B0, SOLUK = 0xFF5B6472,
            KART = 0xFF151A22, CIZGI = 0xFF262B35, MAVI = 0xFF2C5A96, YESIL = 0xFF5FBD8E, YESIL_ARKA = 0xFF1C3A29,
            KIRMIZI = 0xFFFF9D9D, KIRMIZI_ARKA = 0xFF3A1C1C;

    private static final int TAMAM = 0, EKSIK = 1, YOK = 2;
    private static final int T_BILDIRIM = 0, T_KAYAN = 1, T_IZIN = 2, T_MIUI = 3, T_TAMEKRAN = 4, T_USTTE = 5, T_PIL = 6, T_BAGLANTI = 7;
    private static final int KOD = 41;

    private static final class Adim {
        String k, ad, aciklama; int tip, ikon, renk, op; String[] izinler; String[] yol;
        Adim(String k, String ad, int tip, int ikon, int renk, String aciklama) {
            this.k = k; this.ad = ad; this.tip = tip; this.ikon = ikon; this.renk = renk; this.aciklama = aciklama;
        }
    }

    private final List<Adim> adimlar = new ArrayList<>();
    private SharedPreferences pr;
    private LinearLayout kok, orta, noktalar;
    private FrameLayout geriYer, ileriYer;
    private int sayfa = 0;
    private boolean sadeceEksik = false, gosteriliyor = false;
    private final Handler h = new Handler(Looper.getMainLooper());

    private boolean hemenAc = false;

    @Override
    protected void onCreate(Bundle b) {
        pr = getSharedPreferences("dalkar", MODE_PRIVATE);
        cokmeKaydiKur();
        String hata = pr.getString("son_hata", null);
        Kanallar.olustur(this);
        Fcm.tokenAl(this);
        adimlariKur();
        boolean yapildi = pr.getBoolean("kurulum", false);
        // kurulum tamam ve tüm izinler yerindeyse site doğrudan açılır (bu ekran görünmez)
        hemenAc = hata == null && yapildi && eksikler().isEmpty();
        try {
            org.json.JSONObject d = Kayit.durum(this);
            StringBuilder ek = new StringBuilder();
            for (Adim a : eksikler()) ek.append(a.k).append(' ');
            d.put("eksik", ek.toString().trim());
            d.put("hemenAc", hemenAc);
            saglayici(d);
            Kayit.yaz(this, "acilis", d);
        } catch (Throwable ignored) {}
        super.onCreate(b);
        if (hemenAc || isFinishing()) return;
        if (hata != null) { hataGoster(hata); return; }
        sadeceEksik = yapildi;
        sayfa = yapildi ? adimlar.indexOf(eksikler().get(0)) + 1 : 0;
        arayuzKur();
        gosteriliyor = true;
        ciz();
    }

    /** Hangi tarayıcı siteyi açıyor ve hangi kipte (0 = uygulama kipi, 1 = özel sekme, 2 = tarayıcı) — teşhis için. */
    private void saglayici(org.json.JSONObject d) {
        try {
            Class<?> c = Class.forName("com.google.androidbrowserhelper.trusted.TwaProviderPicker");
            Object a = c.getMethod("pickProvider", android.content.pm.PackageManager.class).invoke(null, getPackageManager());
            Object p = a.getClass().getField("provider").get(a);
            d.put("saglayici", String.valueOf(p));
            d.put("kip", a.getClass().getField("launchMode").get(a));
            if (p != null) d.put("saglayiciSurum", getPackageManager().getPackageInfo(String.valueOf(p), 0).versionName);
        } catch (Throwable t) {
            try { d.put("saglayiciHata", String.valueOf(t)); } catch (Throwable ignored) {}
        }
        try {
            android.content.pm.ResolveInfo r = getPackageManager().resolveActivity(
                    new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")), android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
            if (r != null && r.activityInfo != null) d.put("varsayilanTarayici", r.activityInfo.packageName);
        } catch (Throwable ignored) {}
        Kurulum.chromeDenetimi(this, d);
    }

    /** LauncherActivity: kurulum gerekiyorsa site hemen açılmaz, "Uygulamayı aç" ile açılır. */
    @Override
    protected boolean shouldLaunchImmediately() {
        return hemenAc;
    }

    /** Site, uygulamanın sürümünü bilsin: yeni sürüm çıkınca "Güncelle" düğmesi kendiliğinden görünür. */
    @Override
    protected Uri getLaunchingUrl() {
        Uri u = super.getLaunchingUrl();
        // dalkar://kurulum ile açıldıysa site adresi kullanılır
        if (u == null || !"https".equals(u.getScheme())) u = Uri.parse("https://dalkarapp.vercel.app/?kaynak=apk2");
        try {
            long v = Build.VERSION.SDK_INT >= 28
                    ? getPackageManager().getPackageInfo(getPackageName(), 0).getLongVersionCode()
                    : getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
            return u.buildUpon().appendQueryParameter("apkv", String.valueOf(v))
                    .appendQueryParameter("cihaz", Kayit.kimlik(this)).build();
        } catch (Throwable t) {
            return u;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (gosteriliyor) ciz(); // ayarlardan dönünce durum yenilenir
    }

    // ───────────────────────── çökme kaydı ─────────────────────────
    private static boolean kayitKuruldu = false;

    /** Uygulama çökerse hatayı saklar; bir sonraki açılışta ekranda gösterilir. */
    private void cokmeKaydiKur() {
        if (kayitKuruldu) return;
        kayitKuruldu = true;
        final SharedPreferences p = pr;
        final Thread.UncaughtExceptionHandler onceki = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                java.io.StringWriter sw = new java.io.StringWriter();
                e.printStackTrace(new java.io.PrintWriter(sw));
                String metin = "Sürüm " + BuildConfigBilgi.surum(this) + " · Android " + Build.VERSION.RELEASE + " · " + Build.MANUFACTURER + " " + Build.MODEL + "\n\n" + sw;
                if (metin.length() > 6000) metin = metin.substring(0, 6000);
                p.edit().putString("son_hata", metin).commit();
            } catch (Throwable ignored) {}
            if (onceki != null) onceki.uncaughtException(t, e);
        });
    }

    private void hataGoster(String hata) {
        ScrollView kay = new ScrollView(this);
        kay.setBackgroundColor(ARKA);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(18), dp(40), dp(18), dp(30));
        l.addView(yazi("Uygulama beklenmedik şekilde kapandı", 19, KIRMIZI, true));
        l.addView(yazi("Bu ekranın görüntüsünü alıp yöneticiye gönderin, sonra Tekrar dene'ye basın.", 13.5f, IKINCIL, false), lp(-1, -2, 10));
        TextView t = new TextView(this);
        t.setText(hata); t.setTextSize(10.5f); t.setTextColor(0xFFC6CBD3); t.setTypeface(Typeface.MONOSPACE);
        t.setTextIsSelectable(true);
        t.setBackground(sekil(KART, 10, 1, CIZGI));
        t.setPadding(dp(12), dp(12), dp(12), dp(12));
        l.addView(t, lp(-1, -2, 16));
        l.addView(dugme("Tekrar dene", MAVI, Color.WHITE, v -> {
            pr.edit().remove("son_hata").commit();
            recreate();
        }), lp(-2, -2, 18));
        kay.addView(l);
        setContentView(kay);
    }

    // ───────────────────────── adımlar ─────────────────────────
    private void adimlariKur() {
        adimlar.add(new Adim("bildirim", "Bildirim izni", T_BILDIRIM, R.drawable.ik_bildirim, MAVI,
                "Mesaj, arama, onay ve ödeme uyarılarını uygulama kapalıyken de alabilmeniz için bildirim izni gereklidir."));
        Adim kayan = new Adim("kayan", "Kayan bildirimler", T_KAYAN, R.drawable.ik_kayan, MAVI,
                "Mesaj ve aramaların ekranın üstünde açılır pencere olarak görünmesi için kayan bildirimler açık olmalıdır.");
        kayan.yol = new String[]{"Ayarları aç düğmesine basın", "\"Mesajlar ve bildirimler\" ile \"Gelen aramalar\" kategorilerine girin", "Kayan bildirimler: açık"};
        adimlar.add(kayan);
        if (Build.VERSION.SDK_INT >= 31) {
            // Chrome, bildirimleri uygulama adına ancak site bağlantısı bu uygulamaya ait sayılırsa verir;
            // aksi halde bildirim izni sitede "reddedildi" görünür ve bildirimler Chrome'dan gelir.
            Adim bag = new Adim("baglanti", "Site bağlantısı", T_BAGLANTI, R.drawable.ik_bildirim, 0xFF2C8C9C,
                    "Bildirimlerin ve aramaların Chrome yerine DalkarApp adına gelmesi için site bağlantısının bu uygulamada açılması gerekir.");
            bag.yol = new String[]{"Ayarları aç düğmesine basın", "\"Desteklenen bağlantıları aç\" seçeneğini açın",
                    "\"Bağlantı ekle\" → dalkarapp.vercel.app işaretleyin → Ekle, sonra geri dönün"};
            adimlar.add(bag);
        }
        if (Build.VERSION.SDK_INT >= 34) {
            Adim tam = new Adim("tamekran", "Tam ekran arama", T_TAMEKRAN, R.drawable.ik_arama, 0xFF3F9468,
                    "Telefon kilitliyken gelen aramanın WhatsApp gibi tam ekran açılması için bu izin gereklidir.");
            tam.yol = new String[]{"Ayarları aç düğmesine basın", "\"Tam ekran bildirimlere izin ver\" seçeneğini açın", "Geri dönün"};
            adimlar.add(tam);
        }
        if (Build.VERSION.SDK_INT >= 23) {
            Adim ust = new Adim("ustte", "Diğer uygulamaların üzerinde göster", T_USTTE, R.drawable.ik_pencere, 0xFF7A5CC4,
                    "Başka bir uygulama açıkken ya da ekran kilitliyken gelen aramanın arama sayfasının açılabilmesi için bu izin gereklidir.");
            ust.yol = new String[]{"Ayarları aç düğmesine basın", "Listede \"Dalkar\" uygulamasını bulun", "\"İzin ver\" seçeneğini açın, sonra geri dönün"};
            adimlar.add(ust);
            adimlar.add(new Adim("pil", "Pil kısıtlaması yok", T_PIL, R.drawable.ik_uyari, 0xFFB8872E,
                    "Telefon uykudayken bildirim ve aramaların gecikmeden gelmesi için uygulamanın arka planda kısıtlanmaması gerekir."));
        }
        Adim mik = new Adim("mikrofon", "Mikrofon izni", T_IZIN, R.drawable.ik_mikrofon, 0xFF3F9468,
                "Sesli ve görüntülü arama yapabilmeniz ve sesli mesaj gönderebilmeniz için mikrofon izni gereklidir.");
        mik.izinler = new String[]{Manifest.permission.RECORD_AUDIO};
        adimlar.add(mik);
        Adim kam = new Adim("kamera", "Kamera izni", T_IZIN, R.drawable.ik_kamera, 0xFFB8872E,
                "Görüntülü arama yapabilmeniz ve uygulama içinden fotoğraf çekebilmeniz için kamera izni gereklidir.");
        kam.izinler = new String[]{Manifest.permission.CAMERA};
        adimlar.add(kam);
        Adim kon = new Adim("konum", "Konum izni", T_IZIN, R.drawable.ik_konum, 0xFFC15A5A,
                "Sohbette konumunuzu paylaşabilmeniz için konum izni gereklidir.");
        kon.izinler = new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION};
        adimlar.add(kon);
        if (xiaomi()) {
            adimlar.add(miui("kilit", "Kilit ekranında görüntüle", R.drawable.ik_kilit, 0xFF7A5CC4, 10020,
                    "Telefon kilitliyken gelen aramanın ekranda açılabilmesi için bu izin gereklidir.", "Kilit ekranında görüntüle"));
            adimlar.add(miui("pencere", "Arka planda yeni pencereler", R.drawable.ik_pencere, 0xFF3F9468, 10021,
                    "Uygulama arka plandayken aramanın ve bildirimlerin açılabilmesi için bu izin gereklidir.", "Arka planda çalışırken yeni pencereler açın"));
            Adim oto = miui("oto", "Otomatik başlatma", R.drawable.ik_bildirim, MAVI, 10008,
                    "Uygulama kapalıyken bildirim ve aramaların gelebilmesi için otomatik başlatma açık olmalıdır.", "Otomatik başlatma");
            oto.yol = new String[]{"Ayarları aç düğmesine basın", "Listede \"Dalkar\" uygulamasını bulun", "Anahtarı açın, sonra geri dönün"};
            adimlar.add(oto);
            adimlar.add(miui("kisayol", "Ana ekran kısayolları", R.drawable.ik_kisayol, 0xFFB8872E, 10017,
                    "Uygulama simgesinin ana ekranda kalması ve kısayolların çalışması için bu izin gereklidir.", "Ana ekran kısayolları"));
        }
    }

    private Adim miui(String k, String ad, int ikon, int renk, int op, String aciklama, String ayarAdi) {
        Adim a = new Adim(k, ad, T_MIUI, ikon, renk, aciklama);
        a.op = op;
        a.yol = new String[]{"Ayarları aç düğmesine basın", "Açılan \"Diğer izinler\" listesinde \"" + ayarAdi + "\"", "İzin ver seçin, sonra geri dönün"};
        return a;
    }

    private static boolean xiaomi() { return Kurulum.xiaomi(); }

    private int durum(Adim a) {
        switch (a.tip) {
            case T_BILDIRIM: return Kanallar.bildirimAcik(this) ? TAMAM : EKSIK;
            case T_KAYAN: return Kanallar.kayanAcik(this) ? TAMAM : EKSIK;
            case T_USTTE:
                if (Build.VERSION.SDK_INT < 23) return YOK;
                return Settings.canDrawOverlays(this) ? TAMAM : EKSIK;
            case T_PIL: {
                if (Build.VERSION.SDK_INT < 23) return YOK;
                PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
                return pm == null || pm.isIgnoringBatteryOptimizations(getPackageName()) ? TAMAM : EKSIK;
            }
            case T_TAMEKRAN:
                if (Build.VERSION.SDK_INT < 34) return YOK;
                return getSystemService(NotificationManager.class).canUseFullScreenIntent() ? TAMAM : EKSIK;
            case T_BAGLANTI: {
                if (Build.VERSION.SDK_INT < 31) return YOK;
                int d = Kurulum.alanDurumu(this);
                if (d == 1) return TAMAM;
                // telefon bu bilgiyi vermiyorsa ya da kullanıcı iki kez ayara gidip döndüyse takılı kalmasın
                if (d < 0 || pr.getInt("ziyaret_baglanti", 0) >= 2) return TAMAM;
                return EKSIK;
            }
            case T_IZIN:
                if ("kamera".equals(a.k) && !getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) return YOK;
                if ("mikrofon".equals(a.k) && !getPackageManager().hasSystemFeature(PackageManager.FEATURE_MICROPHONE)) return YOK;
                for (String p : a.izinler) if (izinVar(p)) return TAMAM;
                return EKSIK;
            case T_MIUI:
                int m = miuiOp(a.op);
                if (m == 0) return TAMAM; // AppOpsManager.MODE_ALLOWED
                if (m == -1) return pr.getBoolean("ziyaret_" + a.k, false) ? TAMAM : EKSIK; // okunamıyorsa: ayar sayfası açılmış olmalı
                return EKSIK;
        }
        return EKSIK;
    }

    private boolean izinVar(String p) {
        return Build.VERSION.SDK_INT < 23 || checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED;
    }

    private int miuiOp(int op) { return Kurulum.miuiOp(this, op); }

    private List<Adim> eksikler() {
        List<Adim> l = new ArrayList<>();
        for (Adim a : adimlar) if (durum(a) == EKSIK) l.add(a);
        return l;
    }

    // ───────────────────────── izin isteme ─────────────────────────
    private void iste(Adim a) {
        switch (a.tip) {
            case T_BILDIRIM:
                if (Build.VERSION.SDK_INT >= 33 && !izinVar(Manifest.permission.POST_NOTIFICATIONS) && sorulabilir(Manifest.permission.POST_NOTIFICATIONS)) {
                    sor(new String[]{Manifest.permission.POST_NOTIFICATIONS});
                } else bildirimAyarlari(null);
                break;
            case T_KAYAN:
                if (!Kanallar.bildirimAcik(this)) { iste(adimlar.get(0)); break; }
                bildirimAyarlari(dusukKanal());
                break;
            case T_IZIN:
                boolean sorulur = false;
                for (String p : a.izinler) if (sorulabilir(p)) sorulur = true;
                if (sorulur) sor(a.izinler);
                else {
                    uygulamaAyarlari();
                    Toast.makeText(this, "İzinler → " + a.ad.replace(" izni", "") + " → İzin ver", Toast.LENGTH_LONG).show();
                }
                break;
            case T_USTTE:
                try {
                    startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
                } catch (Exception e) { uygulamaAyarlari(); }
                break;
            case T_PIL:
                try {
                    // telefonun kendi penceresi: "Uygulamanın arka planda her zaman çalışmasına izin verilsin mi?"
                    startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName())));
                } catch (Exception e) {
                    try { startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); } catch (Exception e2) { uygulamaAyarlari(); }
                }
                break;
            case T_TAMEKRAN:
                try {
                    startActivity(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + getPackageName())));
                } catch (Exception e) { uygulamaAyarlari(); }
                break;
            case T_BAGLANTI:
                pr.edit().putInt("ziyaret_baglanti", pr.getInt("ziyaret_baglanti", 0) + 1).apply();
                try {
                    startActivity(new Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, Uri.parse("package:" + getPackageName())));
                } catch (Exception e) { uygulamaAyarlari(); }
                break;
            case T_MIUI:
                pr.edit().putBoolean("ziyaret_" + a.k, true).apply();
                if ("oto".equals(a.k)) otoBaslatmaAyarlari(); else miuiAyarlari();
                break;
        }
    }

    /** Daha önce hiç sorulmadıysa ya da sistem yeniden sormaya izin veriyorsa true. */
    private boolean sorulabilir(String p) {
        if (Build.VERSION.SDK_INT < 23) return false;
        return !pr.getBoolean("soruldu_" + p, false) || shouldShowRequestPermissionRationale(p);
    }

    private void sor(String[] izinler) {
        SharedPreferences.Editor e = pr.edit();
        for (String p : izinler) e.putBoolean("soruldu_" + p, true);
        e.apply();
        if (Build.VERSION.SDK_INT >= 23) requestPermissions(izinler, KOD);
    }

    @Override
    public void onRequestPermissionsResult(int kod, String[] izinler, int[] sonuc) {
        super.onRequestPermissionsResult(kod, izinler, sonuc);
        ciz();
        if (sayfa > 0 && sayfa <= adimlar.size() && durum(adimlar.get(sayfa - 1)) == TAMAM) h.postDelayed(this::sonraki, 450);
    }

    private String dusukKanal() {
        if (Build.VERSION.SDK_INT < 26) return null;
        NotificationManager nm = getSystemService(NotificationManager.class);
        for (String id : new String[]{Kanallar.MESAJ, Kanallar.ARAMA}) {
            NotificationChannel k = nm.getNotificationChannel(id);
            if (k != null && k.getImportance() < NotificationManager.IMPORTANCE_HIGH) return id;
        }
        return null;
    }

    private void bildirimAyarlari(String kanal) {
        try {
            Intent i;
            if (Build.VERSION.SDK_INT >= 26 && kanal != null) {
                i = new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())
                        .putExtra(Settings.EXTRA_CHANNEL_ID, kanal);
            } else if (Build.VERSION.SDK_INT >= 26) {
                i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            } else {
                i = new Intent("android.settings.APP_NOTIFICATION_SETTINGS")
                        .putExtra("app_package", getPackageName()).putExtra("app_uid", getApplicationInfo().uid);
            }
            startActivity(i);
        } catch (Exception e) { uygulamaAyarlari(); }
    }

    private void uygulamaAyarlari() {
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
        } catch (Exception ignored) {}
    }

    /** Xiaomi "Otomatik başlatma" sayfası; açılamazsa "Diğer izinler". */
    private void otoBaslatmaAyarlari() {
        String[][] hedef = {
                {"com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"},
                {"com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartDetailManagementActivity"},
        };
        for (String[] t : hedef) {
            try {
                Intent i = new Intent();
                i.setClassName(t[0], t[1]);
                i.putExtra("package_name", getPackageName());
                i.putExtra("pkg_name", getPackageName());
                startActivity(i);
                return;
            } catch (Exception ignored) {}
        }
        miuiAyarlari();
    }

    /** Xiaomi "Diğer izinler" sayfası; açılamazsa uygulama bilgileri. */
    private void miuiAyarlari() {
        String[][] hedef = {
                {"com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity"},
                {"com.miui.securitycenter", "com.miui.permcenter.permissions.AppPermissionsEditorActivity"},
        };
        for (String[] t : hedef) {
            try {
                Intent i = new Intent("miui.intent.action.APP_PERM_EDITOR");
                i.setClassName(t[0], t[1]);
                i.putExtra("extra_pkgname", getPackageName());
                startActivity(i);
                return;
            } catch (Exception ignored) {}
        }
        try {
            Intent i = new Intent("miui.intent.action.APP_PERM_EDITOR");
            i.putExtra("extra_pkgname", getPackageName());
            startActivity(i);
            return;
        } catch (Exception ignored) {}
        uygulamaAyarlari();
        Toast.makeText(this, "Diğer izinler bölümünü açın", Toast.LENGTH_LONG).show();
    }

    // ───────────────────────── gezinme ─────────────────────────
    private void sonraki() {
        int son = adimlar.size() + 1;
        if (sadeceEksik) {
            int yeni = son;
            for (Adim a : eksikler()) { int i = adimlar.indexOf(a) + 1; if (i > sayfa) { yeni = i; break; } }
            sayfa = yeni;
        } else sayfa = Math.min(son, sayfa + 1);
        ciz();
    }

    private void ileriBasildi() {
        if (sayfa > 0 && sayfa <= adimlar.size()) {
            Adim a = adimlar.get(sayfa - 1);
            // izin verilmemiş sayfada "İleri": önce telefonun izin penceresi açılır
            if (durum(a) == EKSIK && (a.tip == T_IZIN || a.tip == T_BILDIRIM)) {
                boolean ilk = a.tip == T_BILDIRIM ? (Build.VERSION.SDK_INT >= 33 && !pr.getBoolean("soruldu_" + Manifest.permission.POST_NOTIFICATIONS, false))
                        : !pr.getBoolean("soruldu_" + a.izinler[0], false);
                if (ilk) { iste(a); return; }
            }
        }
        sonraki();
    }

    private void geriBasildi() {
        int ilk = sadeceEksik ? 1 : 0;
        if (sayfa > ilk) { sayfa--; ciz(); }
    }

    @Override
    public void onBackPressed() {
        if (sayfa > (sadeceEksik ? 1 : 0)) geriBasildi();
        else super.onBackPressed();
    }

    private void uygulamayiAc() {
        try {
            org.json.JSONObject d = Kayit.durum(this);
            StringBuilder ek = new StringBuilder();
            for (Adim a : eksikler()) ek.append(a.k).append(' ');
            d.put("eksik", ek.toString().trim());
            Kayit.yaz(this, "kurulum-bitti", d);
        } catch (Throwable ignored) {}
        pr.edit().putBoolean("kurulum", true).apply();
        gosteriliyor = false;
        launchTwa();
    }

    // ───────────────────────── arayüz ─────────────────────────
    private int dp(float v) { return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()); }

    private GradientDrawable sekil(int renk, float yaricap, int cizgi, int cizgiRenk) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(renk); g.setCornerRadius(dp(yaricap));
        if (cizgi > 0) g.setStroke(dp(cizgi), cizgiRenk);
        return g;
    }

    private static int saydam(int renk, int alfa) { return (renk & 0x00FFFFFF) | (alfa << 24); }

    private TextView yazi(String s, float sp, int renk, boolean kalin) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTextColor(renk);
        t.setGravity(Gravity.CENTER);
        t.setLineSpacing(0, 1.25f);
        if (kalin) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private ImageView ikon(int res, int renk, int boy) {
        ImageView i = new ImageView(this);
        i.setImageResource(res); i.setColorFilter(renk);
        i.setLayoutParams(new LinearLayout.LayoutParams(dp(boy), dp(boy)));
        return i;
    }

    private LinearLayout.LayoutParams lp(int w, int hh, int ust) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, hh);
        p.topMargin = dp(ust); p.gravity = Gravity.CENTER_HORIZONTAL;
        return p;
    }

    private TextView dugme(String s, int renk, int yaziRenk, View.OnClickListener l) {
        TextView t = yazi(s, 15.5f, yaziRenk, true);
        t.setBackground(sekil(renk, 14, 0, 0));
        t.setPadding(dp(34), dp(15), dp(34), dp(15));
        t.setOnClickListener(l);
        return t;
    }

    private void arayuzKur() {
        getWindow().setStatusBarColor(ARKA);
        getWindow().setNavigationBarColor(ARKA);
        kok = new LinearLayout(this);
        kok.setOrientation(LinearLayout.VERTICAL);
        kok.setBackgroundColor(ARKA);
        kok.setOnApplyWindowInsetsListener((v, ins) -> {
            int ust, alt;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets s = ins.getInsets(WindowInsets.Type.systemBars());
                ust = s.top; alt = s.bottom;
            } else { ust = ins.getSystemWindowInsetTop(); alt = ins.getSystemWindowInsetBottom(); }
            v.setPadding(0, ust, 0, alt);
            return ins;
        });

        SpannableString baslik = new SpannableString("DalkarApp");
        baslik.setSpan(new ForegroundColorSpan(MAVI), 6, 9, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView ust = yazi("", 21, YAZI, true);
        ust.setText(baslik);
        ust.setLetterSpacing(0.03f);
        ust.setPadding(0, dp(16), 0, 0);
        kok.addView(ust, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView kay = new ScrollView(this);
        kay.setFillViewport(true);
        FrameLayout sar = new FrameLayout(this);
        orta = new LinearLayout(this);
        orta.setOrientation(LinearLayout.VERTICAL);
        orta.setGravity(Gravity.CENTER_HORIZONTAL);
        orta.setPadding(dp(26), dp(24), dp(26), dp(10));
        FrameLayout.LayoutParams op = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        sar.addView(orta, op);
        kay.addView(sar, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        kok.addView(kay, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout alt = new LinearLayout(this);
        alt.setOrientation(LinearLayout.HORIZONTAL);
        alt.setGravity(Gravity.CENTER_VERTICAL);
        alt.setPadding(dp(20), dp(14), dp(20), dp(18));
        geriYer = new FrameLayout(this);
        alt.addView(geriYer, new LinearLayout.LayoutParams(dp(130), dp(54)));
        noktalar = new LinearLayout(this);
        noktalar.setGravity(Gravity.CENTER);
        alt.addView(noktalar, new LinearLayout.LayoutParams(0, dp(54), 1f));
        ileriYer = new FrameLayout(this);
        alt.addView(ileriYer, new LinearLayout.LayoutParams(dp(130), dp(54)));
        kok.addView(alt, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(kok);
    }

    private void ciz() {
        if (orta == null) return;
        orta.removeAllViews();
        int son = adimlar.size() + 1;
        if (sayfa == 0) hosgeldinCiz();
        else if (sayfa < son) adimCiz(adimlar.get(sayfa - 1));
        else sonCiz();

        // alt çubuk: sol altta geri oku, sağ altta İleri
        geriYer.removeAllViews();
        if (sayfa > (sadeceEksik ? 1 : 0)) {
            FrameLayout g = new FrameLayout(this);
            g.setBackground(sekil(0xFF1B2029, 27, 0, 0));
            ImageView gi = ikon(R.drawable.ik_geri, 0xFFE4E6EA, 24);
            g.addView(gi, new FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER));
            g.setOnClickListener(v -> geriBasildi());
            geriYer.addView(g, new FrameLayout.LayoutParams(dp(54), dp(54), Gravity.START | Gravity.CENTER_VERTICAL));
        }
        ileriYer.removeAllViews();
        if (sayfa < son) {
            LinearLayout il = new LinearLayout(this);
            il.setGravity(Gravity.CENTER);
            il.setBackground(sekil(0xFFE8ECF2, 27, 0, 0));
            il.setPadding(dp(24), 0, dp(20), 0);
            TextView t = yazi("İleri", 15.5f, ARKA, true);
            il.addView(t);
            ImageView ii = ikon(R.drawable.ik_ileri, ARKA, 22);
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(22), dp(22));
            ip.leftMargin = dp(8);
            il.addView(ii, ip);
            il.setOnClickListener(v -> ileriBasildi());
            ileriYer.addView(il, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(54), Gravity.END | Gravity.CENTER_VERTICAL));
        }
        noktalar.removeAllViews();
        for (int i = 0; i <= son; i++) {
            View n = new View(this);
            n.setBackground(sekil(i == sayfa ? 0xFFE8ECF2 : 0xFF2A303C, 4, 0, 0));
            LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(dp(i == sayfa ? 16 : 6), dp(6));
            np.leftMargin = dp(2.5f); np.rightMargin = dp(2.5f);
            noktalar.addView(n, np);
        }
    }

    private void hosgeldinCiz() {
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo);
        orta.addView(logo, lp(dp(110), dp(110), 0));
        orta.addView(yazi("DalkarApp kurulum ekranına hoş geldiniz", 22, YAZI, true), lp(-1, -2, 22));
        orta.addView(yazi("Kurulumu tamamlayarak DalkarApp sistemini kullanabilirsiniz.", 14.5f, IKINCIL, false), lp(-1, -2, 12));
        orta.addView(yazi("Sonraki sayfalarda uygulamanın çalışması için gereken izinler tek tek istenecektir.", 12.5f, SOLUK, false), lp(-1, -2, 22));
    }

    private void adimCiz(Adim a) {
        int d = durum(a);
        TextView ad = yazi(("ADIM " + sayfa + " / " + adimlar.size()), 11.5f, SOLUK, true);
        ad.setLetterSpacing(0.12f);
        orta.addView(ad, lp(-2, -2, 0));

        FrameLayout daire = new FrameLayout(this);
        daire.setBackground(sekil(saydam(a.renk, 0x22), 56, 2, saydam(a.renk, 0x55)));
        daire.addView(ikon(a.ikon, a.renk, 52), new FrameLayout.LayoutParams(dp(52), dp(52), Gravity.CENTER));
        orta.addView(daire, lp(dp(112), dp(112), 18));

        orta.addView(yazi(a.ad, 22, YAZI, true), lp(-1, -2, 22));
        orta.addView(yazi(a.aciklama, 14, IKINCIL, false), lp(-1, -2, 12));

        if (d == TAMAM) {
            LinearLayout ok = new LinearLayout(this);
            ok.setGravity(Gravity.CENTER);
            ok.setBackground(sekil(YESIL_ARKA, 12, 0, 0));
            ok.setPadding(dp(20), dp(12), dp(20), dp(12));
            ok.addView(ikon(R.drawable.ik_tamam, YESIL, 18));
            TextView t = yazi(a.tip == T_IZIN || a.tip == T_BILDIRIM ? "İzin verildi" : "Açık", 14.5f, YESIL, true);
            t.setPadding(dp(8), 0, 0, 0);
            ok.addView(t);
            orta.addView(ok, lp(-2, -2, 26));
            return;
        }
        if (d == YOK) {
            orta.addView(yazi("Bu cihazda bulunmuyor; bu adım atlanabilir.", 13, 0xFF717B8A, false), lp(-1, -2, 26));
            return;
        }
        if (a.yol != null) {
            LinearLayout kart = new LinearLayout(this);
            kart.setOrientation(LinearLayout.VERTICAL);
            kart.setBackground(sekil(KART, 14, 1, CIZGI));
            kart.setPadding(dp(16), dp(14), dp(16), dp(14));
            for (int i = 0; i < a.yol.length; i++) {
                LinearLayout s = new LinearLayout(this);
                s.setGravity(Gravity.CENTER_VERTICAL);
                TextView no = yazi(String.valueOf(i + 1), 11, a.renk, true);
                no.setBackground(sekil(saydam(a.renk, 0x33), 10, 0, 0));
                s.addView(no, new LinearLayout.LayoutParams(dp(20), dp(20)));
                TextView t = yazi(a.yol[i], 13.5f, i == a.yol.length - 1 ? YAZI : 0xFFC6CBD3, true);
                t.setGravity(Gravity.START);
                LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
                tp.leftMargin = dp(10);
                s.addView(t, tp);
                LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
                sp.topMargin = i == 0 ? 0 : dp(8);
                kart.addView(s, sp);
            }
            orta.addView(kart, lp(-1, -2, 20));
        }
        boolean ayardan = a.tip == T_KAYAN || a.tip == T_MIUI || a.tip == T_TAMEKRAN || a.tip == T_USTTE || a.tip == T_BAGLANTI
                || (a.tip == T_IZIN && !sorulabilir(a.izinler[0]) && pr.getBoolean("soruldu_" + a.izinler[0], false))
                || (a.tip == T_BILDIRIM && (Build.VERSION.SDK_INT < 33 || (!sorulabilir(Manifest.permission.POST_NOTIFICATIONS))));
        TextView b = dugme(ayardan ? "Ayarları aç" : "İzin ver", a.renk, Color.WHITE, v -> iste(a));
        orta.addView(b, lp(-2, -2, 22));
        if (ayardan && (a.tip == T_IZIN || a.tip == T_BILDIRIM)) {
            orta.addView(yazi("Telefon izin penceresini bir daha göstermiyor. Açılan sayfada " + (a.tip == T_BILDIRIM ? "Bildirimler" : "İzinler → " + a.ad.replace(" izni", "")) + " → İzin ver seçip geri dönün.", 12.5f, IKINCIL, false), lp(-1, -2, 14));
        }
    }

    private void sonCiz() {
        List<Adim> e = eksikler();
        FrameLayout daire = new FrameLayout(this);
        boolean tamam = e.isEmpty();
        daire.setBackground(sekil(tamam ? YESIL_ARKA : KIRMIZI_ARKA, 56, 0, 0));
        daire.addView(ikon(tamam ? R.drawable.ik_tamam : R.drawable.ik_uyari, tamam ? YESIL : KIRMIZI, 54), new FrameLayout.LayoutParams(dp(54), dp(54), Gravity.CENTER));
        orta.addView(daire, lp(dp(112), dp(112), 0));
        if (tamam) {
            orta.addView(yazi("Kurulum tamamlandı", 22, YAZI, true), lp(-1, -2, 22));
            orta.addView(yazi("Tüm izinler verildi. DalkarApp sistemini kullanmaya başlayabilirsiniz.", 14, IKINCIL, false), lp(-1, -2, 12));
            orta.addView(dugme("Uygulamayı aç", MAVI, Color.WHITE, v -> uygulamayiAc()), lp(-2, -2, 26));
            return;
        }
        orta.addView(yazi("Tüm izinler verilmedi", 20, YAZI, true), lp(-1, -2, 22));
        orta.addView(yazi("Lütfen izin verilmeyen öğelere izin veriniz. Tüm izinler verilmeden uygulama açılmaz.", 14, IKINCIL, false), lp(-1, -2, 12));
        for (Adim a : e) {
            LinearLayout s = new LinearLayout(this);
            s.setGravity(Gravity.CENTER_VERTICAL);
            s.setBackground(sekil(KART, 12, 1, saydam(0xFFC15A5A, 0x55)));
            s.setPadding(dp(14), dp(13), dp(14), dp(13));
            s.addView(ikon(a.ikon, a.renk, 22));
            TextView t = yazi(a.ad.replace(" izni", ""), 14.5f, YAZI, true);
            t.setGravity(Gravity.START);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
            tp.leftMargin = dp(12);
            s.addView(t, tp);
            s.addView(yazi("İzin ver ›", 12.5f, KIRMIZI, true));
            s.setOnClickListener(v -> { sayfa = adimlar.indexOf(a) + 1; ciz(); });
            LinearLayout.LayoutParams sp = lp(-1, -2, 8);
            orta.addView(s, sp);
        }
    }
}
