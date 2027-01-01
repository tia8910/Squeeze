/**
 * Renders the site to static files in ../site, for Cloudflare (Workers static assets), which
 * serves files rather than running Deno.
 *
 * Every page comes from the same handler the Deno server uses, so the static copy cannot
 * drift from the code: CI rebuilds it and fails if the committed copy differs.
 *
 *   node web/build.ts        (Node 22+)
 *   deno run --allow-read --allow-write web/build.ts
 */
import { copyFileSync, mkdirSync, readdirSync, rmSync, writeFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { INDEXNOW_KEY, PLAY_URL } from "./content.ts";
import { assetLinks, handler, PAGE_PATHS, SECURITY_HEADERS } from "./main.ts";

const ORIGIN = "https://squeeze.fit";
const OUT = fileURLToPath(new URL("../site/", import.meta.url));
const STATIC = fileURLToPath(new URL("./static/", import.meta.url));
/** The page support chats are answered from: /desk. It is signed in to, and not for search engines. */
const DESK = fileURLToPath(new URL("./desk/", import.meta.url));

async function render(route: string): Promise<string> {
  const response = await handler(new Request(ORIGIN + route));
  return await response.text();
}

function write(file: string, text: string) {
  const path = OUT + file;
  mkdirSync(path.substring(0, path.lastIndexOf("/")), { recursive: true });
  writeFileSync(path, text);
}

rmSync(OUT, { recursive: true, force: true });

// Pages are files, not folders, so Cloudflare serves /privacy itself (no redirect to
// /privacy/) and the canonical URL, the sitemap and every link agree.
for (const path of PAGE_PATHS) write(path === "/" ? "index.html" : `${path.slice(1)}.html`, await render(path));
write("404.html", await render("/this-page-does-not-exist"));
write("robots.txt", await render("/robots.txt"));
write("sitemap.xml", await render("/sitemap.xml"));
write("llms.txt", await render("/llms.txt"));
write("llms-full.txt", await render("/llms-full.txt"));
write("health", "ok");
write(`${INDEXNOW_KEY}.txt`, INDEXNOW_KEY);
const links = assetLinks();
if (links) write(".well-known/assetlinks.json", links);

// The old policy address, as a permanent redirect (the Deno server does the same).
write("_redirects", "/privacy-policy /privacy 301\n/privacy-policy/ /privacy 301\n" + `/open/* ${PLAY_URL} 302\n`);

mkdirSync(OUT + "static", { recursive: true });
for (const name of readdirSync(STATIC)) copyFileSync(STATIC + name, OUT + "static/" + name);

for (const name of readdirSync(DESK)) copyFileSync(DESK + name, OUT + name);

// The same headers the Deno server sends, in Cloudflare's _headers format.
write(
  "_headers",
  "/*\n" + Object.entries(SECURITY_HEADERS).map(([k, v]) => `  ${k}: ${v}`).join("\n") +
    "\n  cache-control: public, max-age=300\n" +
    // Images change only with a deployment; "!" drops the page rule's cache-control first,
    // so the two values are not joined into one header.
    "/static/*\n  ! cache-control\n  cache-control: public, max-age=604800\n",
);

console.log("site/ written");
