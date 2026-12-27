// Squeeze Fit: Google Analytics for this website with Google Consent Mode (advanced).
//
// This file runs before Google Tag Manager and sets every kind of storage to "denied".
// Google then sends cookieless, anonymous pings only. Cookies are set only after the visitor
// clicks Accept. The choice is kept in this browser (localStorage) and can be changed with
// "Cookie settings" in the footer.
(function () {
  "use strict";
  const KEY = "sf_cookie_consent";

  globalThis.dataLayer = globalThis.dataLayer || [];
  function gtag() { globalThis.dataLayer.push(arguments); }
  gtag("consent", "default", {
    ad_storage: "denied",
    ad_user_data: "denied",
    ad_personalization: "denied",
    analytics_storage: "denied",
  });
  gtag("set", "ads_data_redaction", true);
  gtag("set", "url_passthrough", false);

  function read() {
    try { return localStorage.getItem(KEY); } catch (_e) { return null; }
  }
  function write(value) {
    try { localStorage.setItem(KEY, value); } catch (_e) { /* private mode: asked again next visit */ }
  }

  let granted = false;
  function grant() {
    if (granted) return;
    granted = true;
    gtag("consent", "update", { analytics_storage: "granted" });
  }

  // Before the page's Tag Manager script reads the queue: a returning visitor who accepted.
  if (read() === "granted") grant();
  gtag("js", new Date());

  function hide(bar) { if (bar && bar.parentNode) bar.parentNode.removeChild(bar); }

  function ask() {
    if (document.getElementById("cookie-bar")) return;
    const bar = document.createElement("div");
    bar.id = "cookie-bar";
    bar.className = "cookie";
    bar.setAttribute("role", "dialog");
    const arabic = document.documentElement.lang === "ar";
    bar.setAttribute("aria-label", arabic ? "ملفات الارتباط" : "Cookie choice");
    const text = document.createElement("p");
    text.innerHTML = arabic
      ? 'نود استخدام ملفات ارتباط Google Analytics لنعرف كيف يُستخدم الموقع. لا تُحفظ إلا إذا وافقت، ودونها يصل Google عدّ مجهول الهوية فقط. <a href="/privacy#website">سياسة الخصوصية (بالإنجليزية)</a>'
      : 'We would like to use Google Analytics cookies to see how this site is used. ' +
      'They are only set if you accept. Without them Google gets anonymous counts only. <a href="/privacy#website">Privacy policy</a>';
    const actions = document.createElement("div");
    const decline = document.createElement("button");
    decline.type = "button";
    decline.className = "btn ghost";
    decline.textContent = arabic ? "رفض" : "Decline";
    const accept = document.createElement("button");
    accept.type = "button";
    accept.className = "btn primary";
    accept.textContent = arabic ? "موافق" : "Accept";
    decline.addEventListener("click", function () { write("denied"); hide(bar); });
    accept.addEventListener("click", function () { write("granted"); hide(bar); grant(); });
    actions.appendChild(decline);
    actions.appendChild(accept);
    bar.appendChild(text);
    bar.appendChild(actions);
    document.body.appendChild(bar);
  }

  function start() {
    const choice = read();
    if (choice !== "granted" && choice !== "denied") ask();
    const settings = document.getElementById("cookie-settings");
    if (settings) {
      settings.addEventListener("click", function (e) {
        e.preventDefault();
        const was = read();
        try { localStorage.removeItem(KEY); } catch (_e) { /* ignore */ }
        // Remove cookies Google already set, then reload so the page starts again as denied.
        if (was === "granted") {
          document.cookie.split(";").forEach(function (c) {
            const name = c.split("=")[0].trim();
            if (name.indexOf("_ga") === 0) {
              document.cookie = name + "=; Max-Age=0; path=/; domain=.squeeze.fit";
              document.cookie = name + "=; Max-Age=0; path=/";
            }
          });
        }
        if (was === "granted") { location.reload(); return; }
        ask();
      });
    }
  }

  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", start);
  else start();
})();
