package com.dalkardemircelik.app;

import com.onesignal.notifications.INotificationReceivedEvent;
import com.onesignal.notifications.INotificationServiceExtension;

import org.json.JSONObject;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * OneSignal'den gelen Dalkar bildirimlerini (tip alanı olanları) yakalar ve uygulamanın kendi
 * logosu, kanalları ve arama ekranıyla kendisi gösterir. Dalkar dışı bildirimlere dokunmaz.
 */
public class OsBildirimUzanti implements INotificationServiceExtension {

    @Override
    public void onNotificationReceived(INotificationReceivedEvent olay) {
        try {
            Map<String, String> d = veriOku(olay.getNotification().getAdditionalData());
            String tip = d.get("tip");
            if (tip == null || tip.isEmpty()) return;
            if ("arama".equals(tip)) Fcm.aramaGoster(olay.getContext(), d);
            else Fcm.bildirimGoster(olay.getContext(), d);
            olay.preventDefault();
        } catch (Throwable t) {
            // gösterilemedi: OneSignal kendi bildirimini gösterir
            Fcm.teshis(olay.getContext(), "os-hata", String.valueOf(t));
        }
    }

    private static Map<String, String> veriOku(JSONObject j) {
        Map<String, String> d = new HashMap<>();
        if (j == null) return d;
        Iterator<String> it = j.keys();
        while (it.hasNext()) {
            String k = it.next();
            d.put(k, String.valueOf(j.opt(k)));
        }
        return d;
    }
}
