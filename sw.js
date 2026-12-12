// DALKAR bildirim servisi
self.addEventListener("install",function(){ self.skipWaiting(); });
self.addEventListener("activate",function(e){ e.waitUntil(self.clients.claim()); });
self.addEventListener("push",function(e){
  let d={}; try{ d=e.data?e.data.json():{}; }catch(x){ d={title:"DALKAR",body:e.data?e.data.text():""}; }
  e.waitUntil((async function(){
    const list=await self.clients.matchAll({type:"window",includeUncontrolled:true});
    if(list.some(function(c){ return c.visibilityState==="visible"&&c.focused; })) return;
    await self.registration.showNotification(d.title||"DALKAR",{body:d.body||"",tag:d.tag||"dalkar",renotify:true,data:{url:d.url||"./"}});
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
