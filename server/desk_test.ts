import { DatabaseSync } from "node:sqlite";
import { Desk, LIMITS, type Sql } from "./desk.ts";

const PASSWORD = "a long enough password";

function assert(ok: unknown, message = "assertion failed"): asserts ok {
  if (!ok) throw new Error(message);
}
function equal(a: unknown, b: unknown) {
  assert(JSON.stringify(a) === JSON.stringify(b), `${JSON.stringify(a)} is not ${JSON.stringify(b)}`);
}

function setUp(password: string | undefined = PASSWORD) {
  const db = new DatabaseSync(":memory:");
  const sql: Sql = {
    exec(query, ...values) {
      const rows = db.prepare(query).all(...values);
      return { toArray: () => rows.map((r) => ({ ...r })) };
    },
  };
  const time = { now: 1_800_000_000_000 };
  const pushes: Request[] = [];
  const desk = new Desk(sql, { password, now: () => time.now, push: (r) => (pushes.push(r), Promise.resolve(new Response(null, { status: 201 }))) });
  async function call(method: string, path: string, body?: unknown, headers: Record<string, string> = {}) {
    const r = await desk.handle(
      new Request("https://squeeze.fit/api/" + path, {
        method,
        headers: { "content-type": "application/json", "cf-connecting-ip": "1.1.1.1", ...headers },
        body: body === undefined ? undefined : JSON.stringify(body),
      }),
    );
    return { status: r.status, cookie: r.headers.get("set-cookie") ?? "", data: await r.json() };
  }
  const start = async (ip = "2.2.2.2", text = "It does not work") => {
    const r = await call("POST", "support", { number: "SQ-ABC234", title: "Google backup", text, details: "App: 8.2", lang: "ar" }, { "cf-connecting-ip": ip });
    return { ...r, auth: { authorization: "Bearer " + r.data.key } };
  };
  const signIn = async () => ({ cookie: (await call("POST", "desk/login", { password: PASSWORD })).cookie.split(";")[0] });
  return { call, start, signIn, desk, time, pushes };
}

Deno.test("a member and the owner talk both ways", async () => {
  const { call, start, signIn } = setUp();
  const chat = await start();
  equal(chat.status, 201);
  const owner = await signIn();
  const list = (await call("GET", "desk/chats", undefined, owner)).data.chats;
  equal([list.length, list[0].unread, list[0].last, list[0].here], [1, 1, "It does not work", false]);
  const said = await call("POST", `desk/chats/${chat.data.id}`, { text: "Tap Reconnect" }, owner);
  equal(said.data.details, "App: 8.2");
  const seen = (await call("GET", `support/${chat.data.id}`, undefined, chat.auth)).data;
  equal(seen.messages.map((m: { team: boolean; text: string }) => [m.team, m.text]), [[false, "It does not work"], [true, "Tap Reconnect"]]);
  equal((await call("GET", `support/${chat.data.id}?after=${seen.messages[1].n}`, undefined, chat.auth)).data.messages, []);
  const again = (await call("GET", "desk/chats", undefined, owner)).data.chats[0];
  equal([again.unread, again.here], [0, true]);
  // Solved by either side, and open again with a new word from the member.
  await call("POST", `support/${chat.data.id}/state`, { solved: true }, chat.auth);
  equal((await call("GET", `desk/chats/${chat.data.id}`, undefined, owner)).data.solved, true);
  equal((await call("POST", `support/${chat.data.id}`, { text: "It came back" }, chat.auth)).data.solved, false);
});

Deno.test("nobody reads a chat without its key or the password", async () => {
  const { call, start } = setUp();
  const one = await start();
  const two = await start();
  for (const headers of [{}, { authorization: "Bearer x" }, two.auth, { authorization: "Bearer " }]) {
    for (const method of ["GET", "DELETE"]) equal((await call(method, `support/${one.data.id}`, undefined, headers)).status, 404);
    equal((await call("POST", `support/${one.data.id}`, { text: "hi" }, headers)).status, 404);
  }
  equal((await call("GET", "support/unknown", undefined, one.auth)).status, 404);
  for (const cookie of ["", "__Host-desk=", "__Host-desk=9999999999999.x", "__Host-desk=9999999999999"]) {
    for (const path of ["desk/chats", `desk/chats/${one.data.id}`, "desk/push"]) equal((await call("GET", path, undefined, { cookie })).status, 401);
  }
  const all = JSON.stringify(one.data);
  assert(!all.includes("hash"));
});

Deno.test("the password is guarded", async () => {
  const { call, signIn, time } = setUp();
  const good = await signIn();
  for (let i = 0; i < LIMITS.loginsPerQuarter; i++) equal((await call("POST", "desk/login", { password: "guess" + i })).status, 401);
  equal((await call("POST", "desk/login", { password: PASSWORD })).status, 429);
  equal((await call("GET", "desk/chats", undefined, good)).status, 200);
  time.now += (LIMITS.sessionDays + 1) * 86_400_000;
  equal((await call("GET", "desk/chats", undefined, good)).status, 401);
  // With no password, or a short one, the desk is shut and takes no messages.
  for (const weak of ["", "short"]) {
    const shut = setUp(weak);
    equal((await shut.call("POST", "desk/login", { password: weak })).status, 503);
    equal((await shut.start()).status, 503);
  }
});

Deno.test("floods and odd input are refused", async () => {
  const { call, start } = setUp();
  let chat = await start();
  for (let i = 1; i < LIMITS.startsPerHour; i++) chat = await start();
  equal((await start()).status, 429);
  equal((await start("3.3.3.3")).status, 201);
  equal((await call("POST", "support", { number: "x", text: "a" })).status, 400);
  equal((await call("POST", "support", [1])).status, 400);
  equal((await call("POST", "support", { number: "SQ-ABC234", text: "a" }, { "content-type": "text/plain" })).status, 415);
  equal((await call("POST", "support", { number: "SQ-ABC234", text: "a".repeat(LIMITS.body) })).status, 413);
  equal((await call("POST", `support/${chat.data.id}`, { text: "  \u0000 " }, chat.auth)).status, 400);
  equal((await call("PUT", `support/${chat.data.id}`, {}, chat.auth)).status, 405);
  const long = await call("POST", `support/${chat.data.id}`, { text: "b".repeat(5000) + "'; DROP TABLE chats; --" }, chat.auth);
  equal(long.data.messages.at(-1).text.length, LIMITS.text);
});

Deno.test("chats go when asked, and after their time", async () => {
  const { call, start, signIn, desk, time } = setUp();
  const gone = await start();
  equal((await call("DELETE", `support/${gone.data.id}`, undefined, gone.auth)).data, { deleted: true });
  equal((await call("GET", `support/${gone.data.id}`, undefined, gone.auth)).status, 404);
  await start();
  time.now += (LIMITS.keepDays - 1) * 86_400_000;
  const fresh = await start();
  desk.sweep();
  equal((await call("GET", "desk/chats", undefined, await signIn())).data.chats.length, 2);
  time.now += 2 * 86_400_000;
  desk.sweep();
  const owner = await signIn();
  equal((await call("GET", "desk/chats", undefined, owner)).data.chats.map((c: { id: string }) => c.id), [fresh.data.id]);
  equal((await call("DELETE", `desk/chats/${fresh.data.id}`, undefined, owner)).data, { deleted: true });
});

Deno.test("a new message rings the owner's browser, without its words", async () => {
  const { call, start, signIn, pushes } = setUp();
  const owner = await signIn();
  const { key } = (await call("GET", "desk/push", undefined, owner)).data;
  equal((await call("GET", "desk/push", undefined, owner)).data.key, key);
  for (const endpoint of ["http://fcm.googleapis.com/x", "https://evil.example/googleapis.com", "https://localhost/", 4]) {
    equal((await call("POST", "desk/push", { endpoint }, owner)).status, 400);
  }
  await call("POST", "desk/push", { endpoint: "https://fcm.googleapis.com/fcm/send/abc" }, owner);
  await start();
  equal(pushes.length, 1);
  equal(await pushes[0].text(), "");
  const [, token, k] = /^vapid t=(.+), k=(.+)$/.exec(pushes[0].headers.get("authorization")!)!;
  equal(k, key);
  const raw = (s: string) => Uint8Array.from(atob(s.replaceAll("-", "+").replaceAll("_", "/")), (c) => c.charCodeAt(0));
  const [head, claim, signature] = token.split(".");
  const publicKey = await crypto.subtle.importKey("raw", raw(key), { name: "ECDSA", namedCurve: "P-256" }, false, ["verify"]);
  assert(await crypto.subtle.verify({ name: "ECDSA", hash: "SHA-256" }, publicKey, raw(signature), new TextEncoder().encode(`${head}.${claim}`)));
});
