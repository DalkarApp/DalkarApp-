// DALKAR bildirim servisi
self.addEventListener("install",function(){ self.skipWaiting(); });
self.addEventListener("activate",function(e){ e.waitUntil(self.clients.claim()); });
self.addEventListener("push",function(e){
  // Gelen veriyi güvenle ayrıştır: JSON ise nesne, düz metinse gövde olarak kullan
  let d={};
  try{ d=e.data?e.data.json():{}; }
  catch(x){ let t=""; try{ t=e.data?e.data.text():""; }catch(y){} d={title:"DALKAR",body:t}; }
  if(!d||typeof d!=="object") d={body:String(d||"")};
  const baslik=String(d.title||"DALKAR");
  const secenek={
    body:String(d.body||""),
    icon:"/logo-192.png",
    badge:"/logo-192.png",
    tag:d.tag||"dalkar",
    renotify:true,
    data:{url:d.url||"./"}
  };
  e.waitUntil((async function(){
    const list=await self.clients.matchAll({type:"window",includeUncontrolled:true});
    // Uygulama açık ve ekrandaysa kullanıcı zaten görüyor; yine de başka durumda mutlaka bildirim göster
    if(list.some(function(c){ return c.visibilityState==="visible"&&c.focused; })) return;
    await self.registration.showNotification(baslik,secenek);
  })());
});
self.addEventListener("notificationclick",function(e){
  e.notification.close();
  e.waitUntil((async function(){
    const list=await self.clients.matchAll({type:"window",includeUncontrolled:true});
    for(const c of list){ if("focus" in c){ return c.focus(); } }
    return self.clients.openWindow((e.notification.data&&e.notification.data.url)||"./");
  })());
});
// Kurulabilir uygulama için fetch dinleyicisi (ağdan olduğu gibi geçirir)
self.addEventListener("fetch",function(e){
  // Sayfa gezintilerinde ağdan al; ağ yoksa (çevrimdışı) basit bir yedek yanıt ver. Diğer istekler (API, resim) olduğu gibi geçer.
  if(e.request.mode==="navigate"){
    e.respondWith(fetch(e.request).catch(function(){
      return new Response("<!doctype html><meta charset=utf-8><meta name=viewport content='width=device-width'><body style='background:#0d1016;color:#f2f3f5;font-family:sans-serif;text-align:center;padding:40px'><h2>DALKAR</h2><p>İnternet bağlantısı yok. Bağlanınca yeniden deneyin.</p>",{headers:{"Content-Type":"text/html; charset=utf-8"}});
    }));
  }
});
