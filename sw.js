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
  var arama = !!d.arama;                         // gelen arama: tek, ekranda kalan, uzun titreşimli bildirim
  var grupla = tag.indexOf("m-") === 0 && !arama;

  // Uygulama şu an ekranda açıksa bildirim gösterme: mesaj/arama zaten uygulamanın içinde görünür
  e.waitUntil(self.clients.matchAll({ type: "window", includeUncontrolled: true }).catch(function () { return []; }).then(function (l) {
    if (l.some(function (c) { return c.visibilityState === "visible"; })) return null;
    return self.registration.getNotifications({ tag: tag }).catch(function () { return []; }).then(function (eskiler) { return eskiler; });
  }).then(function (eskiler) {
    if (eskiler === null) return;
    var satirlar = [];
    if (grupla) {
      var tekrar = false;
      eskiler.forEach(function (n) { if (n.data && n.data.satirlar) satirlar = n.data.satirlar; if (d.id && n.data && n.data.id === d.id) tekrar = true; });
      if (tekrar) return;   // aynı mesaj (aynı numara) ikinci kez geldiyse atla
      satirlar = satirlar.concat([metin]);
    } else {
      if (d.id && eskiler.some(function (n) { return n.data && n.data.id === d.id; })) return;
      satirlar = arama ? [] : [metin];   // arama kartı sonraki mesaj sayısına karışmaz
    }
    eskiler.forEach(function (n) { n.close(); });
    var adet = arama ? 1 : satirlar.length;
    return self.registration.showNotification(adet > 1 ? baslik + " (" + adet + " mesaj)" : baslik, {
      body: metin,
      icon: d.icon || "/logo-192.png",     // bildirimdeki renkli logo
      badge: d.badge || "/badge-96.png",   // üst çubuktaki küçük beyaz simge
      tag: tag,
      renotify: true,                      // her yeni mesajda ses/titreşim
      silent: false,
      vibrate: arama ? [600, 300, 600, 300, 600, 300, 600, 300, 600] : [250, 120, 250],
      timestamp: Date.now(),
      requireInteraction: arama,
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
