// DALKAR bildirim servisi (Vercel Function) — dış paket gerektirmez (Web Push + VAPID, node:crypto)
const crypto = require("node:crypto");
const b64u = (b) => Buffer.from(b).toString("base64url");
const unb64u = (s) => Buffer.from(s, "base64url");
const SB = () => process.env.SUPABASE_URL;
const KEY = () => process.env.SUPABASE_SERVICE_ROLE_KEY;
const H = () => ({ apikey: KEY(), Authorization: "Bearer " + KEY(), "Content-Type": "application/json" });
const kisa = (t, n = 140) => String(t || "").replace(/\s+/g, " ").trim().slice(0, n);
// Sohbetteki özel kodları okunur metne çevir (uygulamadaki chatOnizle ile aynı)
const onizle = (t) => {
  t = String(t || "");
  const c = t.match(/^call:(vid|ses):(ok|cevapsiz)/);
  if (c) return (c[1] === "vid" ? "📹 Görüntülü arama" : "📞 Sesli arama") + (c[2] === "cevapsiz" ? " (cevapsız)" : "");
  return t.replace(/\[\[F\|[^|\]]*\|(img|dosya|ses)\|([^|\]]*)\|\d+\]\]|\[\[L\|[-\d.]+\|[-\d.]+\]\]/g, (m, tur, ad) =>
    m.startsWith("[[L|") ? "📍 Konum" : tur === "img" ? "📷 Fotoğraf" : tur === "ses" ? "🎤 Ses mesajı" : "📎 " + ad);
};

function hkdf(salt, ikm, info, len) { return Buffer.from(crypto.hkdfSync("sha256", ikm, salt, info, len)); }

function vapidJwt(aud) {
  const pub = unb64u(process.env.VAPID_PUBLIC_KEY);
  const key = crypto.createPrivateKey({ key: { kty: "EC", crv: "P-256", d: process.env.VAPID_PRIVATE_KEY, x: b64u(pub.subarray(1, 33)), y: b64u(pub.subarray(33, 65)) }, format: "jwk" });
  const ust = b64u(JSON.stringify({ typ: "JWT", alg: "ES256" })) + "." + b64u(JSON.stringify({ aud, exp: Math.floor(Date.now() / 1000) + 12 * 3600, sub: "mailto:dalkardemircelik@gmail.com" }));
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

async function pushGonder(abone, veri) {
  const u = new URL(abone.endpoint);
  const r = await fetch(abone.endpoint, {
    method: "POST",
    headers: {
      TTL: "86400", Urgency: "high", "Content-Encoding": "aes128gcm", "Content-Type": "application/octet-stream",
      Authorization: "vapid t=" + vapidJwt(u.origin) + ", k=" + process.env.VAPID_PUBLIC_KEY,
    },
    body: sifrele(abone, JSON.stringify(veri)),
  });
  return r.status;
}

async function abonelikler(onek) {
  const r = await fetch(SB() + "/rest/v1/sistem_ayar?anahtar=like." + encodeURIComponent(onek) + "*&select=anahtar,deger", { headers: H() });
  return r.ok ? await r.json() : [];
}

async function gonder(liste, veri) {
  let ok = 0;
  await Promise.all(liste.map(async (x) => {
    try {
      const o = JSON.parse(x.deger);
      const st = await pushGonder(o.s, veri);
      if (st >= 200 && st < 300) ok++;
      else if (st === 404 || st === 410) await fetch(SB() + "/rest/v1/sistem_ayar?anahtar=eq." + encodeURIComponent(x.anahtar), { method: "DELETE", headers: H() });
    } catch (e) { /* bozuk abonelik: atla */ }
  }));
  return ok;
}

async function isle(event) {
  const q = event.queryStringParameters || {};
  if (!process.env.PUSH_SIR || (q.s !== process.env.PUSH_SIR && event.sir !== process.env.PUSH_SIR)) return { statusCode: 401, body: "yetkisiz" };
  if (q.test === "1") return { statusCode: 200, body: "calisiyor; ortam: " + ["SUPABASE_URL", "SUPABASE_SERVICE_ROLE_KEY", "VAPID_PUBLIC_KEY", "VAPID_PRIVATE_KEY"].map((k) => k + "=" + (process.env[k] ? "var" : "YOK")).join(", ") };
  let p; try { p = JSON.parse(event.body || ""); } catch { return { statusCode: 200, body: "bos" }; }
  const t = p.table, r = p.record;
  if (p.type !== "INSERT" || !r) return { statusCode: 200, body: "atla" };

  if (t === "mesajlar") {
    const alici = r.alici || "";
    if (alici === "sys" || !alici) return { statusCode: 200, body: "atla" };
    let liste = [];
    if (alici.startsWith("g:")) {
      const g = await fetch(SB() + "/rest/v1/sistem_ayar?anahtar=eq." + encodeURIComponent("cgrup:" + alici.slice(2)) + "&select=deger", { headers: H() });
      const gj = g.ok ? await g.json() : [];
      let uyeler = []; try { uyeler = JSON.parse(gj[0].deger).uyeler || []; } catch { /* yok */ }
      for (const k of uyeler) if (k !== r.gonderen) liste = liste.concat(await abonelikler("push:" + k + ":"));
    } else if (alici.startsWith("grp:")) {
      const tip = alici.slice(4);
      const hepsi = await abonelikler("push:");
      liste = hepsi.filter((x) => { try { const o = JSON.parse(x.deger); return o.t === tip && o.k !== r.gonderen; } catch { return false; } });
    } else liste = await abonelikler("push:" + alici + ":");
    const n = await gonder(liste, { title: r.gonderen_adi || "DALKAR", body: kisa(onizle(r.metin)), tag: "m-" + (r.gonderen || "x"), url: "./" });
    return { statusCode: 200, body: "ok " + n + "/" + liste.length };
  }
  if (t === "bildirimler") {
    if (!r.alici_id) return { statusCode: 200, body: "atla" };
    const liste = await abonelikler("push:k:" + r.alici_id + ":");
    const n = await gonder(liste, { title: kisa(r.baslik, 60) || "DALKAR", body: kisa(r.mesaj), tag: "b-" + r.id, url: "./" });
    return { statusCode: 200, body: "ok " + n + "/" + liste.length };
  }
  return { statusCode: 200, body: "atla" };
};

module.exports = async (req, res) => {
  const body = typeof req.body === "string" ? req.body : JSON.stringify(req.body || {});
  const r = await isle({ queryStringParameters: req.query || {}, sir: req.headers["x-push-sir"], body });
  res.status(r.statusCode).send(r.body);
};
