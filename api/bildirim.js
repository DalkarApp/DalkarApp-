// DALKAR bildirim aktarıcısı (Vercel Function) — Vercel'de hiçbir ayar/şifre gerektirmez.
// Supabase'deki dk_push_tetik tetikleyicisi; alıcı telefonların listesini, bildirim metnini ve
// VAPID anahtarını (veritabanında gizli tutulur) buraya yollar. Bu dosya yalnızca şifreleyip
// Google/Apple/Mozilla bildirim sunucularına iletir; hiçbir şey saklamaz.
const crypto = require("node:crypto");
const b64u = (b) => Buffer.from(b).toString("base64url");
const unb64u = (s) => Buffer.from(String(s || ""), "base64url");
const kisa = (t, n = 140) => String(t || "").replace(/\s+/g, " ").trim().slice(0, n);

// Yalnız gerçek bildirim sunucularına gönderilir (başka adrese istek atılamaz)
const IZINLI = [/^fcm\.googleapis\.com$/, /^android\.googleapis\.com$/, /(^|\.)push\.services\.mozilla\.com$/,
  /(^|\.)push\.apple\.com$/, /(^|\.)notify\.windows\.com$/];

// Sohbetteki özel kodları okunur metne çevir (uygulamadaki chatOnizle ile aynı)
const onizle = (t) => {
  t = String(t || "");
  const c = t.match(/^call:(vid|ses):(ok|cevapsiz)/);
  if (c) return (c[1] === "vid" ? "📹 Görüntülü arama" : "📞 Sesli arama") + (c[2] === "cevapsiz" ? " (cevapsız)" : "");
  return t.replace(/\[\[F\|[^|\]]*\|(img|dosya|ses)\|([^|\]]*)\|\d+\]\]|\[\[L\|[-\d.]+\|[-\d.]+\]\]/g, (m, tur, ad) =>
    m.startsWith("[[L|") ? "📍 Konum" : tur === "img" ? "📷 Fotoğraf" : tur === "ses" ? "🎤 Ses mesajı" : "📎 " + ad);
};

function hkdf(salt, ikm, info, len) { return Buffer.from(crypto.hkdfSync("sha256", ikm, salt, info, len)); }

function vapidJwt(aud, v) {
  const pub = unb64u(v.pub);
  const key = crypto.createPrivateKey({ key: { kty: "EC", crv: "P-256", d: v.priv, x: b64u(pub.subarray(1, 33)), y: b64u(pub.subarray(33, 65)) }, format: "jwk" });
  const ust = b64u(JSON.stringify({ typ: "JWT", alg: "ES256" })) + "." + b64u(JSON.stringify({ aud, exp: Math.floor(Date.now() / 1000) + 12 * 3600, sub: v.sub || "mailto:bildirim@dalkar.app" }));
  const imza = crypto.sign("sha256", Buffer.from(ust), { key, dsaEncoding: "ieee-p1363" });
  return ust + "." + b64u(imza);
}

// RFC 8291 (aes128gcm) şifreleme
function sifrele(abone, yuk) {
  const uaPub = unb64u(abone.keys.p256dh), auth = unb64u(abone.keys.auth);
  const ecdh = crypto.createECDH("prime256v1"); ecdh.generateKeys();
  const asPub = ecdh.getPublicKey();
  const sir = ecdh.computeSecret(uaPub);
  const ikm = hkdf(auth, sir, Buffer.concat([Buffer.from("WebPush: info\0"), uaPub, asPub]), 32);
  const salt = crypto.randomBytes(16);
  const cek = hkdf(salt, ikm, Buffer.from("Content-Encoding: aes128gcm\0"), 16);
  const nonce = hkdf(salt, ikm, Buffer.from("Content-Encoding: nonce\0"), 12);
  const c = crypto.createCipheriv("aes-128-gcm", cek, nonce);
  const ct = Buffer.concat([c.update(Buffer.concat([Buffer.from(yuk), Buffer.from([2])])), c.final(), c.getAuthTag()]);
  const rs = Buffer.alloc(4); rs.writeUInt32BE(4096);
  return Buffer.concat([salt, rs, Buffer.from([asPub.length]), asPub, ct]);
}

async function pushGonder(abone, veri, v) {
  const u = new URL(abone.endpoint);
  if (u.protocol !== "https:" || !IZINLI.some((r) => r.test(u.hostname))) return 0;
  const r = await fetch(abone.endpoint, {
    method: "POST",
    headers: {
      TTL: "86400", Urgency: "high", "Content-Encoding": "aes128gcm", "Content-Type": "application/octet-stream",
      Authorization: "vapid t=" + vapidJwt(u.origin, v) + ", k=" + v.pub,
    },
    body: sifrele(abone, JSON.stringify(veri)),
  });
  return r.status;
}

// ── FCM (Firebase Cloud Messaging, HTTP v1): yalnızca APK kullanıcıları için ──
// Hizmet hesabı JSON'u Vercel ortam değişkenindedir (FCM_SERVICE_ACCOUNT). Yoksa bu yol kapalıdır ve her şey tarayıcı üzerinden eskisi gibi gider.
// Abonelik satırı: { s: { endpoint: "fcm:<cihaz8>", we: "<telefonun tarayıcı uç noktası>", t: "<FCM belirteci>" } }
const FCM_CIHAZ = /^fcm:[0-9a-f]{8}$/;
let fcmOturum = null; // { t: erişim belirteci, exp: ms }

function fcmHesap() {
  try {
    const h = JSON.parse(process.env.FCM_SERVICE_ACCOUNT || "");
    return h && h.client_email && h.private_key && h.project_id ? h : null;
  } catch { return null; }
}

async function fcmErisim(h) {
  if (fcmOturum && fcmOturum.exp > Date.now() + 60000) return fcmOturum.t;
  const now = Math.floor(Date.now() / 1000);
  const ust = b64u(JSON.stringify({ alg: "RS256", typ: "JWT" })) + "." + b64u(JSON.stringify({
    iss: h.client_email, scope: "https://www.googleapis.com/auth/firebase.messaging",
    aud: "https://oauth2.googleapis.com/token", iat: now, exp: now + 3600 }));
  const imza = crypto.sign("sha256", Buffer.from(ust), h.private_key);
  const r = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion: ust + "." + b64u(imza) }),
  });
  const j = await r.json().catch(() => ({}));
  if (!r.ok || !j.access_token) throw new Error("fcm-oauth-" + r.status);
  fcmOturum = { t: j.access_token, exp: Date.now() + (Number(j.expires_in) || 3600) * 1000 };
  return fcmOturum.t;
}

async function fcmGonder(h, belirtec, veri, oncelik, sure) {
  const at = await fcmErisim(h);
  const r = await fetch("https://fcm.googleapis.com/v1/projects/" + encodeURIComponent(h.project_id) + "/messages:send", {
    method: "POST",
    headers: { Authorization: "Bearer " + at, "Content-Type": "application/json" },
    body: JSON.stringify({ message: { token: belirtec, data: veri, android: { priority: oncelik, ttl: sure + "s" } } }),
  });
  let kod = "";
  if (!r.ok) {
    const j = await r.json().catch(() => ({}));
    const ec = ((j.error && j.error.details) || []).find((x) => x && x.errorCode);
    kod = (ec && ec.errorCode) || (j.error && j.error.status) || "";
  }
  return { durum: r.status, kod };
}

// FCM verisi: yalnızca metin alanları (FCM bunu şart koşar)
function fcmVeri(p) {
  const r = p.kayit || {};
  if (p.tablo === "arama") return { tip: "arama", baslik: kisa(r.ad, 50) || "Arama",
    govde: r.video ? "Gelen görüntülü arama" : "Gelen sesli arama", etiket: "a-" + (r.de || "x"),
    kimlik: String(r.id || ""), kisi: String(r.de || ""), video: r.video ? "1" : "0" };
  if (p.tablo === "mesajlar") return { tip: "mesaj", baslik: kisa(r.gonderen_adi, 60) || "DALKAR",
    govde: kisa(onizle(r.metin)) || "Yeni mesaj",
    etiket: "m-" + (/^g(rp)?:/.test(r.alici || "") ? r.alici : (r.gonderen || "x")),
    kimlik: String(r.id || ""), kisi: String(r.gonderen || "") };
  return { tip: "bildirim", baslik: kisa(r.baslik, 60) || "DALKAR",
    govde: kisa(r.tur === "mesaj" ? r.mesaj : String(r.mesaj || "").split("|")[0]) || "Yeni bildirim",
    etiket: "b-" + (r.id || Date.now()) };
}

async function isle(p) {
  if (p && p.test) return { statusCode: 200, body: { ok: true, mesaj: "bildirim aktarıcısı çalışıyor" } };
  const v = p && p.vapid, liste = Array.isArray(p && p.aboneler) ? p.aboneler.slice(0, 200) : [];
  if (!v || !v.pub || !v.priv) return { statusCode: 400, body: { ok: false, hata: "vapid yok" } };
  if (!liste.length) return { statusCode: 200, body: { ok: true, gonderilen: 0, sonuc: [] } };
  const r = p.kayit || {};
  const cagri = p.tablo === "mesajlar" ? String(r.metin || "").match(/^call:(vid|ses):(ok|cevapsiz)/) : null;
  const veri = p.tablo === "arama"
    ? { title: kisa(r.ad, 50) || "Arama", body: r.video ? "📹 Gelen görüntülü arama" : "Gelen sesli arama",
        tag: "m-" + (r.de || "x"), id: "arama-" + (r.id || Date.now()), arama: true, video: !!r.video, cagriId: r.id || "", kisi: r.de || "", url: "/" }
    : p.tablo === "mesajlar"
    ? { title: kisa(r.gonderen_adi, 60) || "DALKAR", body: kisa(onizle(r.metin)) || "Yeni mesaj", tag: "m-" + (/^g(rp)?:/.test(r.alici || "") ? r.alici : (r.gonderen || "x")), id: r.id || null, url: "/",
        cagri: cagri ? { video: cagri[1] === "vid", cevapsiz: cagri[2] === "cevapsiz" } : undefined, kisi: r.gonderen || "" }
    : { title: kisa(r.baslik, 60) || "DALKAR", body: kisa(r.tur === "mesaj" ? r.mesaj : String(r.mesaj || "").split("|")[0]) || "Yeni bildirim", tag: "b-" + (r.id || Date.now()), url: "/" };
  // FCM ile teslim edilen telefona aynı bildirim tarayıcıdan ikinci kez gitmez (o telefonun tarayıcı uç noktası atlanır)
  const h = fcmHesap(), veriF = fcmVeri(p);
  const oncelik = p.tablo === "arama" || p.tablo === "mesajlar" ? "HIGH" : "NORMAL";
  const sure = p.tablo === "arama" ? 60 : 3600;
  const atla = new Set(), fcmSonuc = [];
  for (const x of liste.filter((x) => x && x.s && FCM_CIHAZ.test(String(x.s.endpoint || "")))) {
    const belirtec = typeof x.s.t === "string" ? x.s.t : "";
    if (!h || !belirtec) { fcmSonuc.push({ anahtar: x.anahtar, fcm: "atlandi" }); continue; }
    try {
      const r = await fcmGonder(h, belirtec, veriF, oncelik, sure);
      fcmSonuc.push({ anahtar: x.anahtar, fcm: r.durum, kod: r.kod });
      if (r.durum >= 200 && r.durum < 300 && typeof x.s.we === "string" && x.s.we) atla.add(x.s.we);
    } catch (e) { fcmSonuc.push({ anahtar: x.anahtar, fcm: "hata" }); }
  }
  const webListe = liste.filter((x) => !(x && x.s && FCM_CIHAZ.test(String(x.s.endpoint || "")))
    && !(x && x.s && atla.has(String(x.s.endpoint || ""))));
  const sonuc = await Promise.all(webListe.map(async (x) => {
    try { return { anahtar: x.anahtar, durum: await pushGonder(x.s, veri, v) }; }
    catch (e) { return { anahtar: x.anahtar, durum: -1 }; }
  }));
  const fcmBasarili = fcmSonuc.filter((x) => typeof x.fcm === "number" && x.fcm >= 200 && x.fcm < 300).length;
  return { statusCode: 200, body: { ok: true, gonderilen: fcmBasarili + sonuc.filter((x) => x.durum >= 200 && x.durum < 300).length, sonuc, fcm: fcmSonuc } };
}

module.exports = async (req, res) => {
  let p = req.body;
  if (typeof p === "string") { try { p = JSON.parse(p); } catch { p = {}; } }
  if (req.method === "GET") p = { test: true };
  const r = await isle(p || {});
  res.status(r.statusCode).json(r.body);
};
module.exports.isle = isle;
