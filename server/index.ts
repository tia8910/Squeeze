/**
 * What Cloudflare runs at squeeze.fit/api/. The pages are static files and do not pass here.
 * One Durable Object holds the support desk, with its own SQLite.
 */
import { Desk, type Sql } from "./desk.ts";

interface Env {
  DESK: { idFromName(name: string): unknown; get(id: unknown): { fetch(request: Request): Promise<Response> } };
  SUPPORT_PASSWORD?: string;
}

interface State {
  storage: { sql: Sql; getAlarm(): Promise<number | null>; setAlarm(at: number): Promise<void> };
}

const DAY = 86_400_000;

export class SupportDesk {
  private readonly desk: Desk;

  constructor(private readonly state: State, env: Env) {
    this.desk = new Desk(state.storage.sql, { password: env.SUPPORT_PASSWORD });
  }

  async fetch(request: Request): Promise<Response> {
    if (await this.state.storage.getAlarm() === null) await this.state.storage.setAlarm(Date.now() + DAY);
    return await this.desk.handle(request);
  }

  /** Once a day, chats past their time are deleted. */
  async alarm(): Promise<void> {
    this.desk.sweep();
    await this.state.storage.setAlarm(Date.now() + DAY);
  }
}

export default {
  fetch(request: Request, env: Env): Promise<Response> | Response {
    const path = new URL(request.url).pathname;
    if (!path.startsWith("/api/support") && !path.startsWith("/api/desk")) return new Response("Not found", { status: 404 });
    return env.DESK.get(env.DESK.idFromName("desk")).fetch(request);
  },
};
