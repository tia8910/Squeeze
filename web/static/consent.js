// Squeeze Fit: optional Google Analytics for this website, behind a consent banner.
//
// Nothing from Google loads until the visitor clicks Accept. The choice is kept in this
// browser only (localStorage) and can be changed with "Cookie settings" in the footer.
(function () {
  "use strict";
  const KEY = "sf_cookie_consent";
  const TAG = "GTM-TDNZRWN7";

  globalThis.dataLayer = globalThis.dataLayer || [];
  function gtag() { globalThis.dataLayer.push(arguments); }
  gtag("consent", "default", {
    ad_storage: "denied",
    ad_user_data: "denied",
    ad_personalization: "denied",
    analytics_storage: "denied",
  });

  function read() {
    try { return localStorage.getItem(KEY); } catch (_e) { return null; }
  }
  function write(value) {
    try { localStorage.setItem(KEY, value); } catch (_e) { /* private mode: asked again next visit */ }
  }

  let loaded = false;
  function load() {
    if (loaded) return;
    loaded = true;
    gtag("consent", "update", { analytics_storage: "granted" });
    gtag("js", new Date());
    const s = document.createElement("script");
    s.async = true;
    s.src = "https://www.googletagmanager.com/gtm.js?id=" + TAG;
    document.head.appendChild(s);
  }

  function hide(bar) { if (bar && bar.parentNode) bar.parentNode.removeChild(bar); }

  function ask() {
    if (document.getElementById("cookie-bar")) return;
    const bar = document.createElement("div");
    bar.id = "cookie-bar";
    bar.className = "cookie";
    bar.setAttribute("role", "dialog");
    bar.setAttribute("aria-label", "Cookie choice");
    const text = document.createElement("p");
    text.innerHTML = 'We would like to use Google Analytics cookies to see how this site is used. ' +
      'They are only set if you accept. <a href="/privacy#website">Privacy policy</a>';
    const actions = document.createElement("div");
    const decline = document.createElement("button");
    decline.type = "button";
    decline.className = "btn ghost";
    decline.textContent = "Decline";
    const accept = document.createElement("button");
    accept.type = "button";
    accept.className = "btn primary";
    accept.textContent = "Accept";
    decline.addEventListener("click", function () { write("denied"); hide(bar); });
    accept.addEventListener("click", function () { write("granted"); hide(bar); load(); });
    actions.appendChild(decline);
    actions.appendChild(accept);
    bar.appendChild(text);
    bar.appendChild(actions);
    document.body.appendChild(bar);
  }

  function start() {
    const choice = read();
    if (choice === "granted") load();
    else if (choice !== "denied") ask();
    const settings = document.getElementById("cookie-settings");
    if (settings) {
      settings.addEventListener("click", function (e) {
        e.preventDefault();
        const was = read();
        try { localStorage.removeItem(KEY); } catch (_e) { /* ignore */ }
        // Cookies already set by Google go when the page reloads after a decline.
        if (was === "granted") {
          document.cookie.split(";").forEach(function (c) {
            const name = c.split("=")[0].trim();
            if (name.indexOf("_ga") === 0) {
              document.cookie = name + "=; Max-Age=0; path=/; domain=.squeeze.fit";
              document.cookie = name + "=; Max-Age=0; path=/";
            }
          });
        }
        ask();
      });
    }
  }

  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", start);
  else start();
})();
