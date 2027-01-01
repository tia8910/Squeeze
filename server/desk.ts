/**
 * The support desk: live chats between Pro members in the app and the one person who answers.
 *
 * Everything is in this file except how Cloudflare runs it (index.ts), so the tests run it in Deno.
 * A chat is opened with no name and no account: the app gets a random key, and only that key or
 * the owner's password opens the chat. Chats are deleted 90 days after their last message.
 */

/** The part of a Durable Object's SQLite that is used here. */
export interface Sql {
  // deno-lint-ignore no-explicit-any
  exec(query: string, ...values: any[]): { toArray(): any[] };
}

export interface Config {
  /** The owner's password, set as a secret in Cloudflare. With none, the desk stays shut. */
  password?: string;
  now?: () => number;
  /** Sends a request to a browser's push service. */
  push?: (request: Request) => Promise<Response>;
}

export const LIMITS = {
  title: 120,
  text: 2000,
  details: 2500,
  body: 16_000,
  messages: 500,
  startsPerHour: 5,
  startsPerDay: 300,
  messagesPerHour: 120,
  loginsPerQuarter: 5,
  loginsPerHour: 200,
  password: 12,
  keepDays: 90,
  sessionDays: 30,
};

const DAY = 86_400_000;
const HOUR = 3_600_000;
const COOKIE = "__Host-desk";

const utf8 = new TextEncoder();
const b64url = (bytes: Uint8Array) =>
  btoa(String.fromCharCode(...bytes)).replaceAll("+", "-").replaceAll("/", "_").replaceAll("=", "");
const random = (bytes: number) => b64url(crypto.getRandomValues(new Uint8Array(bytes)));
const sha256 = async (text: string) => b64url(new Uint8Array(await crypto.subtle.digest("SHA-256", utf8.encode(text))));

/** Compares two digests without stopping at the first difference. */
function same(a: string, b: string): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

const reply = (data: unknown, status = 200, headers: Record<string, string> = {}) =>
  new Response(JSON.stringify(data), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": "no-store",
      "x-content-type-options": "nosniff",
      ...headers,
    },
  });
const refuse = (status: number, error: string) => reply({ error }, status);

class Refusal extends Error {
  constructor(readonly status: number, readonly code: string) {
    super(code);
  }
}

/** Text as sent, without control characters, cut to its limit. */
function words(value: unknown, max: number): string {
  if (typeof value !== "string") return "";
  // deno-lint-ignore no-control-regex
  return value.replace(/[\u0000-\u0008\u000b-\u001f\u007f\u202a-\u202e\u2066-\u2069]/g, "").trim().slice(0, max);
}

async function json(request: Request): Promise<Record<string, unknown>> {
  // A page on another site cannot send this type without asking first, and is not allowed to.
  if (!request.headers.get("content-type")?.startsWith("application/json")) throw new Refusal(415, "type");
  const text = await request.text();
  if (text.length > LIMITS.body) throw new Refusal(413, "too_long");
  try {
    const data = JSON.parse(text);
    if (data && typeof data === "object" && !Array.isArray(data)) return data;
  } catch { /* said below */ }
  throw new Refusal(400, "json");
}

export class Desk {
  private readonly now: () => number;
  /** How often each address asked, kept in memory only: addresses are not stored. */
  private readonly asked = new Map<string, number[]>();
  /** When each chat was last read by the app, to show who is there now. */
  private readonly here = new Map<string, number>();

  constructor(private readonly sql: Sql, private readonly config: Config) {
    this.now = config.now ?? Date.now;
    sql.exec(`CREATE TABLE IF NOT EXISTS chats (
      id TEXT PRIMARY KEY, key_hash TEXT NOT NULL, number TEXT NOT NULL, title TEXT NOT NULL, details TEXT NOT NULL,
      lang TEXT NOT NULL, created INTEGER NOT NULL, updated INTEGER NOT NULL, solved INTEGER NOT NULL DEFAULT 0, unread INTEGER NOT NULL DEFAULT 0)`);
    sql.exec(`CREATE TABLE IF NOT EXISTS messages (
      n INTEGER PRIMARY KEY AUTOINCREMENT, chat TEXT NOT NULL, team INTEGER NOT NULL, text TEXT NOT NULL, at INTEGER NOT NULL)`);
    sql.exec("CREATE INDEX IF NOT EXISTS messages_chat ON messages (chat, n)");
    sql.exec("CREATE TABLE IF NOT EXISTS settings (name TEXT PRIMARY KEY, value TEXT NOT NULL)");
    sql.exec("CREATE TABLE IF NOT EXISTS pushes (endpoint TEXT PRIMARY KEY)");
  }

  async handle(request: Request): Promise<Response> {
    const url = new URL(request.url);
    const ip = request.headers.get("cf-connecting-ip") ?? "local";
    const path = url.pathname.split("/").filter(Boolean).slice(1);
    try {
      if (path[0] === "support") return await this.app(request, path.slice(1), url, ip);
      if (path[0] === "desk") return await this.owner(request, path.slice(1), url, ip);
      return refuse(404, "not_found");
    } catch (e) {
      if (e instanceof Refusal) return refuse(e.status, e.code);
      console.error("desk", e instanceof Error ? e.message : "error");
      return refuse(500, "error");
    }
  }

  // ── The app ────────────────────────────────────────────────────────────────

  private async app(request: Request, path: string[], url: URL, ip: string): Promise<Response> {
    if (path.length === 0) {
      if (request.method !== "POST") return refuse(405, "method");
      return await this.start(await json(request), ip);
    }
    const chat = await this.mine(path[0], request);
    if (path.length === 2 && path[1] === "state" && request.method === "POST") {
      const solved = (await json(request)).solved === true ? 1 : 0;
      this.sql.exec("UPDATE chats SET solved = ?, updated = ? WHERE id = ?", solved, this.now(), chat.id);
      return reply({ solved: solved === 1 });
    }
    if (path.length !== 1) return refuse(404, "not_found");
    switch (request.method) {
      case "GET":
        this.here.set(chat.id, this.now());
        return reply(this.read(chat.id, url));
      case "POST": {
        const text = words((await json(request)).text, LIMITS.text);
        if (!text) return refuse(400, "empty");
        this.limit(`say ${ip}`, LIMITS.messagesPerHour, HOUR);
        this.add(chat.id, text, false);
        await this.ring();
        return reply(this.read(chat.id, url));
      }
      case "DELETE":
        this.remove(chat.id);
        return reply({ deleted: true });
      default:
        return refuse(405, "method");
    }
  }

  private async start(data: Record<string, unknown>, ip: string): Promise<Response> {
    const text = words(data.text, LIMITS.text);
    const title = words(data.title, LIMITS.title) || text.split("\n")[0].slice(0, LIMITS.title);
    const number = words(data.number, 12);
    if (!text && !title) return refuse(400, "empty");
    if (!/^SQ-[0-9A-Z]{6}$/.test(number)) return refuse(400, "number");
    // A desk nobody can open would take messages and leave them unread.
    if (!this.open()) return refuse(503, "closed");
    this.limit(`start ${ip}`, LIMITS.startsPerHour, HOUR);
    const today = this.sql.exec("SELECT COUNT(*) AS c FROM chats WHERE created > ?", this.now() - DAY).toArray()[0].c;
    if (today >= LIMITS.startsPerDay) return refuse(429, "busy");
    const id = random(12);
    const key = random(32);
    this.sql.exec(
      "INSERT INTO chats (id, key_hash, number, title, details, lang, created, updated) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
      id, await sha256(key), number, title, words(data.details, LIMITS.details), data.lang === "ar" ? "ar" : "en", this.now(), this.now(),
    );
    this.add(id, text || title, false);
    await this.ring();
    return reply({ id, key }, 201);
  }

  /** The chat [id], when the request holds its key. A wrong key and a missing chat look the same. */
  private async mine(id: string, request: Request): Promise<{ id: string }> {
    const key = request.headers.get("authorization")?.replace(/^Bearer /, "") ?? "";
    const row = this.sql.exec("SELECT id, key_hash FROM chats WHERE id = ?", id).toArray()[0];
    if (!same(row?.key_hash ?? "", await sha256(key))) throw new Refusal(404, "not_found");
    return row;
  }

  private read(id: string, url: URL) {
    const after = Number(url.searchParams.get("after")) || 0;
    const chat = this.sql.exec("SELECT solved FROM chats WHERE id = ?", id).toArray()[0];
    const messages = this.sql.exec("SELECT n, team, text, at FROM messages WHERE chat = ? AND n > ? ORDER BY n", id, after).toArray();
    return { solved: chat.solved === 1, messages: messages.map((m) => ({ n: m.n, team: m.team === 1, text: m.text, at: m.at })) };
  }

  private add(id: string, text: string, team: boolean) {
    const count = this.sql.exec("SELECT COUNT(*) AS c FROM messages WHERE chat = ?", id).toArray()[0].c;
    if (count >= LIMITS.messages) throw new Refusal(429, "full");
    this.sql.exec("INSERT INTO messages (chat, team, text, at) VALUES (?, ?, ?, ?)", id, team ? 1 : 0, text, this.now());
    // A new word from the member opens a solved chat again.
    this.sql.exec(
      team ? "UPDATE chats SET updated = ?, unread = 0 WHERE id = ?" : "UPDATE chats SET updated = ?, unread = unread + 1, solved = 0 WHERE id = ?",
      this.now(), id,
    );
  }

  private remove(id: string) {
    this.sql.exec("DELETE FROM messages WHERE chat = ?", id);
    this.sql.exec("DELETE FROM chats WHERE id = ?", id);
    this.here.delete(id);
  }

  /** Deletes chats nobody wrote in for [LIMITS.keepDays] days. */
  sweep() {
    const old = this.now() - LIMITS.keepDays * DAY;
    for (const { id } of this.sql.exec("SELECT id FROM chats WHERE updated < ?", old).toArray()) this.remove(id);
  }

  // ── The owner ──────────────────────────────────────────────────────────────

  private open(): boolean {
    return (this.config.password?.length ?? 0) >= LIMITS.password;
  }

  private async owner(request: Request, path: string[], url: URL, ip: string): Promise<Response> {
    if (!this.open()) return refuse(503, "no_password");
    const post = request.method === "POST";
    if (path[0] === "login" && post) return await this.login(await json(request), ip);
    if (!await this.signedIn(request)) return refuse(401, "sign_in");
    if (path[0] === "logout" && post) {
      return reply({ ok: true }, 200, { "set-cookie": `${COOKIE}=; Path=/; Max-Age=0; Secure; HttpOnly; SameSite=Strict` });
    }
    if (path[0] === "push") {
      if (request.method === "GET") return reply({ key: (await this.vapid()).publicKey });
      if (post) return this.subscribe(await json(request));
    }
    if (path[0] !== "chats") return refuse(404, "not_found");
    if (path.length === 1) {
      const rows = this.sql.exec(
        `SELECT c.id, c.number, c.title, c.lang, c.updated, c.solved, c.unread,
         (SELECT text FROM messages WHERE chat = c.id ORDER BY n DESC LIMIT 1) AS last FROM chats c ORDER BY c.solved, c.updated DESC LIMIT 200`,
      ).toArray();
      return reply({ chats: rows.map((r) => ({ ...r, solved: r.solved === 1, last: String(r.last ?? "").slice(0, 120), here: this.isHere(r.id) })) });
    }
    const id = path[1];
    const chat = this.sql.exec("SELECT id, number, title, details, lang, created, solved FROM chats WHERE id = ?", id).toArray()[0];
    if (!chat) return refuse(404, "not_found");
    if (path[2] === "state" && post) {
      this.sql.exec("UPDATE chats SET solved = ? WHERE id = ?", (await json(request)).solved === true ? 1 : 0, id);
    } else if (path.length === 2 && post) {
      const text = words((await json(request)).text, LIMITS.text);
      if (!text) return refuse(400, "empty");
      this.add(id, text, true);
    } else if (path.length === 2 && request.method === "DELETE") {
      if (!request.headers.get("content-type")?.startsWith("application/json")) return refuse(415, "type");
      this.remove(id);
      return reply({ deleted: true });
    } else if (path.length !== 2 || request.method !== "GET") {
      return refuse(405, "method");
    }
    this.sql.exec("UPDATE chats SET unread = 0 WHERE id = ?", id);
    return reply({ ...chat, ...this.read(id, url), here: this.isHere(id) });
  }

  private isHere(id: string): boolean {
    return this.now() - (this.here.get(id) ?? 0) < 20_000;
  }

  private async login(data: Record<string, unknown>, ip: string): Promise<Response> {
    this.limit(`login ${ip}`, LIMITS.loginsPerQuarter, HOUR / 4);
    this.limit("login", LIMITS.loginsPerHour, HOUR);
    const given = typeof data.password === "string" ? data.password : "";
    if (!same(await sha256(given), await sha256(this.config.password!))) return refuse(401, "wrong");
    this.asked.delete(`login ${ip}`);
    const until = this.now() + LIMITS.sessionDays * DAY;
    return reply({ ok: true }, 200, {
      "set-cookie": `${COOKIE}=${until}.${await this.sign(String(until))}; Path=/; Max-Age=${LIMITS.sessionDays * 86_400}; Secure; HttpOnly; SameSite=Strict`,
    });
  }

  /** The password signs the session, so changing it signs every browser out. */
  private async sign(text: string): Promise<string> {
    const key = await crypto.subtle.importKey("raw", utf8.encode("desk " + this.config.password), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
    return b64url(new Uint8Array(await crypto.subtle.sign("HMAC", key, utf8.encode(text))));
  }

  private async signedIn(request: Request): Promise<boolean> {
    const value = request.headers.get("cookie")?.split(/;\s*/).find((c) => c.startsWith(COOKIE + "="))?.slice(COOKIE.length + 1) ?? "";
    const [until, signature] = value.split(".");
    return Number(until) > this.now() && same(signature ?? "", await this.sign(until));
  }

  /** Counts one more for [who] and refuses past [most] within [span]. */
  private limit(who: string, most: number, span: number) {
    const now = this.now();
    const recent = (this.asked.get(who) ?? []).filter((t) => t > now - span);
    if (recent.length >= most) throw new Refusal(429, "slow_down");
    recent.push(now);
    this.asked.set(who, recent);
    if (this.asked.size > 5000) for (const [k, v] of this.asked) if (v[v.length - 1] < now - HOUR) this.asked.delete(k);
  }

  // ── Notifying the owner's browser ──────────────────────────────────────────

  private subscribe(data: Record<string, unknown>): Response {
    const endpoint = typeof data.endpoint === "string" ? data.endpoint : "";
    const host = endpoint.startsWith("https://") && endpoint.length < 1000 ? new URL(endpoint).hostname : "";
    if (!PUSH_HOSTS.some((h) => host === h || host.endsWith("." + h))) return refuse(400, "endpoint");
    this.sql.exec("INSERT OR IGNORE INTO pushes (endpoint) VALUES (?)", endpoint);
    return reply({ ok: true });
  }

  /** The key pair browsers know this desk by, made once and kept with the chats. */
  private async vapid(): Promise<{ publicKey: string; jwk: JsonWebKey }> {
    const saved = this.sql.exec("SELECT value FROM settings WHERE name = 'vapid'").toArray()[0];
    if (saved) return JSON.parse(saved.value);
    const pair = await crypto.subtle.generateKey({ name: "ECDSA", namedCurve: "P-256" }, true, ["sign", "verify"]) as CryptoKeyPair;
    const made = {
      publicKey: b64url(new Uint8Array(await crypto.subtle.exportKey("raw", pair.publicKey) as ArrayBuffer)),
      jwk: await crypto.subtle.exportKey("jwk", pair.privateKey) as JsonWebKey,
    };
    this.sql.exec("INSERT OR IGNORE INTO settings (name, value) VALUES ('vapid', ?)", JSON.stringify(made));
    return JSON.parse(this.sql.exec("SELECT value FROM settings WHERE name = 'vapid'").toArray()[0].value);
  }

  /** Wakes the owner's browsers. The push carries no words: the page reads them once signed in. */
  private async ring(): Promise<void> {
    try {
      const all = this.sql.exec("SELECT endpoint FROM pushes").toArray();
      if (all.length === 0) return;
      const { publicKey, jwk } = await this.vapid();
      const key = await crypto.subtle.importKey("jwk", jwk, { name: "ECDSA", namedCurve: "P-256" }, false, ["sign"]);
      await Promise.all(all.map(async ({ endpoint }) => {
        const part = (o: unknown) => b64url(utf8.encode(JSON.stringify(o)));
        const claim = part({ typ: "JWT", alg: "ES256" }) + "." +
          part({ aud: new URL(endpoint).origin, exp: Math.floor(this.now() / 1000) + 12 * 3600, sub: "https://squeeze.fit" });
        const signature = b64url(new Uint8Array(await crypto.subtle.sign({ name: "ECDSA", hash: "SHA-256" }, key, utf8.encode(claim))));
        const response = await (this.config.push ?? fetch)(
          new Request(endpoint, {
            method: "POST",
            headers: { ttl: "86400", urgency: "high", authorization: `vapid t=${claim}.${signature}, k=${publicKey}` },
            signal: AbortSignal.timeout(4000),
          }),
        );
        // The browser dropped this address.
        if (response.status === 404 || response.status === 410) this.sql.exec("DELETE FROM pushes WHERE endpoint = ?", endpoint);
      }));
    } catch {
      // A message is kept whether or not the ring got through.
    }
  }
}

const PUSH_HOSTS = ["googleapis.com", "push.services.mozilla.com", "push.apple.com", "notify.windows.com"];
