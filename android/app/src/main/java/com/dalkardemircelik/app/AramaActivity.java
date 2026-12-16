package com.dalkardemircelik.app;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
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
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.StatusBarNotification;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** WhatsApp gibi gelen arama ekranı: telefon kilitliyken de ekranı açar. */
public class AramaActivity extends Activity {

    private static final int ARKA = 0xFF0D1016, YAZI = 0xFFF2F3F5, IKINCIL = 0xFF9AA3B0,
            KIRMIZI = 0xFFE5484D, YESIL = 0xFF3FA66A, MAVI = 0xFF2C5A96;

    private final Handler h = new Handler(Looper.getMainLooper());
    private TextView ad, metin;
    private ImageView foto;
    private int yok = 0;
    private boolean bitti = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ekranUstunde();
        Kayit.yaz(this, "arama-ekrani");
        if (Cagri.reddet == null || Cagri.yanitla == null) { finish(); return; }
        kur();
        doldur();
        h.postDelayed(denetle, 1500);
        h.postDelayed(this::finish, 90_000); // en fazla 1,5 dakika
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        yok = 0;
        doldur();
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
        w.setStatusBarColor(ARKA);
        w.setNavigationBarColor(ARKA);
    }

    /** Arama bildirimi kalktıysa (arayan kapattı, başka yerden cevaplandı) ekranı kapat. */
    private final Runnable denetle = new Runnable() {
        @Override public void run() {
            if (bitti) return;
            if (bildirimVar()) yok = 0; else yok++;
            if (yok >= 3) { finish(); return; }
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

    private void reddet() {
        if (bitti) return;
        bitti = true;
        Cagri.gonder(this, Cagri.reddet);
        zilSustur();
        finish();
    }

    private void yanitla() {
        if (bitti) return;
        KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && km != null && km.isKeyguardLocked()) {
            // Şifreli kilitte önce parmak izi / şifre istenir, sonra arama uygulamada açılır
            km.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
                @Override public void onDismissSucceeded() { ac(); }
            });
        } else ac();
    }

    private void ac() {
        if (bitti) return;
        bitti = true;
        Cagri.gonder(this, Cagri.yanitla);
        zilSustur();
        h.postDelayed(this::finish, 600);
    }

    @Override
    public void onBackPressed() {
        finish(); // arama bildirimde çalmaya devam eder
    }

    // ───────────────────────── görünüm ─────────────────────────
    private void kur() {
        FrameLayout kok = new FrameLayout(this);
        GradientDrawable arka = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF14213A, ARKA, ARKA});
        kok.setBackground(arka);

        LinearLayout ust = new LinearLayout(this);
        ust.setOrientation(LinearLayout.VERTICAL);
        ust.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView marka = new TextView(this);
        marka.setText("DalkarApp");
        marka.setTextColor(IKINCIL);
        marka.setTextSize(13);
        marka.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        marka.setLetterSpacing(0.08f);
        ust.addView(marka);
        ad = new TextView(this);
        ad.setTextColor(YAZI);
        ad.setTextSize(32);
        ad.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        ad.setGravity(Gravity.CENTER);
        ad.setPadding(dp(24), dp(14), dp(24), 0);
        ust.addView(ad);
        metin = new TextView(this);
        metin.setTextColor(IKINCIL);
        metin.setTextSize(16);
        metin.setGravity(Gravity.CENTER);
        metin.setPadding(0, dp(8), 0, 0);
        ust.addView(metin);
        FrameLayout.LayoutParams up = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        up.topMargin = dp(90);
        kok.addView(ust, up);

        foto = new ImageView(this);
        foto.setScaleType(ImageView.ScaleType.CENTER_CROP);
        FrameLayout.LayoutParams fp = new FrameLayout.LayoutParams(dp(190), dp(190), Gravity.CENTER);
        fp.bottomMargin = dp(20);
        kok.addView(foto, fp);

        LinearLayout alt = new LinearLayout(this);
        alt.setOrientation(LinearLayout.HORIZONTAL);
        alt.setGravity(Gravity.CENTER);
        alt.addView(dugme(KIRMIZI, R.drawable.ik_kapat_dolu, "Reddet", v -> reddet(), false), new LinearLayout.LayoutParams(0, -2, 1));
        alt.addView(dugme(YESIL, R.drawable.ik_arama_dolu, "Yanıtla", v -> yanitla(), true), new LinearLayout.LayoutParams(0, -2, 1));
        FrameLayout.LayoutParams ap = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        ap.bottomMargin = dp(70);
        kok.addView(alt, ap);

        setContentView(kok);
    }

    private View dugme(int renk, int ikon, String yazi, View.OnClickListener l, boolean nabiz) {
        LinearLayout k = new LinearLayout(this);
        k.setOrientation(LinearLayout.VERTICAL);
        k.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout daire = new FrameLayout(this);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(renk);
        daire.setBackground(g);
        daire.setElevation(dp(6));
        ImageView iv = new ImageView(this);
        iv.setImageResource(ikon);
        iv.setColorFilter(Color.WHITE);
        daire.addView(iv, new FrameLayout.LayoutParams(dp(34), dp(34), Gravity.CENTER));
        daire.setOnClickListener(l);
        daire.setClickable(true);
        k.addView(daire, new LinearLayout.LayoutParams(dp(74), dp(74)));
        TextView t = new TextView(this);
        t.setText(yazi);
        t.setTextColor(IKINCIL);
        t.setTextSize(14);
        t.setPadding(0, dp(10), 0, 0);
        k.addView(t);
        if (nabiz) {
            ObjectAnimator a = ObjectAnimator.ofPropertyValuesHolder(daire,
                    PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.1f),
                    PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.1f));
            a.setDuration(700);
            a.setRepeatCount(ValueAnimator.INFINITE);
            a.setRepeatMode(ValueAnimator.REVERSE);
            a.start();
        }
        return k;
    }

    private void doldur() {
        if (ad == null) return;
        ad.setText(Cagri.ad);
        metin.setText(Cagri.metin);
        Bitmap b = Cagri.foto;
        foto.setImageBitmap(b != null ? b : harf(Cagri.ad)); // site fotoğrafı zaten yuvarlak (köşede logo)
    }

    private Bitmap harf(String ad) {
        int s = dp(190);
        Bitmap o = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(o);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(MAVI);
        c.drawCircle(s / 2f, s / 2f, s / 2f, p);
        p.setColor(Color.WHITE);
        p.setTextSize(s * 0.42f);
        p.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        p.setTextAlign(Paint.Align.CENTER);
        String h = ad == null || ad.trim().isEmpty() ? "?" : ad.trim().substring(0, 1).toUpperCase();
        c.drawText(h, s / 2f, s / 2f - (p.descent() + p.ascent()) / 2f, p);
        return o;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
