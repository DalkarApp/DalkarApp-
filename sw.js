// DALKAR — bildirim servis çalışanı (sw.js)
// Vercel'de HTML dosyasıyla AYNI klasöre koyun. Yanına icon-192.png ve badge-72.png de koyun.
self.addEventListener("install", function () { self.skipWaiting(); });
self.addEventListener("activate", function (e) { e.waitUntil(self.clients.claim()); });

self.addEventListener("push", function (e) {
  var d = {};
  try { d = e.data ? e.data.json() : {}; }
  catch (x) { d = { body: e.data ? e.data.text() : "" }; }
  var baslik = d.title || d.baslik || d.gonderen_adi || "DALKAR";
  var metin  = d.body || d.mesaj || d.metin || "Yeni bildiriminiz var";
  var opt = {
    body: String(metin).slice(0, 200),
    icon: d.icon || "icon-192.png",     // bildirimde görünen büyük logo
    badge: d.badge || "badge-72.png",   // Android üst çubuktaki küçük beyaz simge
    tag: d.tag || ("dalkar-" + Date.now()),
    renotify: true,                     // aynı etiketle gelse de ses çalsın
    vibrate: [200, 100, 200],
    requireInteraction: !!d.arama,      // arama bildirimi ekranda kalsın
    data: { url: d.url || "./" }
  };
  e.waitUntil(self.registration.showNotification(baslik, opt));
});

self.addEventListener("notificationclick", function (e) {
  e.notification.close();
  var hedef = new URL((e.notification.data && e.notification.data.url) || "./", self.registration.scope).href;
  e.waitUntil(self.clients.matchAll({ type: "window", includeUncontrolled: true }).then(function (l) {
    for (var i = 0; i < l.length; i++) { if ("focus" in l[i]) return l[i].focus(); }
    return self.clients.openWindow(hedef);
  }));
});
