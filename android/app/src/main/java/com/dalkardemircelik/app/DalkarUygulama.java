package com.dalkardemircelik.app;

import android.app.Application;

import com.onesignal.OneSignal;

/**
 * Uygulama her açıldığında OneSignal'i kurar ve cihazı, sunucunun bildirim gönderdiği cihaz
 * kimliğiyle (external_id) eşleştirir. Uygulama kimliği girilmemişse OneSignal açılmaz.
 */
public class DalkarUygulama extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        String uygulamaKimligi = getString(R.string.onesignal_uygulama_kimligi).trim();
        if (uygulamaKimligi.isEmpty()) return;
        try {
            OneSignal.initWithContext(this, uygulamaKimligi);
            OneSignal.login(Kayit.kimlik(this));
            Fcm.teshis(this, "os-giris", "ok");
        } catch (Throwable t) {
            Fcm.teshis(this, "os-hata", String.valueOf(t));
        }
    }
}
