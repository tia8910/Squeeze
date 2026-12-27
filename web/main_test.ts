import { INDEXNOW_KEY } from "./content.ts";
import { GUIDES } from "./guides.ts";
import { handler, PAGE_PATHS } from "./main.ts";
import { AR_PATHS } from "./pages.ts";

/**
 * Route behaviour, including the cases that are easy to get wrong and invisible in review:
 * path traversal out of the static directory, and method handling.
 */

function get(path: string, method = "GET"): Promise<Response> {
  return Promise.resolve(handler(new Request(`https://squeeze.fit${path}`, { method })));
}

function assert(condition: boolean, message: string) {
  if (!condition) throw new Error(message);
}

Deno.test("home page renders with its search terms, canonical and structured data", async () => {
  const response = await get("/");
  const body = await response.text();

  assert(response.status === 200, `expected 200, got ${response.status}`);
  assert(body.includes("squeeze"), "wordmark missing");
  assert(body.includes("<h1>Body fat from a photo."), "keyword H1 missing");
  for (const term of ["body fat", "Workout planner", "Form coach", "meal plan", "Physique check"]) {
    assert(body.includes(term), `${term} missing`);
  }
  assert(body.includes('<link rel="canonical" href="https://squeeze.fit/">'), "canonical missing");
  assert(body.includes('content="https://squeeze.fit/static/og.png"'), "absolute og:image missing");
  assert(body.includes("play.google.com/store/apps/details?id=fit.squeeze.app"), "Play link missing");
  const ld = body.match(/<script type="application\/ld\+json">(.*?)<\/script>/s);
  assert(ld !== null, "JSON-LD missing");
  const types = JSON.parse(ld![1])["@graph"].map((n: { "@type": string }) => n["@type"]);
  for (const t of ["Organization", "MobileApplication", "FAQPage"]) {
    assert(types.includes(t), `${t} missing from JSON-LD`);
  }
  assert(
    response.headers.get("content-type")?.includes("text/html") === true,
    "wrong content type",
  );
});

Deno.test("privacy policy is reachable and states the core claim", async () => {
  for (const path of ["/privacy", "/privacy/"]) {
    const response = await get(path);
    const body = await response.text();

    assert(response.status === 200, `${path} returned ${response.status}`);
    assert(
      body.includes("drive.appdata") && body.includes("Photos and videos stay on your phone"),
      `${path} does not state what leaves the phone and what stays`,
    );
    assert(body.includes("mailto:"), `${path} has no email contact`);
    assert(body.includes('href="https://squeeze.fit/privacy"'), `${path} canonical missing`);
  }
});

Deno.test("the old policy address redirects permanently", async () => {
  const response = await get("/privacy-policy");
  assert(response.status === 301, `expected 301, got ${response.status}`);
  assert(response.headers.get("location") === "/privacy", "wrong redirect target");
});

Deno.test("terms and accuracy pages render", async () => {
  const terms = await (await get("/terms")).text();
  assert(terms.includes("Terms of use") && terms.includes("Google Play"), "terms incomplete");
  const accuracy = await (await get("/accuracy")).text();
  assert(accuracy.includes("&plusmn;4.7") && accuracy.includes("&plusmn;0.6"), "accuracy numbers missing");
});

Deno.test("llms.txt files are served", async () => {
  for (const path of ["/llms.txt", "/llms-full.txt"]) {
    const response = await get(path);
    const body = await response.text();
    assert(response.status === 200, `${path} returned ${response.status}`);
    assert(body.startsWith("# Squeeze Fit") && body.includes("fit.squeeze.app"), `${path} incomplete`);
  }
});

Deno.test("public copy keeps the house rules", async () => {
  for (const path of [...PAGE_PATHS, "/llms.txt", "/llms-full.txt"]) {
    const body = (await (await get(path)).text()).replace(/<style>.*?<\/style>/s, "");
    const visible = body.replace(/<[^>]+>/g, " ");
    assert(!/\bnever\b/i.test(visible), `${path} says "never"`);
    assert(!/\bAI\b/.test(visible) && !/\bmodels?\b/i.test(visible), `${path} says AI or model`);
    assert(!/[\u2013\u2014]/.test(visible), `${path} uses a dash`);
  }
});

Deno.test("404 is not indexed", async () => {
  const body = await (await get("/nope")).text();
  assert(body.includes('name="robots" content="noindex"'), "404 missing noindex");
  assert(!body.includes('rel="canonical"'), "404 must not have a canonical");
});

Deno.test("unknown paths 404 rather than erroring", async () => {
  const response = await get("/nope");
  assert(response.status === 404, `expected 404, got ${response.status}`);
});

Deno.test("static assets are served with the right type", async () => {
  const response = await get("/static/logo.png");
  assert(response.status === 200, `expected 200, got ${response.status}`);
  assert(
    response.headers.get("content-type") === "image/png",
    `wrong content type: ${response.headers.get("content-type")}`,
  );
  await response.arrayBuffer();
});

Deno.test("path traversal cannot escape the static directory", async () => {
  // Every one of these would read application source if the path were simply appended to
  // the static root, which is why the filename is rebuilt from the final segment instead.
  const attempts = [
    "/static/../main.ts",
    "/static/../../README.md",
    "/static/%2e%2e/main.ts",
    "/static/..%2Fmain.ts",
    "/static/subdir/../main.ts",
  ];

  for (const attempt of attempts) {
    const response = await get(attempt);
    assert(
      response.status === 404,
      `${attempt} returned ${response.status} instead of 404`,
    );

    const body = await response.text();
    assert(
      !body.includes("Deno.serve"),
      `${attempt} leaked source code`,
    );
  }
});

Deno.test("non-idempotent methods are refused", async () => {
  const response = await get("/", "POST");
  assert(response.status === 405, `expected 405, got ${response.status}`);
  assert(response.headers.get("allow") === "GET, HEAD", "missing Allow header");
  await response.text();
});

Deno.test("robots and sitemap are absolute and consistent", async () => {
  const robots = await (await get("/robots.txt")).text();
  assert(robots.includes("https://squeeze.fit/sitemap.xml"), "sitemap URL not absolute");
  for (const bot of ["GPTBot", "ClaudeBot", "PerplexityBot", "Google-Extended"]) {
    assert(robots.includes(`User-agent: ${bot}`), `${bot} not named`);
  }
  assert(!robots.includes("Disallow"), "robots.txt disallows something");

  const sitemap = await (await get("/sitemap.xml")).text();
  for (const path of ["/", "/accuracy", "/privacy", "/terms"]) {
    assert(sitemap.includes(`<loc>https://squeeze.fit${path}</loc>`), `${path} missing from sitemap`);
  }
  assert(sitemap.includes("<lastmod>"), "lastmod missing");
});

Deno.test("security headers are present on every response", async () => {
  for (const path of ["/", "/privacy", "/nope", "/static/logo.png"]) {
    const response = await get(path);
    assert(
      response.headers.get("x-content-type-options") === "nosniff",
      `${path} missing nosniff`,
    );
    assert(
      response.headers.get("x-frame-options") === "DENY",
      `${path} missing frame protection`,
    );
    await response.arrayBuffer();
  }
});

Deno.test("videos are served as mp4 and allowed by the policy", async () => {
  const response = await get("/static/coach-main.mp4");
  assert(response.status === 200, `expected 200, got ${response.status}`);
  assert(response.headers.get("content-type") === "video/mp4", "wrong video type");
  assert(
    response.headers.get("content-security-policy")?.includes("media-src 'self'") === true,
    "media-src missing",
  );
  await response.arrayBuffer();
});

Deno.test("the consent script runs before Google Tag Manager with storage denied", async () => {
  const js = await get("/static/consent.js");
  assert(js.status === 200, `expected 200, got ${js.status}`);
  assert(js.headers.get("content-type")?.startsWith("text/javascript") === true, "wrong script type");
  const body = await js.text();
  assert(body.includes('analytics_storage: "denied"'), "consent must default to denied");
  const csp = js.headers.get("content-security-policy") ?? "";
  assert(csp.includes("script-src 'self' https://www.googletagmanager.com"), "script-src missing");
  assert(!csp.includes("'unsafe-inline'") || !/script-src[^;]*unsafe-inline/.test(csp), "inline scripts must stay blocked");
  const home = await (await get("/")).text();
  const consent = home.indexOf('<script src="/static/consent.js"></script>');
  const gtm = home.indexOf('<script async src="https://www.googletagmanager.com/gtm.js?id=GTM-TDNZRWN7"></script>');
  assert(consent > 0, "consent script not on the page");
  assert(gtm > consent, "Tag Manager must load after the consent defaults");
});

Deno.test("every page has its own title, description, canonical, one H1 and valid structured data", async () => {
  const titles = new Set<string>();
  const descriptions = new Set<string>();
  for (const path of PAGE_PATHS) {
    const response = await get(path);
    const body = await response.text();
    assert(response.status === 200, `${path} returned ${response.status}`);
    const title = body.match(/<title>(.*?)<\/title>/)![1];
    const description = body.match(/<meta name="description" content="(.*?)">/)![1];
    titles.add(title);
    descriptions.add(description);
    assert(title.length <= 75, `${path} title is ${title.length} long`);
    assert(description.length <= 215, `${path} description is ${description.length} long`);
    assert(body.includes(`<link rel="canonical" href="https://squeeze.fit${path}">`), `${path} canonical missing`);
    assert(body.match(/<h1/g)!.length === 1, `${path} needs exactly one H1`);
    for (const m of body.matchAll(/<script type="application\/ld\+json">(.*?)<\/script>/gs)) JSON.parse(m[1]);
  }
  assert(titles.size === PAGE_PATHS.length, "two pages share a title");
  assert(descriptions.size === PAGE_PATHS.length, "two pages share a description");
});

Deno.test("every link inside the site leads to a page", async () => {
  for (const path of PAGE_PATHS) {
    const body = await (await get(path)).text();
    for (const m of body.matchAll(/(?:href|src|poster)="(\/[^"#]*)/g)) {
      const response = await get(m[1]);
      await response.body?.cancel();
      assert(response.status < 400, `${path} links to ${m[1]}, which returned ${response.status}`);
    }
  }
});

Deno.test("guides are in the sitemap, the hub and the text for assistants", async () => {
  const read = async (path: string) => await (await get(path)).text();
  const [sitemap, hub, short, full] = [await read("/sitemap.xml"), await read("/tools"), await read("/llms.txt"), await read("/llms-full.txt")];
  for (const g of GUIDES) {
    assert(sitemap.includes(`<loc>https://squeeze.fit${g.path}</loc>`), `${g.path} not in the sitemap`);
    assert(hub.includes(`href="${g.path}"`), `${g.path} not on the hub`);
    assert(short.includes(g.path) && full.includes(`# ${g.h1}`), `${g.path} not in the assistant files`);
  }
  assert(!/\]\(\//.test(full), "a relative link in llms-full.txt");
});

Deno.test("app links lead to Google Play when the app is not there", async () => {
  const response = await get("/open/scan");
  assert(response.status === 302, `expected 302, got ${response.status}`);
  assert(response.headers.get("location")!.includes("id=fit.squeeze.app"), "wrong target");
  const key = await (await get(`/${INDEXNOW_KEY}.txt`)).text();
  assert(key === INDEXNOW_KEY, "IndexNow key file wrong");
});

Deno.test("Arabic pages are right to left and paired with their English page", async () => {
  const read = async (path: string) => await (await get(path)).text();
  for (const path of AR_PATHS) {
    const body = await read(path);
    const english = path === "/ar" ? "/" : path.slice(3);
    assert(body.includes('<html lang="ar" dir="rtl">'), `${path} is not marked as Arabic`);
    // Search engines ignore the pair unless each page names the other.
    for (const page of [body, await read(english)]) {
      assert(page.includes(`hreflang="ar" href="https://squeeze.fit${path}"`), `${path} pair is missing the Arabic link`);
      assert(page.includes(`hreflang="en" href="https://squeeze.fit${english}"`), `${path} pair is missing the English link`);
    }
    assert(!/الذكاء الاصطناعي|أبدًا/.test(body), `${path} breaks the house rules`);
  }
});
