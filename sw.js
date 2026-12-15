// DALKAR — bildirim servis çalışanı (sw.js)
self.addEventListener("install", function () { self.skipWaiting(); });
self.addEventListener("activate", function (e) { e.waitUntil(self.clients.claim()); });

// Aynı kişiden gelen mesajlar tek bildirimde toplanır (WhatsApp gibi):
// başlık "Ahmet (3 mesaj)", altında yalnız EN SON mesaj.
self.addEventListener("push", function (e) {
  var d = {};
  try { d = e.data ? e.data.json() : {}; }
  catch (x) { d = { body: e.data ? e.data.text() : "" }; }
  var baslik = d.title || d.baslik || "DALKAR";
  var metin = String(d.body || d.mesaj || "Yeni bildiriminiz var").slice(0, 200);
  var tag = d.tag || ("dalkar-" + Date.now());
  var grupla = tag.indexOf("m-") === 0;

  e.waitUntil(self.registration.getNotifications({ tag: tag }).catch(function () { return []; }).then(function (eskiler) {
    var satirlar = [];
    if (grupla) {
      var tekrar = false;
      eskiler.forEach(function (n) { if (n.data && n.data.satirlar) satirlar = n.data.satirlar; if (d.id && n.data && n.data.id === d.id) tekrar = true; });
      if (tekrar) return;   // aynı mesaj (aynı numara) ikinci kez geldiyse atla
      satirlar = satirlar.concat([metin]);
    } else satirlar = [metin];
    eskiler.forEach(function (n) { n.close(); });
    var adet = satirlar.length;
    return self.registration.showNotification(adet > 1 ? baslik + " (" + adet + " mesaj)" : baslik, {
      body: metin,
      icon: d.icon || "/logo-192.png",     // bildirimdeki renkli logo
      badge: d.badge || "/badge-96.png",   // üst çubuktaki küçük beyaz simge
      tag: tag,
      renotify: true,                      // her yeni mesajda ses/titreşim
      silent: false,
      vibrate: [250, 120, 250],
      timestamp: Date.now(),
      requireInteraction: !!d.arama,
      data: { url: d.url || "/", id: d.id || null, satirlar: satirlar.slice(-20) }
    });
  }));
});

// Bildirime dokununca uygulamayı aç (her telefonda çalışacak şekilde)
self.addEventListener("notificationclick", function (e) {
  e.notification.close();
  var hedef = new URL((e.notification.data && e.notification.data.url) || "/", self.registration.scope).href;
  e.waitUntil(self.clients.matchAll({ type: "window", includeUncontrolled: true }).then(function (l) {
    var ac = function () { return self.clients.openWindow ? self.clients.openWindow(hedef) : null; };
    var k = null;
    for (var i = 0; i < l.length; i++) { if (l[i].url.indexOf(self.registration.scope) === 0) { k = l[i]; break; } }
    if (!k) return ac();
    return Promise.resolve().then(function () { return k.focus(); })
      .then(function (f) { if (!f) return ac(); }, ac);   // odaklanamazsa yeni pencerede aç
  }));
});

// Uygulama açılınca bekleyen bildirimleri temizle
self.addEventListener("message", function (e) {
  if (e.data === "bildirimleri-temizle") {
    e.waitUntil(self.registration.getNotifications().then(function (l) { l.forEach(function (n) { n.close(); }); }));
  }
});
