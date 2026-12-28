import { INDEXNOW_KEY, ORIGIN, PACKAGE, PLAY_SIGNING_SHA256, PLAY_URL, PRIVACY_ISO, SITE_ISO, UPDATED_ISO } from "./content.ts";
import { GUIDES, HUB } from "./guides.ts";
import { AR_GUIDES } from "./guides_ar.ts";
import {
  aboutPage,
  AR_PATHS,
  arabicAboutPage,
  arabicHubPage,
  accuracyPage,
  guidePage,
  homePage,
  hubPage,
  llmsFullTxt,
  llmsTxt,
  notFoundPage,
  privacyPage,
  termsPage,
} from "./pages.ts";

/**
 * The Squeeze.fit website.
 *
 * Deliberately not a backend. The app's only network use is the optional Google Drive backup
 * of numbers (photos and videos stay on the phone) and Google Play, so nothing here syncs,
 * stores or receives anything from the app. What this serves is the public face of the
 * project: what the app does, how accurate it is, and the privacy policy and terms that the
 * Play Store listing links to.
 *
 * No dependencies, by choice. `Deno.serve` is built in, so there is no import map to resolve
 * and no third-party module that can change under a deployment. The entire site is this
 * file, two modules of markup and style, and two images.
 */

/** Static assets live beside this file, resolved relative to the module rather than to cwd. */
const STATIC_ROOT = new URL("./static/", import.meta.url);

const CONTENT_TYPES: Record<string, string> = {
  png: "image/png",
  svg: "image/svg+xml",
  jpg: "image/jpeg",
  jpeg: "image/jpeg",
  webp: "image/webp",
  js: "text/javascript; charset=utf-8",
  mp4: "video/mp4",
  mp3: "audio/mpeg",
  woff2: "font/woff2",
  json: "application/json; charset=utf-8",
  ico: "image/x-icon",
  txt: "text/plain; charset=utf-8",
  md: "text/markdown; charset=utf-8",
  webmanifest: "application/manifest+json",
};

/** Applied to every response. Cheap, and there is no reason for the site to be framed. */
export const SECURITY_HEADERS: Record<string, string> = {
  "x-content-type-options": "nosniff",
  "referrer-policy": "strict-origin-when-cross-origin",
  "x-frame-options": "DENY",
  "strict-transport-security": "max-age=31536000; includeSubDomains",
  // The pages are self-contained: inline style, inline SVG, the site's own images and
  // videos, the cookie banner script, and Google Tag Manager in Consent Mode (cookies only
  // after the visitor accepts).
  "content-security-policy": [
    "default-src 'none'",
    // Directory badges in the footer load their image from the directory itself.
    // Google Tag Manager runs with consent denied by default (static/consent.js runs first).
    "script-src 'self' https://www.googletagmanager.com",
    "connect-src 'self' https://*.google-analytics.com https://*.analytics.google.com https://www.googletagmanager.com",
    "img-src 'self' https://findindieapps.com https://*.google-analytics.com https://www.googletagmanager.com",
    "media-src 'self'",
    "style-src 'unsafe-inline'",
    "font-src 'self'",
    "form-action 'none'",
    "frame-ancestors 'none'",
    "base-uri 'none'",
  ].join("; "),
};

function html(markup: string, status = 200): Response {
  return new Response(markup, {
    status,
    headers: {
      "content-type": "text/html; charset=utf-8",
      // Short, so a content fix is visible quickly, but long enough that a reload during a
      // visit is not a fresh render every time.
      "cache-control": "public, max-age=300",
      ...SECURITY_HEADERS,
    },
  });
}

/**
 * Serves a file from [STATIC_ROOT].
 *
 * The path is rebuilt from its final segment rather than being appended to the root, so a
 * request containing `..` cannot climb out of the static directory and read source. Encoded
 * traversal is covered too, because decoding happens before the segment is taken.
 */
async function serveStatic(pathname: string): Promise<Response> {
  const requested = decodeURIComponent(pathname.replace(/^\/static\//, ""));
  const name = requested.split("/").pop() ?? "";

  if (!name || name !== requested || name.startsWith(".")) {
    return html(notFoundPage(), 404);
  }

  const extension = name.split(".").pop()?.toLowerCase() ?? "";
  const contentType = CONTENT_TYPES[extension];
  if (!contentType) return html(notFoundPage(), 404);

  try {
    const bytes = await Deno.readFile(new URL(name, STATIC_ROOT));
    return new Response(bytes, {
      headers: {
        "content-type": contentType,
        // Assets are content-stable; a change ships with a new deployment.
        "cache-control": "public, max-age=86400",
        ...SECURITY_HEADERS,
      },
    });
  } catch {
    return html(notFoundPage(), 404);
  }
}

function text(body: string): Response {
  return new Response(body, {
    headers: { "content-type": "text/plain; charset=utf-8", ...SECURITY_HEADERS },
  });
}

/** Every page that may be indexed. build.ts writes one file for each. */
export const PAGE_PATHS = ["/", HUB.path, ...GUIDES.map((g) => g.path), "/about", "/accuracy", "/privacy", "/terms", ...AR_PATHS];

/** When a page last changed, so the sitemap does not claim that every page is new. */
function lastmod(path: string): string {
  if (["/", HUB.path, "/about", "/accuracy", ...AR_PATHS].includes(path)) return SITE_ISO;
  if (path === "/privacy") return PRIVACY_ISO;
  return GUIDES.find((g) => g.path === path)?.updated?.iso ?? UPDATED_ISO;
}

/** Lets Android open squeeze.fit/open/… in the app. Null until the signing key is known. */
export function assetLinks(): string | null {
  if (!PLAY_SIGNING_SHA256) return null;
  return JSON.stringify([{
    relation: ["delegate_permission/common.handle_all_urls"],
    target: { namespace: "android_app", package_name: PACKAGE, sha256_cert_fingerprints: [PLAY_SIGNING_SHA256] },
  }], null, 2) + "\n";
}

/** Search engines and assistants are all welcome; named so the intent is explicit. */
const ROBOTS = `User-agent: *
Allow: /

# Search and assistants are welcome
User-agent: Googlebot
User-agent: Bingbot
User-agent: GPTBot
User-agent: OAI-SearchBot
User-agent: ChatGPT-User
User-agent: ClaudeBot
User-agent: Claude-SearchBot
User-agent: Claude-User
User-agent: PerplexityBot
User-agent: Perplexity-User
User-agent: Google-Extended
User-agent: Applebot-Extended
User-agent: CCBot
Allow: /

Sitemap: ${ORIGIN}/sitemap.xml
`;

export function handler(request: Request): Response | Promise<Response> {
  const url = new URL(request.url);

  if (request.method !== "GET" && request.method !== "HEAD") {
    return new Response("Method not allowed", {
      status: 405,
      headers: { allow: "GET, HEAD", ...SECURITY_HEADERS },
    });
  }

  // Trailing slashes are normalised so "/privacy/" and "/privacy" are not two URLs with the
  // same content, which search engines would otherwise treat as duplicates.
  const path = url.pathname.length > 1 ? url.pathname.replace(/\/+$/, "") : url.pathname;

  if (path.startsWith("/static/")) return serveStatic(path);

  // Opens the app when it is installed and the link is verified; this answers everyone else.
  if (path.startsWith("/open/")) {
    return new Response(null, { status: 302, headers: { location: PLAY_URL, ...SECURITY_HEADERS } });
  }

  const guide = [...GUIDES, ...AR_GUIDES].find((g) => g.path === path);
  if (guide) return html(guidePage(guide));

  switch (path) {
    case HUB.path:
      return html(hubPage());

    case `/${INDEXNOW_KEY}.txt`:
      return text(INDEXNOW_KEY);

    case "/.well-known/assetlinks.json": {
      const links = assetLinks();
      if (!links) return html(notFoundPage(), 404);
      return new Response(links, { headers: { "content-type": "application/json", ...SECURITY_HEADERS } });
    }

    case "":
    case "/":
      return html(homePage());

    case "/privacy":
      return html(privacyPage());

    case "/terms":
      return html(termsPage());

    case "/ar":
      return html(arabicHubPage());

    case "/ar/about":
      return html(arabicAboutPage());

    case "/about":
      return html(aboutPage());

    case "/accuracy":
      return html(accuracyPage());

    // The old policy address, kept working as a permanent redirect to the one canonical URL.
    case "/privacy-policy":
      return new Response(null, {
        status: 301,
        headers: { location: "/privacy", ...SECURITY_HEADERS },
      });

    case "/llms.txt":
      return text(llmsTxt());

    case "/llms-full.txt":
      return text(llmsFullTxt());

    case "/health":
      return new Response("ok", {
        headers: { "content-type": "text/plain; charset=utf-8", ...SECURITY_HEADERS },
      });

    case "/robots.txt":
      return text(ROBOTS);

    case "/sitemap.xml":
      return new Response(
        `<?xml version="1.0" encoding="UTF-8"?>
<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">
${
          PAGE_PATHS.map((p) => `  <url><loc>${ORIGIN}${p}</loc><lastmod>${lastmod(p)}</lastmod></url>`)
            .join("\n")
        }
</urlset>
`,
        {
          headers: { "content-type": "application/xml; charset=utf-8", ...SECURITY_HEADERS },
        },
      );

    default:
      return html(notFoundPage(), 404);
  }
}

// Guarded so the handler can be imported by tests without binding a port.
if (import.meta.main) {
  Deno.serve(handler);
}
