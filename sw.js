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
// Fotoğraf önbellekte yoksa ya da 6 saatten eskiyse uygulamayı açmadan sunucudan çekilir
function zamanla(p, ms) { return Promise.race([p, new Promise(function (_, red) { setTimeout(function () { red(new Error("zaman")); }, ms); })]); }
function fotoGetir(id) {
  var u = "/av/" + encodeURIComponent(id);
  return caches.open("dk-av").then(function (c) {
    return c.match(u).then(function (eski) {
      var z = eski ? +(eski.headers.get("x-z") || 0) : 0;
      if (eski && Date.now() - z < 6 * 3600000) return eski.status === 204 ? null : eski.blob();
      return c.match("/oturum").then(function (r) { return r ? r.json() : null; }).then(function (o) {
        if (!o || !o.url || !o.key) throw new Error("oturum yok");
        var h = { "apikey": o.key, "Authorization": "Bearer " + o.key };
        if (o.tok) h["x-dalkar-oturum"] = o.tok;
        return zamanla(fetch(o.url + "/rest/v1/fotograflar?kisi_id=eq." + encodeURIComponent(id) + "&select=veri", { headers: h }), 4000)
          .then(function (r) { if (!r.ok) throw new Error("http " + r.status); return r.json(); })
          .then(function (l) {
            var v = l && l[0] && l[0].veri;
            if (!v || v.indexOf("data:image/") !== 0) { c.put(u, new Response(null, { status: 204, headers: { "x-z": String(Date.now()) } })); return null; }
            return fetch(v).then(function (x) { return x.blob(); }).then(function (b) {
              c.put(u, new Response(b, { headers: { "content-type": b.type || "image/jpeg", "x-z": String(Date.now()) } }));
              return b;
            });
          });
      }).catch(function () { return eski && eski.status !== 204 ? eski.blob() : null; });
    });
  }).catch(function () { return null; });
}
function avatarIkon(key, ad) {
  if (typeof OffscreenCanvas === "undefined" || typeof createImageBitmap === "undefined") return Promise.resolve(null);
  var id = fotoId(key);
  var foto = id && self.caches ? fotoGetir(id)
    .then(function (b) { return b ? createImageBitmap(b) : null; }).catch(function () { return null; }) : Promise.resolve(null);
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

// ── Arama: reddedilen aramayı hatırla (arayan birkaç saniyede bir yeniden çaldırır) ──
var _red = {};
function redMi(id) {
  if (!id) return Promise.resolve(false);
  if (_red[id]) return Promise.resolve(true);
  return caches.open("dk-av").then(function (c) { return c.match("/red/" + encodeURIComponent(id)); }).then(function (r) { return !!r; }).catch(function () { return false; });
}
function redYaz(id) {
  _red[id] = 1;
  return caches.open("dk-av").then(function (c) { return c.put("/red/" + encodeURIComponent(id), new Response("1")); }).catch(function () {});
}
// Uygulamanın kaydettiği oturumla Supabase'e "reddedildi" yaz (uygulamayı açmadan)
function aramaReddetSunucu(id) {
  return caches.open("dk-av").then(function (c) { return c.match("/oturum"); }).then(function (r) { return r ? r.json() : null; }).then(function (o) {
    if (!o || !o.url || !o.key || !o.tok || !id) return;
    var h = { "apikey": o.key, "Authorization": "Bearer " + o.key, "Content-Type": "application/json", "x-dalkar-oturum": o.tok, "Prefer": "return=representation" };
    var anahtar = "arama_c:" + id, deger = JSON.stringify({ durum: "red", z: Date.now() });
    return fetch(o.url + "/rest/v1/sistem_ayar?anahtar=eq." + encodeURIComponent(anahtar), { method: "PATCH", headers: h, body: JSON.stringify({ deger: deger }) })
      .then(function (r) { return r.ok ? r.json() : []; }).then(function (l) {
        if (!l || !l.length) return fetch(o.url + "/rest/v1/sistem_ayar", { method: "POST", headers: h, body: JSON.stringify({ anahtar: anahtar, deger: deger }) });
      });
  }).catch(function () {});
}
function kapat(tag, kosul) {
  return self.registration.getNotifications({ tag: tag }).catch(function () { return []; })
    .then(function (l) { l.forEach(function (n) { if (!kosul || kosul(n)) n.close(); }); });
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
  var arama = !!d.arama;                         // gelen arama: Reddet / Yanıtla düğmeli, ekranda kalan bildirim
  var cagri = d.cagri || null;                   // arama bitti: cevapsızsa "cevapsız arama" kartı
  var tagKisi = tag.indexOf("m-") === 0 ? tag.slice(2) : "";
  var kisi = (arama || cagri) ? (d.kisi || tagKisi) : tagKisi;
  if (arama) tag = "a-" + kisi;                  // arama kartı mesaj kartından ayrı durur
  // "Mesaj gönder" hızlı yanıtı yalnız gerçekten az önce arayan kişiye kendiliğinden gider (sayfa bunu okur)
  if (arama && kisi) e.waitUntil(caches.open("dk-av").then(function (c) { return c.put("/son-arama", new Response(JSON.stringify({ kisi: kisi, z: Date.now() }), { headers: { "content-type": "application/json" } })); }).catch(function () {}));
  var grupla = tag.indexOf("m-") === 0 && !arama && !cagri;
  // tanı: bildirim telefona ulaştı (uygulama tarafı kaydıyla karşılaştırmak için)
  e.waitUntil(caches.open("dk-av").then(function (c) { return c.match("/oturum"); }).then(function (r) { return r ? r.json() : null; }).then(function (o) {
    if (!o || !o.url || !o.key || !o.cihaz) return;
    return fetch(o.url + "/rest/v1/rpc/dk_cihaz_log_yaz", { method: "POST", headers: { "apikey": o.key, "Authorization": "Bearer " + o.key, "Content-Type": "application/json" },
      body: JSON.stringify({ p_cihaz: "site #" + o.cihaz, p_olay: "push", p_veri: { arama: arama, cagri: !!cagri, kim: o.kim || "" } }) });
  }).catch(function () {}));

  e.waitUntil(self.clients.matchAll({ type: "window", includeUncontrolled: true }).catch(function () { return []; }).then(function (l) {
    var acik = l.some(function (c) { return c.visibilityState === "visible"; });
    // arama bittiyse çalan arama kartını her durumda kaldır
    var once = cagri ? kapat("a-" + kisi) : Promise.resolve();
    return once.then(function () {
      if (acik) return null;                      // uygulama ekrandaysa her şey zaten içinde görünür
      if (cagri && !cagri.cevapsiz) return null;  // cevaplanmış arama için bildirim yok
      if (arama) return redMi(d.cagriId).then(function (r) { return r ? null : self.registration.getNotifications({ tag: tag }).catch(function () { return []; }); });
      return self.registration.getNotifications({ tag: cagri ? "c-" + kisi : tag }).catch(function () { return []; });
    });
  }).then(function (eskiler) {
    if (eskiler === null || eskiler === undefined) return;
    var ad = String(baslik).replace(/^📞 |^📹 /, "");
    var sec = { body: metin, tag: tag, actions: [], data: { url: d.url || "/", id: d.id || null, kisi: kisi } };

    if (arama) {
      // aynı arama birkaç saniyede bir tekrar gelir: her seferinde yeniden çalar (zil gibi)
      sec.actions = [{ action: "reddet", title: "Reddet" }, { action: "yanitla", title: d.video ? "Video" : "Yanıtla" }];
      sec.requireInteraction = true;
      sec.vibrate = [800, 400, 800, 400, 800, 400, 800];
      sec.data.arama = true; sec.data.cagriId = d.cagriId || ""; sec.data.video = !!d.video;
    } else if (cagri) {
      var say = 0;
      eskiler.forEach(function (n) { if (n.data && n.data.cevapsiz) say = n.data.cevapsiz; if (d.id && n.data && n.data.id === d.id) say = -1; });
      if (say < 0) return;
      say++;
      tag = sec.tag = "c-" + kisi;
      sec.body = say > 1 ? say + " cevapsız arama" : (cagri.video ? "Cevapsız görüntülü arama" : "Cevapsız sesli arama");
      sec.actions = [{ action: "geri", title: "Geri ara" }, { action: "mesaj", title: "Mesaj gönder" }];
      sec.vibrate = [250, 120, 250];
      sec.data.cevapsiz = say; sec.data.video = !!cagri.video;
    } else {
      var satirlar = [];
      if (grupla) {
        var tekrar = false;
        eskiler.forEach(function (n) { if (n.data && n.data.satirlar) satirlar = n.data.satirlar; if (d.id && n.data && n.data.id === d.id) tekrar = true; });
        if (tekrar) return;   // aynı mesaj (aynı numara) ikinci kez geldiyse atla
        satirlar = satirlar.concat([metin]);
      } else {
        if (d.id && eskiler.some(function (n) { return n.data && n.data.id === d.id; })) return;
        satirlar = [metin];
      }
      if (satirlar.length > 1) baslik = baslik + " (" + satirlar.length + " mesaj)";
      sec.vibrate = [250, 120, 250];
      sec.data.satirlar = satirlar.slice(-20);
    }
    return ((kisi && /^[kymg]:/.test(kisi)) ? avatarIkon(kisi, ad) : Promise.resolve(null)).then(function (ikon) {
      eskiler.forEach(function (n) { n.close(); });
      sec.icon = d.icon || ikon || "/logo-192.png";   // kişinin fotoğrafı + köşede logo (yoksa logo)
      sec.badge = d.badge || "/badge-96.png";         // üst çubuktaki küçük beyaz simge
      sec.renotify = true;                            // her yenisinde ses/titreşim
      sec.silent = false;
      sec.timestamp = Date.now();
      return self.registration.showNotification(arama || cagri ? ad : baslik, sec);
    });
  }));
});

// Bildirime / düğmesine dokununca
self.addEventListener("notificationclick", function (e) {
  var n = e.notification, v = n.data || {}, eylem = e.action || "";
  n.close();
  if (eylem === "reddet") {
    e.waitUntil(Promise.all([redYaz(v.cagriId), aramaReddetSunucu(v.cagriId)]));
    return;
  }
  var ileti = null, yol = v.url || "/";
  if (eylem === "yanitla" || (v.arama && !eylem)) { ileti = { tip: "arama-kabul", id: v.cagriId, oto: eylem === "yanitla" }; yol = "/?arama=" + (eylem === "yanitla" ? "kabul" : "goster") + "&id=" + encodeURIComponent(v.cagriId || ""); }
  else if (eylem === "geri") { ileti = { tip: "geri-ara", kisi: v.kisi, video: !!v.video }; yol = "/?ara=" + encodeURIComponent(v.kisi || "") + "&video=" + (v.video ? 1 : 0); }
  else if (eylem === "mesaj" || v.kisi) { ileti = { tip: "sohbet", kisi: v.kisi }; yol = "/?sohbet=" + encodeURIComponent(v.kisi || ""); }
  var hedef = new URL(yol, self.registration.scope).href;
  e.waitUntil(self.clients.matchAll({ type: "window", includeUncontrolled: true }).then(function (l) {
    var ac = function () { return self.clients.openWindow ? self.clients.openWindow(hedef) : null; };
    // önce ekrandaki pencere; yoksa herhangi biri
    var k = null;
    l = l.filter(function (c) { return c.url.indexOf(self.registration.scope) === 0; });
    l.sort(function (a, b) { return (b.visibilityState === "visible") - (a.visibilityState === "visible") || (b.focused === true) - (a.focused === true); });
    k = l[0] || null;
    if (!k) return ac();
    // v149: ileti YALNIZ öne gelen pencereye gider. Eskiden hem eski pencereye ileti gidip hem yeni pencere
    // açılabiliyordu: iki sayfa birden aramayı kabul edip kamerayı paylaşınca görüntü donuyordu.
    return Promise.resolve().then(function () { return k.focus(); })
      .then(function (f) {
        if (!f) return ac();
        if (ileti) try { (f.postMessage ? f : k).postMessage({ dkBildirim: ileti }); } catch (x) {}
      }, ac);
  }));
});

// Uygulama açılınca bekleyen bildirimleri temizle
self.addEventListener("message", function (e) {
  if (e.data === "bildirimleri-temizle") {
    e.waitUntil(self.registration.getNotifications().then(function (l) { l.forEach(function (n) { n.close(); }); }));
  }
});

// ── Telefon bildirim aboneliğini kendisi yenilerse (Chrome/Google değiştirdi) yenisini sunucuya yaz ──
var PUSH_PUB = "BC7AuXJ5YLoUp0O0U0o_CK6PNDlVy3aLJWr_8SYwreje55v2B2cKEeJUCTE_seCigecCYwHD8cABqZ6UQ5xi4SU";
function pushU8(b) { b = b.replace(/-/g, "+").replace(/_/g, "/"); var r = atob(b + "===".slice((b.length + 3) % 4)), a = new Uint8Array(r.length); for (var i = 0; i < r.length; i++) a[i] = r.charCodeAt(i); return a; }
function pushHash(s) { var h = 5381; for (var i = 0; i < s.length; i++) h = ((h * 33) ^ s.charCodeAt(i)) >>> 0; return h.toString(36); }
self.addEventListener("pushsubscriptionchange", function (e) {
  e.waitUntil(caches.open("dk-av").then(function (c) { return c.match("/oturum"); }).then(function (r) { return r ? r.json() : null; }).then(function (o) {
    var yeni = e.newSubscription ? Promise.resolve(e.newSubscription)
      : self.registration.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: pushU8(PUSH_PUB) });
    return yeni.then(function (s) {
      if (!o || !o.url || !o.key || !o.tok || !o.kim || !s) return;
      var h = { "apikey": o.key, "Authorization": "Bearer " + o.key, "Content-Type": "application/json", "x-dalkar-oturum": o.tok, "Prefer": "return=representation" };
      var j = s.toJSON(), ak = "push:" + o.kim + ":" + pushHash(j.endpoint || ""), deger = JSON.stringify({ s: j, t: o.tip || "", k: o.kim });
      var sil = e.oldSubscription && e.oldSubscription.endpoint
        ? fetch(o.url + "/rest/v1/sistem_ayar?anahtar=eq." + encodeURIComponent("push:" + o.kim + ":" + pushHash(e.oldSubscription.endpoint)), { method: "DELETE", headers: h }).catch(function () {})
        : Promise.resolve();
      return sil.then(function () {
        return fetch(o.url + "/rest/v1/sistem_ayar?anahtar=eq." + encodeURIComponent(ak), { method: "PATCH", headers: h, body: JSON.stringify({ deger: deger }) });
      }).then(function (r) { return r.ok ? r.json() : []; }).then(function (l) {
        if (!l || !l.length) return fetch(o.url + "/rest/v1/sistem_ayar", { method: "POST", headers: h, body: JSON.stringify({ anahtar: ak, deger: deger }) });
      });
    });
  }).catch(function () {}));
});
