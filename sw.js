// DALKAR — bildirim servis çalışanı (sw.js)
self.addEventListener("install", function () { self.skipWaiting(); });
self.addEventListener("activate", function (e) { e.waitUntil(self.clients.claim()); });

self.addEventListener("push", function (e) {
  var d = {};
  try { d = e.data ? e.data.json() : {}; }
  catch (x) { d = { body: e.data ? e.data.text() : "" }; }
  var baslik = d.title || d.baslik || "DALKAR";
  var metin  = d.body || d.mesaj || "Yeni bildiriminiz var";
  e.waitUntil(self.registration.showNotification(baslik, {
    body: String(metin).slice(0, 200),
    icon: d.icon || "/logo-192.png",    // bildirimdeki renkli logo
    badge: d.badge || "/badge-96.png",  // üst çubuktaki küçük beyaz simge
    tag: d.tag || ("dalkar-" + Date.now()),
    renotify: true,                     // aynı kişiden ikinci mesajda da ses çalsın
    vibrate: [200, 100, 200],
    requireInteraction: !!d.arama,
    data: { url: d.url || "/" }
  }));
});

self.addEventListener("notificationclick", function (e) {
  e.notification.close();
  var hedef = new URL((e.notification.data && e.notification.data.url) || "/", self.registration.scope).href;
  e.waitUntil(self.clients.matchAll({ type: "window", includeUncontrolled: true }).then(function (l) {
    for (var i = 0; i < l.length; i++) { if ("focus" in l[i]) return l[i].focus(); }
    return self.clients.openWindow(hedef);
  }));
});
