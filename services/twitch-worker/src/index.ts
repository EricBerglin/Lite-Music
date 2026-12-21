/**
 * MikuMiku Twitch Lightweight Gateway & Official Embed Host (Cloudflare Workers)
 *
 * Security & Compliance Guarantees:
 * 1. Uses official Twitch Helix API App Access Token (`client_credentials`) stored strictly in Worker Secrets.
 * 2. NEVER returns `TWITCH_CLIENT_SECRET` or the App Access Token to Android clients.
 * 3. Strictly allowlists fixed endpoints & validates all query parameters (ZERO arbitrary URL forwarding).
 * 4. NEVER proxies or extracts protected HLS/video streams; serves only official `player.twitch.tv` embed.
 * 5. Stores ZERO personal user accounts, cookies, or private credentials.
 */

export interface Env {
  TWITCH_CLIENT_ID?: string;
  TWITCH_CLIENT_SECRET?: string;
  EXTRA_EMBED_PARENTS?: string;
  RATE_LIMIT_PER_MIN?: string;
}

const HELIX_BASE = "https://api.twitch.tv/helix";
const OAUTH_TOKEN_URL = "https://id.twitch.tv/oauth2/token";

const LOGIN_REGEX = /^[a-zA-Z0-9_]{2,25}$/;
const NUMERIC_ID_REGEX = /^[0-9]{1,20}$/;
const LANG_REGEX = /^[a-z]{2,3}$/;
const CURSOR_REGEX = /^[a-zA-Z0-9=_-]{1,120}$/;

const TTL_STREAMS_SEC = 45;
const TTL_GAMES_SEC = 900; // 15 minutes
const TTL_SEARCH_SEC = 30;
const TTL_META_SEC = 30;

interface CachedToken {
  accessToken: string;
  expiresAtMs: number;
}

let cachedToken: CachedToken | null = null;
const ipRateWindows = new Map<string, { count: number; resetAtMs: number }>();

export function resetInternalStateForTest(): void {
  cachedToken = null;
  ipRateWindows.clear();
}

function jsonResponse(body: unknown, status = 200, cacheTtlSec = 0): Response {
  const headers = new Headers({
    "content-type": "application/json; charset=utf-8",
    "x-content-type-options": "nosniff",
    "cache-control": cacheTtlSec > 0 ? `public, max-age=${cacheTtlSec}` : "no-store",
  });
  return new Response(JSON.stringify(body), { status, headers });
}

function checkRateLimit(ip: string, limitPerMin: number, nowMs: number): boolean {
  const bucket = ipRateWindows.get(ip);
  if (!bucket || nowMs >= bucket.resetAtMs) {
    if (ipRateWindows.size > 5000) ipRateWindows.clear();
    ipRateWindows.set(ip, { count: 1, resetAtMs: nowMs + 60_000 });
    return true;
  }
  if (bucket.count >= limitPerMin) return false;
  bucket.count += 1;
  return true;
}

function clampFirst(raw: string | null, defaultVal = 20, maxVal = 40): number {
  const parsed = Number.parseInt(raw ?? "", 10);
  if (!Number.isFinite(parsed) || parsed <= 0) return defaultVal;
  return Math.min(parsed, maxVal);
}

function parseListParam(
  params: URLSearchParams,
  key: string,
  validator: RegExp,
  maxItems = 50,
): string[] {
  const values: string[] = [];
  for (const raw of params.getAll(key)) {
    for (const part of raw.split(",")) {
      const clean = part.trim();
      if (clean && validator.test(clean) && !values.includes(clean)) {
        values.push(clean);
        if (values.length >= maxItems) return values;
      }
    }
  }
  return values;
}

async function getAppAccessToken(
  env: Env,
  fetchFn: typeof fetch,
  forceRefresh = false,
): Promise<string> {
  const clientId = (env.TWITCH_CLIENT_ID ?? "").trim();
  const clientSecret = (env.TWITCH_CLIENT_SECRET ?? "").trim();
  if (!clientId || !clientSecret) {
    throw new HttpError(503, "TWITCH_CREDENTIALS_NOT_CONFIGURED", "服务端尚未配置 TWITCH_CLIENT_ID / TWITCH_CLIENT_SECRET");
  }

  const nowMs = Date.now();
  if (!forceRefresh && cachedToken && nowMs < cachedToken.expiresAtMs - 120_000) {
    return cachedToken.accessToken;
  }

  const body = new URLSearchParams({
    client_id: clientId,
    client_secret: clientSecret,
    grant_type: "client_credentials",
  });

  const resp = await fetchFn(OAUTH_TOKEN_URL, {
    method: "POST",
    headers: { "content-type": "application/x-www-form-urlencoded" },
    body: body.toString(),
  });

  if (!resp.ok) {
    throw new HttpError(502, "TWITCH_AUTH_FAILED", `无法获取 Twitch App Token (HTTP ${resp.status})`);
  }

  const data = (await resp.json()) as { access_token?: string; expires_in?: number };
  if (!data.access_token) {
    throw new HttpError(502, "TWITCH_AUTH_EMPTY", "Twitch OAuth 返回空 Token");
  }
  const expiresInSec = Math.max(300, Number(data.expires_in ?? 3600));
  cachedToken = {
    accessToken: data.access_token,
    expiresAtMs: nowMs + expiresInSec * 1000,
  };
  return cachedToken.accessToken;
}

class HttpError extends Error {
  readonly status: number;
  readonly code: string;

  constructor(
    status: number,
    code: string,
    message: string,
  ) {
    super(message);
    this.status = status;
    this.code = code;
  }
}

async function helixGet<T>(
  env: Env,
  path: string,
  query: URLSearchParams,
  fetchFn: typeof fetch,
): Promise<T> {
  const clientId = (env.TWITCH_CLIENT_ID ?? "").trim();
  const qs = query.toString();
  const url = `${HELIX_BASE}${path}${qs ? `?${qs}` : ""}`;

  for (let attempt = 0; attempt < 2; attempt++) {
    const token = await getAppAccessToken(env, fetchFn, attempt === 1);
    const resp = await fetchFn(url, {
      method: "GET",
      headers: {
        "Client-Id": clientId,
        Authorization: `Bearer ${token}`,
        Accept: "application/json",
      },
    });

    if (resp.status === 401 && attempt === 0) {
      cachedToken = null;
      continue;
    }
    if (resp.status === 429) {
      throw new HttpError(429, "TWITCH_RATE_LIMITED", "Twitch API 请求频率受限，请稍后重试");
    }
    if (resp.status === 403) {
      throw new HttpError(403, "TWITCH_FORBIDDEN", "Twitch API 访问受限");
    }
    if (!resp.ok) {
      throw new HttpError(502, "TWITCH_UPSTREAM_ERROR", `Twitch 上游异常 (HTTP ${resp.status})`);
    }
    return (await resp.json()) as T;
  }
  throw new HttpError(502, "TWITCH_AUTH_RETRY_EXHAUSTED", "Twitch 凭证刷新失败");
}

/**
 * Enriches stream items with broadcaster profile avatars via batched `/users` lookup.
 */
async function attachUserAvatars(
  env: Env,
  streams: Array<Record<string, unknown>>,
  fetchFn: typeof fetch,
): Promise<Array<Record<string, unknown>>> {
  if (streams.length === 0) return streams;
  const ids = Array.from(
    new Set(
      streams
        .map((s) => String(s.user_id ?? ""))
        .filter((id) => NUMERIC_ID_REGEX.test(id)),
    ),
  ).slice(0, 50);

  if (ids.length === 0) return streams;
  try {
    const q = new URLSearchParams();
    for (const id of ids) q.append("id", id);
    const usersResp = await helixGet<{ data?: Array<{ id: string; profile_image_url?: string; description?: string }> }>(
      env,
      "/users",
      q,
      fetchFn,
    );
    const byId = new Map<string, { avatar: string; desc: string }>();
    for (const u of usersResp.data ?? []) {
      byId.set(u.id, {
        avatar: u.profile_image_url ?? "",
        desc: u.description ?? "",
      });
    }
    return streams.map((s) => {
      const meta = byId.get(String(s.user_id ?? ""));
      return {
        ...s,
        profile_image_url: meta?.avatar ?? "",
        broadcaster_description: meta?.desc ?? "",
      };
    });
  } catch {
    return streams;
  }
}

function buildOfficialEmbedHtml(channel: string, parents: string[]): string {
  const safeChannel = channel.toLowerCase();
  const safeParentsJson = JSON.stringify(parents);
  return `<!DOCTYPE html>
<html lang="zh-CN">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
  <title>${safeChannel} · Twitch Official Player</title>
  <style>
    html, body {
      margin: 0;
      padding: 0;
      width: 100%;
      height: 100%;
      background: #0e0e10;
      overflow: hidden;
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
    }
    #twitch-embed {
      width: 100%;
      height: 100%;
      min-width: 100%;
      min-height: 100%;
    }
    #twitch-embed iframe {
      width: 100% !important;
      height: 100% !important;
      border: 0 !important;
    }
    #status-banner {
      position: fixed;
      top: 10px;
      left: 50%;
      transform: translateX(-50%);
      padding: 6px 12px;
      border-radius: 999px;
      background: rgba(14, 14, 16, 0.78);
      color: #efeff1;
      font-size: 12px;
      pointer-events: none;
      transition: opacity 0.25s ease;
    }
    #status-banner.hidden { opacity: 0; }
  </style>
  <script src="https://player.twitch.tv/js/embed/v1.js"></script>
</head>
<body>
  <div id="twitch-embed"></div>
  <div id="status-banner">正在连接 Twitch 官方播放器…</div>
  <script>
    (function () {
      var banner = document.getElementById("status-banner");
      var state = {
        ready: false,
        playing: false,
        offline: false,
        ended: false,
        currentQuality: "auto",
        qualities: [],
        error: ""
      };

      function notifyHost(eventType, extra) {
        try {
          var payload = Object.assign({ event: eventType, channel: ${JSON.stringify(safeChannel)} }, state, extra || {});
          window.__MIKU_TWITCH_STATE__ = payload;
          if (window.parent && window.parent !== window) {
            window.parent.postMessage(payload, "*");
          }
        } catch (e) {}
      }

      if (typeof Twitch === "undefined" || !Twitch.Player) {
        state.error = "TWITCH_EMBED_SDK_UNAVAILABLE";
        banner.textContent = "无法加载 Twitch 官方播放器脚本，请检查网络";
        notifyHost("ERROR");
        return;
      }

      var player = new Twitch.Player("twitch-embed", {
        width: "100%",
        height: "100%",
        channel: ${JSON.stringify(safeChannel)},
        parent: ${safeParentsJson},
        autoplay: true,
        muted: false
      });

      function syncQualities() {
        try {
          var list = player.getQualities() || [];
          state.qualities = list.map(function (q) {
            return { group: String(q.group || ""), name: String(q.name || q.group || "") };
          });
          state.currentQuality = String(player.getQuality() || "auto");
        } catch (e) {}
      }

      player.addEventListener(Twitch.Player.READY, function () {
        state.ready = true;
        banner.textContent = "播放器已就绪，点击画面开始播放";
        syncQualities();
        notifyHost("READY");
      });

      player.addEventListener(Twitch.Player.PLAYING, function () {
        state.ready = true;
        state.playing = true;
        state.offline = false;
        banner.classList.add("hidden");
        syncQualities();
        notifyHost("PLAYING");
      });

      player.addEventListener(Twitch.Player.PAUSE, function () {
        state.playing = false;
        notifyHost("PAUSE");
      });

      player.addEventListener(Twitch.Player.OFFLINE, function () {
        state.playing = false;
        state.offline = true;
        banner.classList.remove("hidden");
        banner.textContent = "主播当前未开播或直播已结束";
        notifyHost("OFFLINE");
      });

      player.addEventListener(Twitch.Player.ONLINE, function () {
        state.offline = false;
        banner.classList.add("hidden");
        notifyHost("ONLINE");
      });

      player.addEventListener(Twitch.Player.ENDED, function () {
        state.playing = false;
        state.ended = true;
        banner.classList.remove("hidden");
        banner.textContent = "直播已结束";
        notifyHost("ENDED");
      });

      // Official Twitch Player API controls callable from Android WebView evaluateJavascript
      window.mikuTwitchControl = {
        getState: function () {
          syncQualities();
          return JSON.stringify(state);
        },
        setQuality: function (group) {
          try {
            player.setQuality(String(group));
            syncQualities();
            notifyHost("QUALITY_CHANGED");
            return true;
          } catch (e) {
            return false;
          }
        },
        play: function () { try { player.play(); return true; } catch (e) { return false; } },
        pause: function () { try { player.pause(); return true; } catch (e) { return false; } },
        setMuted: function (m) { try { player.setMuted(Boolean(m)); return true; } catch (e) { return false; } }
      };
    })();
  </script>
</body>
</html>`;
}

export async function handleRequest(
  request: Request,
  env: Env,
  fetchFn: typeof fetch = fetch,
): Promise<Response> {
  if (request.method !== "GET" && request.method !== "HEAD") {
    return jsonResponse({ error: "METHOD_NOT_ALLOWED", message: "仅支持 GET 请求" }, 405);
  }

  const url = new URL(request.url);
  const path = url.pathname.replace(/\/+$/, "") || "/";

  // Health probe
  if (path === "/api/twitch/health") {
    const configured = Boolean((env.TWITCH_CLIENT_ID ?? "").trim() && (env.TWITCH_CLIENT_SECRET ?? "").trim());
    return jsonResponse({
      ok: true,
      service: "mikumiku-twitch-worker",
      credentialsConfigured: configured,
      embedHost: url.hostname,
    });
  }

  // Official Twitch Interactive Embed Host Page: /player?channel=<login>
  if (path === "/player") {
    const channel = (url.searchParams.get("channel") ?? "").trim().toLowerCase();
    if (!LOGIN_REGEX.test(channel)) {
      return jsonResponse({ error: "INVALID_CHANNEL", message: "无效的 Twitch 主播名称" }, 400);
    }
    const extraParents = (env.EXTRA_EMBED_PARENTS ?? "")
      .split(",")
      .map((s) => s.trim())
      .filter((s) => /^[a-zA-Z0-9.-]+$/.test(s));
    const parents = Array.from(new Set([url.hostname, ...extraParents]));
    const html = buildOfficialEmbedHtml(channel, parents);
    return new Response(html, {
      status: 200,
      headers: {
        "content-type": "text/html; charset=utf-8",
        "cache-control": "public, max-age=300",
        "x-content-type-options": "nosniff",
      },
    });
  }

  // Per-IP rate limit on API routes
  const ip = request.headers.get("cf-connecting-ip") ?? "local";
  const rateLimit = Math.max(10, Number.parseInt(env.RATE_LIMIT_PER_MIN ?? "90", 10) || 90);
  if (!checkRateLimit(ip, rateLimit, Date.now())) {
    return jsonResponse({ error: "RATE_LIMITED", message: "请求过于频繁，请稍后重试" }, 429);
  }

  // Edge cache check for GET API endpoints
  const cacheStorage = typeof caches !== "undefined" ? (caches as unknown as { default?: Cache }).default : undefined;
  const cacheKey = new Request(url.toString(), { method: "GET" });
  if (cacheStorage && request.method === "GET") {
    const cached = await cacheStorage.match(cacheKey);
    if (cached) return cached;
  }

  try {
    let response: Response;

    switch (path) {
      case "/api/twitch/streams": {
        const q = new URLSearchParams();
        q.set("first", String(clampFirst(url.searchParams.get("first"), 20, 40)));
        const after = url.searchParams.get("after")?.trim();
        if (after && CURSOR_REGEX.test(after)) q.set("after", after);
        const gameIds = parseListParam(url.searchParams, "game_id", NUMERIC_ID_REGEX, 10);
        gameIds.forEach((g) => q.append("game_id", g));
        const langs = parseListParam(url.searchParams, "language", LANG_REGEX, 5);
        langs.forEach((l) => q.append("language", l));
        const logins = parseListParam(url.searchParams, "user_login", LOGIN_REGEX, 50);
        logins.forEach((l) => q.append("user_login", l.toLowerCase()));
        const userIds = parseListParam(url.searchParams, "user_id", NUMERIC_ID_REGEX, 50);
        userIds.forEach((id) => q.append("user_id", id));

        const raw = await helixGet<{ data?: Array<Record<string, unknown>>; pagination?: { cursor?: string } }>(
          env,
          "/streams",
          q,
          fetchFn,
        );
        const enriched = await attachUserAvatars(env, raw.data ?? [], fetchFn);
        response = jsonResponse({ data: enriched, pagination: raw.pagination ?? {} }, 200, TTL_STREAMS_SEC);
        break;
      }

      case "/api/twitch/games": {
        const q = new URLSearchParams();
        const ids = parseListParam(url.searchParams, "id", NUMERIC_ID_REGEX, 30);
        const names = url.searchParams.getAll("name").map((s) => s.trim()).filter((s) => s.length >= 1 && s.length <= 80).slice(0, 20);
        if (ids.length > 0 || names.length > 0) {
          ids.forEach((id) => q.append("id", id));
          names.forEach((n) => q.append("name", n));
          const raw = await helixGet<{ data?: unknown[] }>(env, "/games", q, fetchFn);
          response = jsonResponse({ data: raw.data ?? [], pagination: {} }, 200, TTL_GAMES_SEC);
        } else {
          q.set("first", String(clampFirst(url.searchParams.get("first"), 30, 50)));
          const after = url.searchParams.get("after")?.trim();
          if (after && CURSOR_REGEX.test(after)) q.set("after", after);
          const raw = await helixGet<{ data?: unknown[]; pagination?: { cursor?: string } }>(
            env,
            "/games/top",
            q,
            fetchFn,
          );
          response = jsonResponse({ data: raw.data ?? [], pagination: raw.pagination ?? {} }, 200, TTL_GAMES_SEC);
        }
        break;
      }

      case "/api/twitch/search/channels": {
        const keyword = (url.searchParams.get("query") ?? "").trim();
        if (keyword.length < 1 || keyword.length > 80) {
          return jsonResponse({ error: "INVALID_QUERY", message: "搜索关键词长度需在 1~80 字之间" }, 400);
        }
        const q = new URLSearchParams({
          query: keyword,
          first: String(clampFirst(url.searchParams.get("first"), 20, 40)),
        });
        if (url.searchParams.get("live_only") === "true") q.set("live_only", "true");
        const after = url.searchParams.get("after")?.trim();
        if (after && CURSOR_REGEX.test(after)) q.set("after", after);
        const raw = await helixGet<{ data?: unknown[]; pagination?: { cursor?: string } }>(
          env,
          "/search/channels",
          q,
          fetchFn,
        );
        response = jsonResponse({ data: raw.data ?? [], pagination: raw.pagination ?? {} }, 200, TTL_SEARCH_SEC);
        break;
      }

      case "/api/twitch/search/categories": {
        const keyword = (url.searchParams.get("query") ?? "").trim();
        if (keyword.length < 1 || keyword.length > 80) {
          return jsonResponse({ error: "INVALID_QUERY", message: "分类关键词长度需在 1~80 字之间" }, 400);
        }
        const q = new URLSearchParams({
          query: keyword,
          first: String(clampFirst(url.searchParams.get("first"), 20, 40)),
        });
        const after = url.searchParams.get("after")?.trim();
        if (after && CURSOR_REGEX.test(after)) q.set("after", after);
        const raw = await helixGet<{ data?: unknown[]; pagination?: { cursor?: string } }>(
          env,
          "/search/categories",
          q,
          fetchFn,
        );
        response = jsonResponse({ data: raw.data ?? [], pagination: raw.pagination ?? {} }, 200, TTL_SEARCH_SEC);
        break;
      }

      case "/api/twitch/users": {
        const ids = parseListParam(url.searchParams, "id", NUMERIC_ID_REGEX, 50);
        const logins = parseListParam(url.searchParams, "login", LOGIN_REGEX, 50);
        if (ids.length === 0 && logins.length === 0) {
          return jsonResponse({ error: "MISSING_PARAM", message: "请提供 id 或 login 参数" }, 400);
        }
        const q = new URLSearchParams();
        ids.forEach((id) => q.append("id", id));
        logins.forEach((l) => q.append("login", l.toLowerCase()));
        const raw = await helixGet<{ data?: unknown[] }>(env, "/users", q, fetchFn);
        response = jsonResponse({ data: raw.data ?? [] }, 200, TTL_META_SEC);
        break;
      }

      case "/api/twitch/channels": {
        const ids = parseListParam(url.searchParams, "broadcaster_id", NUMERIC_ID_REGEX, 50);
        if (ids.length === 0) {
          return jsonResponse({ error: "MISSING_PARAM", message: "请提供 broadcaster_id 参数" }, 400);
        }
        const q = new URLSearchParams();
        ids.forEach((id) => q.append("broadcaster_id", id));
        const raw = await helixGet<{ data?: unknown[] }>(env, "/channels", q, fetchFn);
        response = jsonResponse({ data: raw.data ?? [] }, 200, TTL_META_SEC);
        break;
      }

      case "/api/twitch/status": {
        const logins = parseListParam(url.searchParams, "user_login", LOGIN_REGEX, 50);
        const ids = parseListParam(url.searchParams, "user_id", NUMERIC_ID_REGEX, 50);
        if (logins.length === 0 && ids.length === 0) {
          return jsonResponse({ error: "MISSING_PARAM", message: "请提供 user_login 或 user_id 参数" }, 400);
        }
        const q = new URLSearchParams();
        logins.forEach((l) => q.append("user_login", l.toLowerCase()));
        ids.forEach((id) => q.append("user_id", id));
        const raw = await helixGet<{ data?: Array<Record<string, unknown>> }>(env, "/streams", q, fetchFn);
        const liveStreams = raw.data ?? [];
        const liveByLogin = new Map(liveStreams.map((s) => [String(s.user_login ?? "").toLowerCase(), s]));
        const liveById = new Map(liveStreams.map((s) => [String(s.user_id ?? ""), s]));
        const statuses = [
          ...logins.map((login) => {
            const s = liveByLogin.get(login.toLowerCase());
            return {
              user_login: login.toLowerCase(),
              user_id: s ? String(s.user_id ?? "") : "",
              is_live: Boolean(s),
              title: s ? String(s.title ?? "") : "",
              game_name: s ? String(s.game_name ?? "") : "",
              viewer_count: s ? Number(s.viewer_count ?? 0) : 0,
              thumbnail_url: s ? String(s.thumbnail_url ?? "") : "",
              language: s ? String(s.language ?? "") : "",
            };
          }),
          ...ids.map((id) => {
            const s = liveById.get(id);
            return {
              user_login: s ? String(s.user_login ?? "").toLowerCase() : "",
              user_id: id,
              is_live: Boolean(s),
              title: s ? String(s.title ?? "") : "",
              game_name: s ? String(s.game_name ?? "") : "",
              viewer_count: s ? Number(s.viewer_count ?? 0) : 0,
              thumbnail_url: s ? String(s.thumbnail_url ?? "") : "",
              language: s ? String(s.language ?? "") : "",
            };
          }),
        ];
        response = jsonResponse({ data: statuses }, 200, TTL_META_SEC);
        break;
      }

      default:
        return jsonResponse({ error: "NOT_FOUND", message: "接口不存在（仅开放白名单 Twitch 路由）" }, 404);
    }

    if (cacheStorage && response.status === 200) {
      await cacheStorage.put(cacheKey, response.clone());
    }
    return response;
  } catch (err) {
    if (err instanceof HttpError) {
      return jsonResponse({ error: err.code, message: err.message }, err.status);
    }
    return jsonResponse({ error: "INTERNAL_ERROR", message: "服务端处理失败，请稍后重试" }, 500);
  }
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    return handleRequest(request, env, fetch);
  },
};
