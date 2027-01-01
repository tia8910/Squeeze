// The owner's side of the support desk. Everything a member wrote is set as text, not as HTML.
"use strict";
const $ = (id) => document.getElementById(id);
let open = null; // the chat on screen
let last = 0; // the newest message shown
let chats = [];
let timer = 0;

async function api(path, method = "GET", body) {
  const r = await fetch("/api/desk/" + path, {
    method,
    headers: method === "GET" ? {} : { "content-type": "application/json" },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  if (r.status === 401 && path !== "login") show(false);
  const data = await r.json().catch(() => ({}));
  if (!r.ok) throw Object.assign(new Error(data.error || "error"), { status: r.status });
  return data;
}

function el(tag, text, className) {
  const e = document.createElement(tag);
  if (text !== undefined) e.textContent = text;
  if (className) e.className = className;
  return e;
}
const when = (at) => {
  const d = new Date(at);
  const today = d.toDateString() === new Date().toDateString();
  return d.toLocaleString("ar-EG-u-nu-latn", today ? { hour: "numeric", minute: "2-digit" } : { day: "numeric", month: "short", hour: "numeric", minute: "2-digit" });
};

function show(signedIn) {
  $("gate").hidden = signedIn;
  $("desk").hidden = !signedIn;
  clearInterval(timer);
  if (signedIn) timer = setInterval(() => document.hidden || tick(), 4000);
  else $("password").focus();
}

function paintList() {
  const fresh = chats.filter((c) => c.unread).length;
  document.title = (fresh ? `(${fresh}) ` : "") + "دعم Squeeze Fit";
  $("list").replaceChildren(...chats.map((c) => {
    const b = el("button", undefined, "chat");
    b.setAttribute("aria-current", String(c.id === open));
    const top = el("span", undefined, "top");
    const state = c.solved ? "اتحلت" : c.here ? "موجود دلوقتي" : when(c.updated);
    top.append(el("span", c.number), el("span", state, c.here && !c.solved ? "state on" : ""));
    if (c.unread) top.append(el("i", String(c.unread)));
    const title = el("b", c.title);
    title.dir = "auto";
    const words = el("span", c.last, "last");
    words.dir = "auto";
    b.append(top, title, words);
    b.onclick = () => enter(c.id);
    return b;
  }));
  if (!chats.length) $("list").append(el("p", "مفيش محادثات لسه. أول ما مشترك يبعت، هتظهر هنا.", "empty"));
}

function paintChat(c) {
  for (const id of ["head", "talk", "bar", "write"]) $(id).hidden = false;
  $("none").hidden = true;
  $("title").textContent = c.title;
  $("title").dir = "auto";
  $("state").textContent = `${c.number} · ${c.solved ? "اتحلت" : c.here ? "موجود في الشات دلوقتي" : "مش فاتح الشات"}`;
  $("state").className = "state" + (c.here ? " on" : "");
  $("solve").textContent = c.solved ? "افتحها تاني" : "اتحلت";
  $("solve").onclick = () => act(() => api(`chats/${c.id}/state`, "POST", { solved: !c.solved }));
  if (last === 0) {
    $("talk").replaceChildren();
    if (c.details) {
      const d = el("details");
      d.append(el("summary", "بيانات الموبايل"), el("pre", c.details));
      $("talk").append(d);
    }
  }
  const near = $("talk").scrollHeight - $("talk").scrollTop - $("talk").clientHeight < 120;
  for (const m of c.messages) {
    if (m.n <= last) continue;
    const s = el("div", undefined, "say" + (m.team ? " team" : ""));
    const t = el("div", m.text);
    t.dir = "auto";
    s.append(t, el("time", when(m.at)));
    $("talk").append(s);
  }
  if (c.messages.length) {
    if (near || last === 0) $("talk").scrollTop = $("talk").scrollHeight;
    last = Math.max(last, c.messages.at(-1).n);
  }
}

async function enter(id) {
  open = id;
  last = 0;
  $("fault").textContent = "";
  $("desk").classList.add("in");
  await tick();
}

async function tick() {
  const id = open;
  try {
    if (id) {
      const c = await api(`chats/${id}?after=${last}`);
      if (id === open) paintChat(c);
    }
    chats = (await api("chats")).chats;
    paintList();
  } catch (e) {
    if (e.status === 404 && id) leave();
  }
}

function leave() {
  open = null;
  for (const id of ["head", "talk", "bar", "write"]) $(id).hidden = true;
  $("none").hidden = false;
  $("desk").classList.remove("in");
  paintList();
}

async function act(what) {
  $("fault").textContent = "";
  try {
    await what();
    await tick();
    return true;
  } catch {
    $("fault").textContent = "ما اتبعتش. جرّب تاني.";
    return false;
  }
}

$("login").onsubmit = async (e) => {
  e.preventDefault();
  $("wrong").textContent = "";
  try {
    await api("login", "POST", { password: $("password").value });
    $("password").value = "";
    begin();
  } catch (x) {
    $("wrong").textContent = x.status === 503
      ? "كلمة السر لسه متحطتش في Cloudflare، أو أقصر من 12 حرف."
      : x.status === 429 ? "محاولات كتير. استنى ربع ساعة." : x.status === 401 ? "كلمة السر غلط." : "مفيش اتصال. جرّب تاني.";
  }
};
$("out").onclick = () => api("logout", "POST", {}).finally(() => show(false));
$("back").onclick = leave;
$("remove").onclick = () => {
  const id = open;
  if (confirm("تمسح المحادثة دي عندك وعند المستخدم؟")) act(() => api(`chats/${id}`, "DELETE"));
};
$("write").onsubmit = async (e) => {
  e.preventDefault();
  const text = $("text").value.trim();
  const button = e.target.querySelector("button");
  if (!text || button.disabled) return;
  button.disabled = true;
  const id = open;
  if (await act(() => api(`chats/${id}?after=${last}`, "POST", { text }))) $("text").value = "";
  button.disabled = false;
  $("text").focus();
};
$("text").onkeydown = (e) => {
  // Enter sends from a keyboard; on a phone it starts a new line.
  if (e.key === "Enter" && !e.shiftKey && matchMedia("(pointer:fine)").matches) {
    e.preventDefault();
    $("write").requestSubmit();
  }
};
document.addEventListener("visibilitychange", () => document.hidden || $("desk").hidden || tick());

// Notifications: the browser's own push service, with no words in the push.
async function pushState() {
  if (!("serviceWorker" in navigator) || !("PushManager" in window)) return;
  const worker = await navigator.serviceWorker.register("/desk-worker.js", { scope: "/desk" });
  const has = await worker.pushManager.getSubscription();
  if (has && Notification.permission === "granted") await api("push", "POST", { endpoint: has.endpoint });
  else if (Notification.permission !== "denied") $("ring").hidden = false;
}
$("ring").onclick = async () => {
  if (await Notification.requestPermission() !== "granted") return;
  const { key } = await api("push");
  const bytes = Uint8Array.from(atob(key.replaceAll("-", "+").replaceAll("_", "/")), (c) => c.charCodeAt(0));
  const worker = await navigator.serviceWorker.ready;
  const made = await worker.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: bytes });
  await api("push", "POST", { endpoint: made.endpoint });
  $("ring").hidden = true;
};

async function begin() {
  try {
    chats = (await api("chats")).chats;
    show(true);
    paintList();
    pushState().catch(() => {});
  } catch {
    show(false);
  }
}
begin();
