// Shows that a member wrote. The words stay on the server until the owner opens the page.
self.addEventListener("push", (e) => {
  e.waitUntil(self.registration.showNotification("دعم Squeeze Fit", {
    body: "مشترك Pro بعتلك رسالة",
    icon: "/static/icon-180.png",
    tag: "support",
    renotify: true,
    lang: "ar",
    dir: "rtl",
  }));
});
self.addEventListener("notificationclick", (e) => {
  e.notification.close();
  e.waitUntil(
    self.clients.matchAll({ type: "window", includeUncontrolled: true }).then((all) => {
      const there = all.find((c) => new URL(c.url).pathname === "/desk");
      return there ? there.focus() : self.clients.openWindow("/desk");
    }),
  );
});
