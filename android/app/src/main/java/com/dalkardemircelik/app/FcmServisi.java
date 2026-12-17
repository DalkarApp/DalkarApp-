package com.dalkardemircelik.app;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import java.util.Map;

/** Sunucudan gelen FCM mesajları: arama ve mesaj bildirimleri uygulamanın kendi adıyla gösterilir. */
public class FcmServisi extends FirebaseMessagingService {

    @Override
    public void onNewToken(String token) {
        Fcm.tokenYaz(this, token);
    }

    @Override
    public void onMessageReceived(RemoteMessage m) {
        try {
            Map<String, String> d = m.getData();
            if (d == null || d.isEmpty()) return;
            if ("arama".equals(d.get("tip"))) Fcm.aramaGoster(this, d);
            else Fcm.bildirimGoster(this, d);
        } catch (Throwable t) {
            Fcm.teshis(this, "fcm-hata", String.valueOf(t));
        }
    }
}
