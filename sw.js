// DALKAR — bildirim servis çalışanı (sw.js)
self.addEventListener("install", function () { self.skipWaiting(); });
self.addEventListener("activate", function (e) { e.waitUntil(self.clients.claim()); });

// ── WhatsApp gibi bildirim resmi: kişinin profil fotoğrafı (yoksa baş harfi),
//    sağ alt köşesinde DALKAR logosu. Fotoğrafları uygulama "dk-av" önbelleğine yazar.
function fotoId(k) {
  if (!k) return "";
  if (k.indexOf("g:") === 0) return "grpfoto:" + k.slice(2);
  if (/^[kym]:/.test(k)) return k.slice(2);
  return "";
}
var _logoBmp = null;
function logoAl() {
  if (_logoBmp) return Promise.resolve(_logoBmp);
  return fetch("/logo-192.png").then(function (r) { return r.blob(); }).then(createImageBitmap)
    .then(function (b) { _logoBmp = b; return b; }).catch(function () { return null; });
}
function b64(buf) {
  var u = new Uint8Array(buf), s = "", i;
  for (i = 0; i < u.length; i += 0x8000) s += String.fromCharCode.apply(null, u.subarray(i, i + 0x8000));
  return btoa(s);
}
function renk(t) { var h = 0; for (var i = 0; i < t.length; i++) h = (h * 31 + t.charCodeAt(i)) % 360; return "hsl(" + h + ",45%,42%)"; }
function avatarIkon(key, ad) {
  if (typeof OffscreenCanvas === "undefined" || typeof createImageBitmap === "undefined") return Promise.resolve(null);
  var id = fotoId(key);
  var foto = id && self.caches ? caches.open("dk-av").then(function (c) { return c.match("/av/" + encodeURIComponent(id)); })
    .then(function (r) { return r ? r.blob().then(createImageBitmap) : null; }).catch(function () { return null; }) : Promise.resolve(null);
  return Promise.all([foto, logoAl()]).then(function (x) {
    var f = x[0], logo = x[1], S = 192, c = new OffscreenCanvas(S, S), g = c.getContext("2d");
    g.save(); g.beginPath(); g.arc(96, 96, 96, 0, Math.PI * 2); g.clip();
    if (f) {
      var o = Math.max(S / f.width, S / f.height), w = f.width * o, h = f.height * o;
      g.drawImage(f, (S - w) / 2, (S - h) / 2, w, h);
    } else {
      var t = String(ad || "?").replace(/[^0-9A-Za-zÇĞİÖŞÜçğıöşü]/g, "").charAt(0).toLocaleUpperCase("tr-TR") || "?";
      g.fillStyle = renk(key || ad || "?"); g.fillRect(0, 0, S, S);
      g.fillStyle = "#fff"; g.font = "bold 92px sans-serif"; g.textAlign = "center"; g.textBaseline = "middle";
      g.fillText(t, 96, 102);
    }
    g.restore();
    // sağ alt köşe: logo rozeti (yuvarlak kırpılsa da görünsün diye dairenin içinde)
    var bx = 136, by = 136, br = 36;
    g.beginPath(); g.arc(bx, by, br + 5, 0, Math.PI * 2); g.fillStyle = "#ffffff"; g.fill();
    g.beginPath(); g.arc(bx, by, br, 0, Math.PI * 2); g.fillStyle = "#0a0c10"; g.fill();
    if (logo) { g.save(); g.beginPath(); g.arc(bx, by, br, 0, Math.PI * 2); g.clip(); g.drawImage(logo, bx - br - 8, by - br - 10, br * 2 + 16, br * 2 + 16); g.restore(); }
    return c.convertToBlob({ type: "image/png" }).then(function (b) { return b.arrayBuffer(); })
      .then(function (buf) { return "data:image/png;base64," + b64(buf); });
  }).catch(function () { return null; });
}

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
    var adet = arama ? 1 : satirlar.length;
    var kisi = tag.indexOf("m-") === 0 ? tag.slice(2) : "";
    var ad = String(baslik).replace(/^📞 |^📹 /, "");
    return (kisi ? avatarIkon(kisi, ad) : Promise.resolve(null)).then(function (ikon) {
    eskiler.forEach(function (n) { n.close(); });
    return self.registration.showNotification(adet > 1 ? baslik + " (" + adet + " mesaj)" : baslik, {
      body: metin,
      icon: d.icon || ikon || "/logo-192.png",   // kişinin fotoğrafı + köşede logo (yoksa logo)
      badge: d.badge || "/badge-96.png",   // üst çubuktaki küçük beyaz simge
      tag: tag,
      renotify: true,                      // her yeni mesajda ses/titreşim
      silent: false,
      vibrate: arama ? [600, 300, 600, 300, 600, 300, 600, 300, 600] : [250, 120, 250],
      timestamp: Date.now(),
      requireInteraction: arama,
      data: { url: d.url || "/", id: d.id || null, satirlar: satirlar.slice(-20) }
    });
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
