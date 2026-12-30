/**
 * OrbitScan High-Scale Edge Deblur Worker (Cloudflare Workers Blueprint)
 * ----------------------------------------------------------------------
 * Designed to sit in front of an AI image-deblur upstream (e.g. Replicate / Cloud Run GPU)
 * and absorb 100,000+ (1 lakh+) concurrent users across 300+ global edge PoPs:
 *
 * Features:
 * - Zero cold-start global edge routing
 * - Per-IP sliding-window rate limiting with standard HTTP 429 + Retry-After header
 * - Edge Cache API keyed on SHA-256 payload digest (avoids duplicate upstream GPU calls)
 * - Strict payload ceiling (512 KB JSON) and HTTPS-only output URL validation
 * - Upstream AbortController timeout & graceful JSON error responses
 *
 * Deployment:
 *   1. Create a Cloudflare Worker and bind secret `DEBLUR_UPSTREAM_URL` & `DEBLUR_API_TOKEN`
 *      (never hardcode secrets in client APKs or this file).
 *   2. Optionally attach Cloudflare Rate Limiting rule (e.g. 20 req / min / IP) + KV/Durable Object
 *      for distributed rate enforcement across PoPs.
 *   3. Paste the deployed `https://<name>.workers.dev` URL into OrbitScan -> Me -> Settings.
 */

const MAX_BODY_BYTES = 512 * 1024;
const RATE_WINDOW_MS = 60_000;
const RATE_MAX_PER_IP = 20;
const UPSTREAM_TIMEOUT_MS = 35_000;

// In-isolate fallback limiter (pair with Cloudflare Rate Limiting Rules in production)
const ipBuckets = new Map();

function checkRateLimit(ip) {
  const now = Date.now();
  const entry = ipBuckets.get(ip);
  if (!entry || now > entry.resetAt) {
    ipBuckets.set(ip, { count: 1, resetAt: now + RATE_WINDOW_MS });
    return { allowed: true, retryAfter: 0 };
  }
  if (entry.count >= RATE_MAX_PER_IP) {
    return { allowed: false, retryAfter: Math.max(1, Math.ceil((entry.resetAt - now) / 1000)) };
  }
  entry.count += 1;
  return { allowed: true, retryAfter: 0 };
}

function jsonResponse(data, status = 200, extraHeaders = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      ...extraHeaders,
    },
  });
}

async function sha256Hex(text) {
  const buf = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(text));
  return [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

export default {
  async fetch(request, env, ctx) {
    if (request.method === "GET") {
      return jsonResponse({ service: "orbitscan-edge-deblur", status: "ok" });
    }
    if (request.method !== "POST") {
      return jsonResponse({ error: "Method not allowed" }, 405);
    }

    const clientIp = request.headers.get("CF-Connecting-IP") || "unknown";
    const limit = checkRateLimit(clientIp);
    if (!limit.allowed) {
      return jsonResponse(
        { error: "Rate limit exceeded. Retry later or use offline Sharpen." },
        429,
        { "Retry-After": String(limit.retryAfter) }
      );
    }

    const contentLen = parseInt(request.headers.get("Content-Length") || "0", 10);
    if (contentLen > MAX_BODY_BYTES) {
      return jsonResponse({ error: "Payload too large (max 512 KB)" }, 413);
    }

    const rawBody = await request.text();
    if (rawBody.length > MAX_BODY_BYTES) {
      return jsonResponse({ error: "Payload too large (max 512 KB)" }, 413);
    }

    let parsed;
    try {
      parsed = JSON.parse(rawBody);
    } catch {
      return jsonResponse({ error: "Invalid JSON body" }, 400);
    }

    if (typeof parsed.image !== "string" || !parsed.image.startsWith("data:image/")) {
      return jsonResponse({ error: "Missing valid image data URL" }, 400);
    }

    // Global Edge Cache lookup by content hash
    const digest = await sha256Hex(parsed.image);
    const cacheKey = new Request(`https://cache.orbitscan.local/deblur/${digest}`);
    const cache = caches.default;
    const cached = await cache.match(cacheKey);
    if (cached) {
      return cached;
    }

    if (!env.DEBLUR_UPSTREAM_URL) {
      return jsonResponse({ error: "Upstream deblur service not configured" }, 503);
    }

    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), UPSTREAM_TIMEOUT_MS);

    try {
      const upstream = await fetch(env.DEBLUR_UPSTREAM_URL, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          ...(env.DEBLUR_API_TOKEN ? { Authorization: `Bearer ${env.DEBLUR_API_TOKEN}` } : {}),
        },
        body: JSON.stringify({
          image: parsed.image,
          scale: Math.min(Math.max(Number(parsed.scale) || 2, 1), 4),
          face_enhance: Boolean(parsed.face_enhance),
        }),
        signal: controller.signal,
      });

      if (!upstream.ok) {
        const retryAfter = upstream.headers.get("Retry-After");
        return jsonResponse(
          { error: `Upstream HTTP ${upstream.status}` },
          upstream.status === 429 ? 429 : 502,
          retryAfter ? { "Retry-After": retryAfter } : {}
        );
      }

      const result = await upstream.json();
      if (typeof result.outputUrl !== "string" || !result.outputUrl.startsWith("https://")) {
        return jsonResponse({ error: "Upstream returned invalid outputUrl" }, 502);
      }

      const response = jsonResponse({ outputUrl: result.outputUrl }, 200, {
        "Cache-Control": "public, max-age=3600",
        "X-OrbitScan-Cache": "MISS",
      });
      ctx.waitUntil(cache.put(cacheKey, response.clone()));
      return response;
    } catch (err) {
      const timedOut = err && err.name === "AbortError";
      return jsonResponse(
        { error: timedOut ? "Upstream timeout" : "Edge proxy failure" },
        timedOut ? 504 : 502
      );
    } finally {
      clearTimeout(timer);
    }
  },
};
