package com.dalkardemircelik.app;

import android.animation.ObjectAnimator;
import android.app.Activity;
import android.app.KeyguardManager;
import android.app.NotificationManager;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.service.notification.StatusBarNotification;
import android.text.InputType;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * WhatsApp gibi gelen arama ekranı: telefon kilitliyken de ekranı açar.
 * Düğmeler yukarı kaydırılır: Reddet · Kabul etmek için yukarı kaydır · Mesaj gönder.
 */
public class AramaActivity extends Activity {

    private static final int ARKA_UST = 0xFF0B141A, ARKA_ALT = 0xFF0D1016, YAZI = 0xFFF2F3F5, IKINCIL = 0xFFAEB7BF,
            KIRMIZI = 0xFFEA0038, KIRMIZI_ACIK = 0xFFF48FA6, YESIL = 0xFF1DAA61, YESIL_ACIK = 0xFF5FD394,
            GRI = 0xFF2A3036, GRI_ACIK = 0xFF465058, MAVI = 0xFF2C5A96, KART = 0xFF1B2329;
    private static final String SITE = "https://dalkarapp.vercel.app/";
    private static final String[] HAZIR = {
            "Şu anda konuşamıyorum.",
            "Seni sonra ararım.",
            "Yoldayım, sonra konuşalım.",
            "Müsait değilim, mesaj atar mısın?"
    };

    private final Handler h = new Handler(Looper.getMainLooper());
    private TextView ad, alt;
    private ImageView foto, yanitIkon;
    private FrameLayout kok;
    private View yesil, kirmizi, gri, sayfa;
    private final ImageView[] oklar = new ImageView[4];
    private int yok = 0, okAdim = 0;
    private ObjectAnimator zip;
    private boolean bitti = false, surukleniyor = false, kuruldu = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ekranUstunde();
        Kayit.yaz(this, "arama-ekrani");
        if (Cagri.reddet == null || Cagri.yanitla == null) { finish(); return; }
        kur();
        doldur();
        // kayan bildirimdeki "Yanıtla" ile gelindiyse ekran gösterilmeden hemen yanıtlanır
        if ("yanitla".equals(getIntent().getStringExtra("eylem"))) kok.setVisibility(View.INVISIBLE);
        h.postDelayed(denetle, 1500);
        h.postDelayed(this::finish, 90_000); // en fazla 1,5 dakika
        h.postDelayed(ziplat, 900);
        h.post(okAnim);
        eylemVarsa(getIntent());
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        yok = 0;
        doldur();
        eylemVarsa(i);
    }

    /** Arama kartındaki "Yanıtla" bu ekrana yönlendirilir: hemen yanıtlanır. */
    private void eylemVarsa(Intent i) {
        if (i != null && "yanitla".equals(i.getStringExtra("eylem"))) {
            i.removeExtra("eylem");
            h.post(this::yanitla);
        }
    }

    @Override
    protected void onDestroy() {
        h.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private void ekranUstunde() {
        Window w = getWindow();
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            w.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
        w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        w.setStatusBarColor(ARKA_UST);
        w.setNavigationBarColor(ARKA_ALT);
    }

    /** Arama bildirimi kalktıysa (arayan kapattı, başka yerden cevaplandı) ekranı kapat. */
    private final Runnable denetle = new Runnable() {
        @Override public void run() {
            if (bitti) return;
            if (bildirimVar()) yok = 0; else yok++;
            if (yok >= 3 && sayfa == null) { finish(); return; }
            h.postDelayed(this, 1000);
        }
    };

    private boolean bildirimVar() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            for (StatusBarNotification s : nm.getActiveNotifications()) {
                if (s.getId() == Cagri.id && eq(s.getTag(), Cagri.tag)) return true;
            }
            return false;
        } catch (Throwable t) {
            return true;
        }
    }

    private static boolean eq(String a, String b) { return a == null ? b == null : a.equals(b); }

    private void zilSustur() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            nm.cancel(Cagri.tag, Cagri.id);
        } catch (Throwable ignored) {}
    }

    // ───────────────────────── eylemler ─────────────────────────
    private void reddet() {
        if (bitti) return;
        bitti = true;
        Cagri.gonder(this, Cagri.reddet);
        zilSustur();
        finish();
    }

    private void yanitla() {
        if (bitti) return;
        kilidiAc(() -> {
            if (bitti) return;
            bitti = true;
            Cagri.gonder(this, Cagri.yanitla);
            zilSustur();
            h.postDelayed(this::finish, 600);
        });
    }

    /** Aramayı reddeder, uygulamayı açıp arayana seçilen mesajı gönderir. */
    private void mesajGonder(String metin) {
        if (bitti) return;
        bitti = true;
        Cagri.gonder(this, Cagri.reddet);
        zilSustur();
        String url = SITE + "?" + (Cagri.kisi.isEmpty() ? "" : "sohbet=" + Uri.encode(Cagri.kisi) + "&") + "hizli=" + Uri.encode(metin);
        kilidiAc(() -> {
            try {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url), this, KurulumActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } catch (Throwable ignored) {}
            h.postDelayed(this::finish, 400);
        });
    }

    /** Şifreli kilitte önce parmak izi / şifre istenir. */
    private void kilidiAc(Runnable sonra) {
        KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && km != null && km.isKeyguardLocked()) {
            km.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
                @Override public void onDismissSucceeded() { sonra.run(); }
            });
        } else sonra.run();
    }

    @Override
    public void onBackPressed() {
        if (sayfa != null) { sayfaKapat(); return; }
        finish(); // arama bildirimde çalmaya devam eder
    }

    // ───────────────────────── görünüm ─────────────────────────
    private void kur() {
        kok = new FrameLayout(this);
        kok.setFitsSystemWindows(true); // Android 15 kenardan kenara: düğmeler gezinme çubuğunun altında kalmasın
        kok.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{ARKA_UST, ARKA_ALT}));

        // üst: ad + "DalkarApp sesli arama"
        LinearLayout ust = new LinearLayout(this);
        ust.setOrientation(LinearLayout.VERTICAL);
        ust.setGravity(Gravity.CENTER_HORIZONTAL);
        ad = new TextView(this);
        ad.setTextColor(YAZI);
        ad.setTextSize(30);
        ad.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        ad.setGravity(Gravity.CENTER);
        ad.setMaxLines(2);
        ad.setPadding(dp(24), 0, dp(24), 0);
        ust.addView(ad, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout satir = new LinearLayout(this);
        satir.setOrientation(LinearLayout.HORIZONTAL);
        satir.setGravity(Gravity.CENTER);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        satir.addView(logo, new LinearLayout.LayoutParams(dp(18), dp(18)));
        alt = new TextView(this);
        alt.setTextColor(IKINCIL);
        alt.setTextSize(15);
        alt.setGravity(Gravity.CENTER);
        alt.setPadding(dp(6), 0, 0, 0);
        satir.addView(alt, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.topMargin = dp(8);
        ust.addView(satir, sp);
        FrameLayout.LayoutParams up = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        up.topMargin = dp(96);
        kok.addView(ust, up);

        // orta: fotoğraf
        foto = new ImageView(this);
        foto.setScaleType(ImageView.ScaleType.CENTER_CROP);
        FrameLayout.LayoutParams fp = new FrameLayout.LayoutParams(dp(200), dp(200), Gravity.CENTER);
        fp.bottomMargin = dp(40);
        kok.addView(foto, fp);

        // alt: üç düğme (yukarı kaydırılır)
        LinearLayout dugmeler = new LinearLayout(this);
        dugmeler.setOrientation(LinearLayout.HORIZONTAL);
        dugmeler.setGravity(Gravity.BOTTOM);
        dugmeler.setClipChildren(false);
        dugmeler.setClipToPadding(false);
        kirmizi = sutun(dugmeler, KIRMIZI, KIRMIZI_ACIK, R.drawable.ik_kapat_dolu, "Reddet", 0);
        yesil = sutun(dugmeler, YESIL, YESIL_ACIK, R.drawable.ik_arama_dolu, "Kabul etmek için\nyukarı kaydır", 1);
        gri = sutun(dugmeler, GRI, GRI_ACIK, R.drawable.ik_mesaj_dolu, "Mesaj gönder", 2);
        FrameLayout.LayoutParams ap = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        ap.bottomMargin = dp(44);
        kok.setClipChildren(false);
        kok.addView(dugmeler, ap);

        // yeşil düğmenin üstünde yukarı oklar (WhatsApp gibi sırayla yanar)
        LinearLayout ok = new LinearLayout(this);
        ok.setOrientation(LinearLayout.VERTICAL);
        ok.setGravity(Gravity.CENTER_HORIZONTAL);
        for (int i = 0; i < 4; i++) {
            ImageView iv = new ImageView(this);
            iv.setImageResource(R.drawable.ik_yukari);
            iv.setColorFilter(IKINCIL);
            iv.setAlpha(0.15f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(20), dp(14));
            lp.topMargin = i == 0 ? 0 : -dp(2);
            ok.addView(iv, lp);
            oklar[3 - i] = iv; // en alttaki ilk yanar
        }
        FrameLayout.LayoutParams op = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        op.bottomMargin = dp(44 + 116);
        kok.addView(ok, op);

        setContentView(kok);
        kuruldu = true;
    }

    /** Bir düğme sütunu: daire + altında ortalanmış yazı. tip: 0 reddet, 1 yanıtla, 2 mesaj */
    private View sutun(LinearLayout ana, int renk, int basili, int ikon, String yazi, int tip) {
        LinearLayout k = new LinearLayout(this);
        k.setOrientation(LinearLayout.VERTICAL);
        k.setGravity(Gravity.CENTER_HORIZONTAL);
        k.setClipChildren(false);
        k.setClipToPadding(false);

        FrameLayout daire = new FrameLayout(this);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(renk);
        daire.setBackground(g);
        daire.setElevation(dp(4));
        ImageView iv = new ImageView(this);
        iv.setImageResource(ikon);
        iv.setColorFilter(Color.WHITE);
        daire.addView(iv, new FrameLayout.LayoutParams(dp(30), dp(30), Gravity.CENTER));
        if (tip == 1) yanitIkon = iv;
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(64), dp(64));
        dlp.gravity = Gravity.CENTER_HORIZONTAL;
        k.addView(daire, dlp);

        TextView t = new TextView(this);
        t.setText(yazi);
        t.setTextColor(IKINCIL);
        t.setTextSize(13);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(4), dp(10), dp(4), 0);
        k.addView(t, new LinearLayout.LayoutParams(-1, -2));

        daire.setOnTouchListener(new Kaydir(daire, g, renk, basili, tip));
        ana.addView(k, new LinearLayout.LayoutParams(0, -2, 1));
        return daire;
    }

    /** Yukarı kaydırma: yeterince kaydırılırsa eylem; dokunma: Reddet ve Mesaj'da eylem, Yanıtla'da ipucu. */
    private class Kaydir implements View.OnTouchListener {
        final View v; final GradientDrawable g; final int renk, basili, tip;
        float y0; long t0;
        Kaydir(View v, GradientDrawable g, int renk, int basili, int tip) { this.v = v; this.g = g; this.renk = renk; this.basili = basili; this.tip = tip; }

        @Override public boolean onTouch(View view, MotionEvent e) {
            if (bitti) return true;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    y0 = e.getRawY(); t0 = SystemClock.uptimeMillis();
                    surukleniyor = true;
                    v.animate().cancel();
                    if (zip != null) zip.cancel();
                    v.setTranslationY(0);
                    g.setColor(basili);
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dy = Math.min(0, e.getRawY() - y0);
                    v.setTranslationY(Math.max(dy, -dp(240)));
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    surukleniyor = false;
                    float dy = e.getRawY() - y0;
                    boolean dokunma = Math.abs(dy) < dp(12) && SystemClock.uptimeMillis() - t0 < 350;
                    boolean yeter = -dy > dp(110);
                    if (e.getActionMasked() == MotionEvent.ACTION_UP && (yeter || (dokunma && tip != 1))) {
                        g.setColor(renk);
                        if (tip == 0) reddet();
                        else if (tip == 1) yanitla();
                        else { geriDon(); sayfaAc(); }
                    } else {
                        g.setColor(renk);
                        geriDon();
                        if (dokunma && tip == 1) ipucu();
                    }
                    return true;
                }
            }
            return false;
        }

        void geriDon() { v.animate().translationY(0).setDuration(220).start(); }
    }

    /** Yeşil düğme ara ara zıplar (WhatsApp gibi). */
    private final Runnable ziplat = new Runnable() {
        @Override public void run() {
            if (bitti || yesil == null) return;
            if (!surukleniyor && yesil.getTranslationY() == 0) {
                zip = ObjectAnimator.ofFloat(yesil, View.TRANSLATION_Y, 0, -dp(16), 0, -dp(6), 0);
                zip.setDuration(900);
                zip.start();
            }
            h.postDelayed(this, 2200);
        }
    };

    private final Runnable okAnim = new Runnable() {
        @Override public void run() {
            if (bitti) return;
            for (int i = 0; i < 4; i++) {
                int fark = (okAdim - i + 6) % 6;
                oklar[i].setAlpha(fark == 0 ? 0.95f : fark == 1 ? 0.55f : fark == 2 ? 0.3f : 0.12f);
            }
            okAdim = (okAdim + 1) % 6;
            h.postDelayed(this, 170);
        }
    };

    private void ipucu() {
        ObjectAnimator a = ObjectAnimator.ofFloat(yesil, View.TRANSLATION_Y, 0, -dp(34), 0);
        a.setDuration(500);
        a.start();
    }

    // ───────────────────────── mesaj gönder sayfası ─────────────────────────
    private void sayfaAc() {
        if (sayfa != null) return;
        FrameLayout perde = new FrameLayout(this);
        perde.setBackgroundColor(0x99000000);
        perde.setOnClickListener(v -> sayfaKapat());

        LinearLayout kart = new LinearLayout(this);
        kart.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable kg = new GradientDrawable();
        kg.setColor(KART);
        float r = dp(22);
        kg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        kart.setBackground(kg);
        kart.setPadding(dp(8), dp(10), dp(8), dp(18));
        kart.setClickable(true);

        View tutamak = new View(this);
        GradientDrawable tg = new GradientDrawable();
        tg.setColor(0xFF4A535B);
        tg.setCornerRadius(dp(3));
        tutamak.setBackground(tg);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(dp(40), dp(5));
        tp.gravity = Gravity.CENTER_HORIZONTAL;
        tp.bottomMargin = dp(12);
        kart.addView(tutamak, tp);

        for (String m : HAZIR) kart.addView(secenek(m, v -> mesajGonder(m)));
        kart.addView(secenek("Özel mesaj yaz…", v -> ozelMesaj(kart)));

        FrameLayout.LayoutParams kp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        perde.addView(kart, kp);
        kok.addView(perde, new FrameLayout.LayoutParams(-1, -1));
        sayfa = perde;
        kart.setTranslationY(dp(400));
        kart.animate().translationY(0).setDuration(220).start();
    }

    private TextView secenek(String metin, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(metin);
        t.setTextColor(YAZI);
        t.setTextSize(16.5f);
        t.setPadding(dp(18), dp(15), dp(18), dp(15));
        t.setOnClickListener(l);
        t.setBackgroundResource(tiklamaArka());
        return t;
    }

    private int tiklamaArka() {
        android.util.TypedValue tv = new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        return tv.resourceId;
    }

    private void ozelMesaj(LinearLayout kart) {
        kart.removeAllViews();
        TextView bas = new TextView(this);
        bas.setText("Mesajınız");
        bas.setTextColor(IKINCIL);
        bas.setTextSize(13);
        bas.setPadding(dp(14), dp(4), dp(14), dp(8));
        kart.addView(bas);
        LinearLayout satir = new LinearLayout(this);
        satir.setOrientation(LinearLayout.HORIZONTAL);
        satir.setGravity(Gravity.CENTER_VERTICAL);
        satir.setPadding(dp(8), 0, dp(8), 0);
        EditText e = new EditText(this);
        e.setTextColor(YAZI);
        e.setHintTextColor(0xFF6B757E);
        e.setHint("Mesaj yazın");
        e.setTextSize(16);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        e.setMaxLines(4);
        e.setImeOptions(EditorInfo.IME_ACTION_SEND);
        GradientDrawable eg = new GradientDrawable();
        eg.setColor(0xFF232C33);
        eg.setCornerRadius(dp(22));
        e.setBackground(eg);
        e.setPadding(dp(16), dp(11), dp(16), dp(11));
        satir.addView(e, new LinearLayout.LayoutParams(0, -2, 1));
        FrameLayout gonder = new FrameLayout(this);
        GradientDrawable gg = new GradientDrawable();
        gg.setShape(GradientDrawable.OVAL);
        gg.setColor(YESIL);
        gonder.setBackground(gg);
        ImageView ok = new ImageView(this);
        ok.setImageResource(R.drawable.ik_ileri);
        ok.setColorFilter(Color.WHITE);
        gonder.addView(ok, new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(dp(46), dp(46));
        gp.leftMargin = dp(8);
        satir.addView(gonder, gp);
        kart.addView(satir);
        View.OnClickListener yolla = v -> {
            String m = e.getText().toString().trim();
            if (!m.isEmpty()) mesajGonder(m);
        };
        gonder.setOnClickListener(yolla);
        e.setOnEditorActionListener((v, a, ev) -> { yolla.onClick(v); return true; });
        e.requestFocus();
        h.postDelayed(() -> {
            InputMethodManager im = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (im != null) im.showSoftInput(e, InputMethodManager.SHOW_IMPLICIT);
        }, 150);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }

    private void sayfaKapat() {
        if (sayfa == null) return;
        View s = sayfa;
        sayfa = null;
        kok.removeView(s);
    }

    private void doldur() {
        if (!kuruldu) return;
        ad.setText(Cagri.ad);
        alt.setText(Cagri.video ? "DalkarApp görüntülü arama" : "DalkarApp sesli arama");
        if (yanitIkon != null) yanitIkon.setImageResource(Cagri.video ? R.drawable.ik_video_dolu : R.drawable.ik_arama_dolu);
        Bitmap b = Cagri.foto;
        foto.setImageBitmap(b != null ? b : harf(Cagri.ad)); // site fotoğrafı zaten yuvarlak (köşede logo)
    }

    private Bitmap harf(String ad) {
        int s = dp(200);
        Bitmap o = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(o);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(MAVI);
        c.drawCircle(s / 2f, s / 2f, s / 2f, p);
        p.setColor(Color.WHITE);
        p.setTextSize(s * 0.42f);
        p.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        p.setTextAlign(Paint.Align.CENTER);
        String ilk = ad == null || ad.trim().isEmpty() ? "?" : ad.trim().substring(0, 1).toUpperCase(new java.util.Locale("tr"));
        c.drawText(ilk, s / 2f, s / 2f - (p.descent() + p.ascent()) / 2f, p);
        return o;
    }

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
