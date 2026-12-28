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
const OAUTH_AUTHORIZE_URL = "https://id.twitch.tv/oauth2/authorize";
const OAUTH_TOKEN_URL = "https://id.twitch.tv/oauth2/token";
const OAUTH_REVOKE_URL = "https://id.twitch.tv/oauth2/revoke";
const OAUTH_SCOPES = "user:read:follows chat:read chat:edit";
const APP_DEEP_LINK_CALLBACK = "mikumiku://twitch/oauth-callback";

const LOGIN_REGEX = /^[a-zA-Z0-9_]{2,25}$/;
const NUMERIC_ID_REGEX = /^[0-9]{1,20}$/;
const LANG_REGEX = /^[a-z]{2,3}$/;
const CURSOR_REGEX = /^[a-zA-Z0-9=_-]{1,120}$/;
const OAUTH_STATE_REGEX = /^[a-zA-Z0-9_-]{16,128}$/;
const OAUTH_CODE_REGEX = /^[a-zA-Z0-9_-]{8,128}$/;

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

async function helixUserGet<T>(
  env: Env,
  userAccessToken: string,
  path: string,
  query: URLSearchParams,
  fetchFn: typeof fetch,
): Promise<T> {
  const clientId = (env.TWITCH_CLIENT_ID ?? "").trim();
  if (!clientId) {
    throw new HttpError(503, "TWITCH_CREDENTIALS_NOT_CONFIGURED", "服务端尚未配置 TWITCH_CLIENT_ID");
  }
  const qs = query.toString();
  const url = `${HELIX_BASE}${path}${qs ? `?${qs}` : ""}`;
  const resp = await fetchFn(url, {
    method: "GET",
    headers: {
      "Client-Id": clientId,
      Authorization: `Bearer ${userAccessToken}`,
      Accept: "application/json",
    },
  });
  if (resp.status === 401) {
    throw new HttpError(401, "TWITCH_USER_UNAUTHORIZED", "Twitch 用户授权已过期或无效，请重新登录");
  }
  if (resp.status === 429) {
    throw new HttpError(429, "TWITCH_RATE_LIMITED", "Twitch API 请求频率受限，请稍后重试");
  }
  if (resp.status === 403) {
    throw new HttpError(403, "TWITCH_FORBIDDEN", "当前账号权限不足，缺少 user:read:follows");
  }
  if (!resp.ok) {
    throw new HttpError(502, "TWITCH_UPSTREAM_ERROR", `Twitch 上游异常 (HTTP ${resp.status})`);
  }
  return (await resp.json()) as T;
}

function extractBearerToken(request: Request): string {
  const auth = (request.headers.get("authorization") ?? "").trim();
  if (!auth.toLowerCase().startsWith("bearer ")) {
    throw new HttpError(401, "MISSING_USER_TOKEN", "缺少 Twitch 用户授权令牌");
  }
  const token = auth.slice(7).trim();
  if (token.length < 10 || token.length > 512) {
    throw new HttpError(401, "INVALID_USER_TOKEN", "无效的 Twitch 用户授权令牌");
  }
  return token;
}

function escapeHtmlAttr(raw: string): string {
  return raw
    .replace(/&/g, "&amp;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;");
}

function buildOAuthCallbackHtml(deepLinkUrl: string, hasError: boolean): string {
  const safeHref = escapeHtmlAttr(deepLinkUrl);
  const safeJsUrl = JSON.stringify(deepLinkUrl);
  const title = hasError ? "Twitch 授权未完成" : "Twitch 授权成功，正在返回 MikuMiku…";
  const subtitle = hasError
    ? "请点击下方按钮返回 MikuMiku 查看详情。"
    : "如页面未自动跳转，请点击下方按钮返回应用完成登录（URL 中不含任何访问令牌）。";
  return `<!DOCTYPE html>
<html lang="zh-CN">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>MikuMiku Twitch 授权回调</title>
  <style>
    body { margin: 0; min-height: 100vh; display: flex; align-items: center; justify-content: center; background: #0e0e10; color: #efeff1; font-family: system-ui, -apple-system, sans-serif; padding: 24px; box-sizing: border-box; }
    .card { max-width: 360px; width: 100%; background: #18181b; border: 1px solid #2f2f35; border-radius: 16px; padding: 24px; text-align: center; }
    h1 { font-size: 18px; margin: 0 0 10px; }
    p { font-size: 13px; color: #adadb8; line-height: 1.5; margin: 0 0 20px; }
    a.btn { display: inline-block; background: #9146ff; color: #fff; text-decoration: none; font-weight: 700; padding: 11px 22px; border-radius: 999px; font-size: 14px; }
  </style>
</head>
<body>
  <div class="card">
    <h1>${title}</h1>
    <p>${subtitle}</p>
    <a class="btn" href="${safeHref}">返回 MikuMiku</a>
  </div>
  <script>
    setTimeout(function () { window.location.replace(${safeJsUrl}); }, 120);
  </script>
</body>
</html>`;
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

function buildOfficialEmbedHtml(
  channel: string,
  parents: string[],
  options: { autoplay: boolean; muted: boolean; qualityPref?: string } = { autoplay: true, muted: true, qualityPref: "auto" },
): string {
  const safeChannel = channel.toLowerCase();
  const safeParentsJson = JSON.stringify(parents);
  const autoplayFlag = Boolean(options.autoplay);
  const mutedFlag = Boolean(options.muted);
  const qPref =
    options.qualityPref === "smooth" ||
    options.qualityPref === "balanced" ||
    options.qualityPref === "hd"
      ? options.qualityPref
      : "auto";
  return `<!DOCTYPE html>
<html lang="zh-CN">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no, viewport-fit=cover" />
  <title>${safeChannel} · Twitch Official Player</title>
  <style>
    html, body {
      margin: 0;
      padding: 0;
      width: 100%;
      height: 100%;
      background: #0e0e10;
      overflow: hidden;
      visibility: visible;
      opacity: 1;
      touch-action: manipulation;
    }
    #twitch-embed {
      position: relative;
      width: 100%;
      height: 100%;
      visibility: visible;
      opacity: 1;
    }
    #twitch-embed iframe {
      display: block;
      width: 100% !important;
      height: 100% !important;
      border: 0 !important;
      visibility: visible !important;
      opacity: 1 !important;
    }
  </style>
  <script src="https://player.twitch.tv/js/embed/v1.js"></script>
</head>
<body>
  <div id="twitch-embed"></div>
  <script>
    (function () {
      if (window.__MIKU_TWITCH_INIT__) return;
      window.__MIKU_TWITCH_INIT__ = true;
      window.__MIKU_TWITCH_V2__ = true;
      window.__MIKU_TWITCH_V3__ = true;

      var initAutoplay = ${autoplayFlag ? "true" : "false"};
      var initMuted = ${mutedFlag ? "true" : "false"};
      var qualityPref = ${JSON.stringify(qPref)};

      var state = {
        pageVersion: 3,
        phase: "INITIALIZING",
        recoveryState: "NORMAL",
        lastEvent: "",
        ready: false,
        playing: false,
        paused: true,
        blocked: false,
        online: false,
        offline: false,
        ended: false,
        muted: initMuted,
        autoplay: initAutoplay,
        qualityPref: qualityPref,
        currentQuality: "auto",
        qualities: [],
        innerWidth: window.innerWidth || 0,
        innerHeight: window.innerHeight || 0,
        iframeWidth: 0,
        iframeHeight: 0,
        statsLabel: "",
        videoResolution: "",
        fps: -1,
        playbackRate: -1,
        bufferSize: -1,
        skippedFrames: -1,
        codecs: "",
        stutterCount: 0,
        totalStutterMs: 0,
        stutterReason: "",
        adOrTransitionActive: false,
        autoSwitchCount: 0,
        error: ""
      };

      function syncMetrics() {
        try {
          state.innerWidth = Math.round(window.innerWidth || 0);
          state.innerHeight = Math.round(window.innerHeight || 0);
          var f = document.querySelector("#twitch-embed iframe");
          if (f) {
            var r = f.getBoundingClientRect();
            state.iframeWidth = Math.round(r.width || 0);
            state.iframeHeight = Math.round(r.height || 0);
            var curAllow = f.getAttribute("allow") || "";
            if (curAllow.indexOf("encrypted-media") === -1) {
              f.setAttribute("allow", "autoplay; fullscreen; encrypted-media; picture-in-picture");
            }
            f.setAttribute("allowfullscreen", "true");
          }
        } catch (e) {}
      }

      function notifyHost(eventType, extra) {
        syncMetrics();
        if (eventType) state.lastEvent = String(eventType);
        try {
          var payload = Object.assign({ event: eventType || state.lastEvent, channel: ${JSON.stringify(safeChannel)} }, state, extra || {});
          window.__MIKU_TWITCH_STATE__ = payload;
          if (window.MikuTwitchBridge && typeof window.MikuTwitchBridge.onPlayerEvent === "function") {
            window.MikuTwitchBridge.onPlayerEvent(JSON.stringify(payload));
          }
          if (window.parent && window.parent !== window) {
            window.parent.postMessage(payload, "*");
          }
        } catch (e) {}
      }

      window.addEventListener("resize", function () {
        notifyHost("RESIZE");
      });

      if (typeof Twitch === "undefined" || !Twitch.Player) {
        state.phase = "ERROR";
        state.error = "TWITCH_EMBED_SDK_UNAVAILABLE";
        notifyHost("ERROR");
        return;
      }

      var player = new Twitch.Player("twitch-embed", {
        width: "100%",
        height: "100%",
        channel: ${JSON.stringify(safeChannel)},
        parent: ${safeParentsJson},
        autoplay: initAutoplay,
        muted: initMuted
      });

      function syncPlayerProperties() {
        try {
          var list = player.getQualities() || [];
          state.qualities = list.map(function (q) {
            return { group: String(q.group || ""), name: String(q.name || q.group || "") };
          });
          state.currentQuality = String(player.getQuality() || "auto");
          if (typeof player.getMuted === "function") {
            state.muted = Boolean(player.getMuted());
          }
          if (typeof player.isPaused === "function") {
            state.paused = Boolean(player.isPaused());
          }
        } catch (e) {}
      }

      // Conservative 6-state Ad-End & Stall Recovery FSM:
      // NORMAL -> BRIEF_BUFFERING -> SUSPECTED_STALL -> CONFIRMED_STALL -> RECOVERING -> RECOVERY_FAILED
      // - NEVER calls location.reload() or recreates WebView!
      // - NEVER forces setMuted(true) over user's audio choice!
      // - Guards ad transitions (abrupt resolution/stats shift or brief pause) before confirming stall.
      var manualQuality = false;
      var startupPrefApplied = false;
      var playingSinceMs = 0;
      var lowNetSamples = 0, highDropSamples = 0, healthySamples = 0;
      var lastSample = 0, lastSwitch = 0, lastDrops = null, lastResHeight = 0;
      var adOrTransitionGuardUntil = 0;
      var cap = Infinity;

      var userExplicitlyPaused = false;
      var lastObservedTimeSec = -1;
      var stallStartedAtMs = 0;
      var stallSuspectSamples = 0;
      var recoveryAttempts = 0;
      var lastRecoveryAtMs = 0;

      function clearRecoveryState() {
        if (stallStartedAtMs > 0 && state.recoveryState !== "NORMAL") {
          var dt = Math.max(0, Date.now() - stallStartedAtMs);
          if (dt >= 1500) {
            state.totalStutterMs += dt;
          }
        }
        stallStartedAtMs = 0;
        stallSuspectSamples = 0;
        recoveryAttempts = 0;
        state.recoveryState = "NORMAL";
      }

      function findQualityNear(targetMinH, targetMaxH, prefer30Fps) {
        var best = null, bestH = 0, bestScore = -1;
        state.qualities.forEach(function (q) {
          var m = /^([0-9]{3,4})p([0-9]{2})?/i.exec(q.group);
          var h = m ? Number(m[1]) : 0;
          var qFps = m && m[2] ? Number(m[2]) : 30;
          if (h >= targetMinH && h <= targetMaxH) {
            var score = h * 10 + (prefer30Fps ? (qFps <= 35 ? 5 : 0) : (qFps >= 50 ? 5 : 0));
            if (score > bestScore) {
              best = q.group;
              bestH = h;
              bestScore = score;
            }
          }
        });
        return best ? { group: best, height: bestH } : null;
      }

      function applyStartupPreferenceIfNeeded() {
        if (manualQuality || startupPrefApplied || state.qualities.length === 0) return;
        if (qualityPref === "smooth") {
          var qSmooth = findQualityNear(360, 480, true);
          if (qSmooth && qSmooth.group !== state.currentQuality) {
            startupPrefApplied = true;
            lastSwitch = Date.now();
            player.setQuality(qSmooth.group);
            cap = qSmooth.height;
          }
        } else if (qualityPref === "balanced") {
          var qBal = findQualityNear(720, 720, true) || findQualityNear(480, 720, true);
          if (qBal && qBal.group !== state.currentQuality) {
            startupPrefApplied = true;
            lastSwitch = Date.now();
            player.setQuality(qBal.group);
            cap = qBal.height;
          }
        }
      }

      player.addEventListener(Twitch.Player.READY, function () {
        state.ready = true;
        state.error = "";
        syncPlayerProperties();
        applyStartupPreferenceIfNeeded();
        if (!state.playing) {
          state.phase = initAutoplay ? "READY" : "WAITING_USER";
        }
        notifyHost("READY");
      });

      if (Twitch.Player.PLAY) {
        player.addEventListener(Twitch.Player.PLAY, function () {
          state.ready = true;
          state.blocked = false;
          state.paused = false;
          userExplicitlyPaused = false;
          if (!state.playing) {
            state.phase = "BUFFERING";
          }
          syncPlayerProperties();
          notifyHost("PLAY");
        });
      }

      player.addEventListener(Twitch.Player.PLAYING, function () {
        state.ready = true;
        state.playing = true;
        state.paused = false;
        state.blocked = false;
        state.offline = false;
        state.ended = false;
        state.error = "";
        state.phase = "PLAYING";
        userExplicitlyPaused = false;
        clearRecoveryState();
        syncPlayerProperties();
        notifyHost("PLAYING");
      });

      player.addEventListener(Twitch.Player.PAUSE, function () {
        state.playing = false;
        state.paused = true;
        if (state.adOrTransitionActive) {
          // Brief pause during ad transition: enter BRIEF_BUFFERING instead of permanent pause
          state.recoveryState = "BRIEF_BUFFERING";
        } else if (!state.offline && !state.ended && !state.blocked) {
          state.phase = "PAUSED";
        }
        syncPlayerProperties();
        notifyHost("PAUSE");
      });

      if (Twitch.Player.PLAYBACK_BLOCKED) {
        player.addEventListener(Twitch.Player.PLAYBACK_BLOCKED, function () {
          state.playing = false;
          state.paused = true;
          state.blocked = true;
          state.phase = "BLOCKED";
          syncPlayerProperties();
          notifyHost("PLAYBACK_BLOCKED");
        });
      }

      player.addEventListener(Twitch.Player.ONLINE, function () {
        state.online = true;
        state.offline = false;
        syncPlayerProperties();
        notifyHost("ONLINE");
      });

      player.addEventListener(Twitch.Player.OFFLINE, function () {
        if (state.adOrTransitionActive) return;
        state.playing = false;
        state.online = false;
        state.offline = true;
        state.phase = "OFFLINE";
        clearRecoveryState();
        syncPlayerProperties();
        notifyHost("OFFLINE");
      });

      player.addEventListener(Twitch.Player.ENDED, function () {
        state.playing = false;
        state.ended = true;
        state.phase = "ENDED";
        clearRecoveryState();
        syncPlayerProperties();
        notifyHost("ENDED");
      });

      function attemptGentleRecovery(now) {
        if (recoveryAttempts >= 2) {
          state.recoveryState = "RECOVERY_FAILED";
          state.stutterReason = "广告或网络切换后画面停滞，请手动重连";
          notifyHost("RECOVERY_FAILED");
          return;
        }
        if (now - lastRecoveryAtMs < 6000) return;
        recoveryAttempts += 1;
        lastRecoveryAtMs = now;
        state.recoveryState = "RECOVERING";
        state.stutterReason = "尝试温和恢复播放（第 " + recoveryAttempts + " 次）";
        try {
          // Strictly preserve current mute state — NEVER force setMuted(true)!
          var desiredMuted = Boolean(state.muted);
          if (typeof player.setMuted === "function") {
            player.setMuted(desiredMuted);
          }
          if (typeof player.play === "function") {
            player.play();
          }
        } catch (e) {}
        notifyHost("RECOVERING");
      }

      function samplePlayback() {
        var now = Date.now();
        if (document.hidden || state.offline || state.ended || state.blocked || userExplicitlyPaused) {
          lowNetSamples = 0;
          highDropSamples = 0;
          healthySamples = 0;
          lastDrops = null;
          state.adOrTransitionActive = false;
          return;
        }
        if (now - lastSample < 1500) return;
        if (now - lastSample > 6000) {
          lowNetSamples = 0;
          highDropSamples = 0;
          healthySamples = 0;
          lastDrops = null;
        }
        lastSample = now;

        // Check post-ad / stall progression via currentTime + playbackStats
        try {
          var curTime = typeof player.getCurrentTime === "function" ? Number(player.getCurrentTime()) : -1;
          var s = typeof player.getPlaybackStats === "function" ? player.getPlaybackStats() : null;
          var timeAdvanced = Number.isFinite(curTime) && curTime >= 0 && lastObservedTimeSec >= 0 && (curTime - lastObservedTimeSec) > 0.15;
          var timeStalled = Number.isFinite(curTime) && curTime >= 0 && lastObservedTimeSec >= 0 && Math.abs(curTime - lastObservedTimeSec) <= 0.15;
          if (Number.isFinite(curTime) && curTime >= 0) {
            lastObservedTimeSec = curTime;
          }

          if (state.playing && playingSinceMs === 0) playingSinceMs = now;

          var drops = s && Number.isFinite(s.skippedFrames) ? s.skippedFrames : null;
          var dropDelta = (drops !== null && lastDrops !== null && drops >= lastDrops) ? (drops - lastDrops) : 0;
          lastDrops = drops;

          var resolution = s ? String(s.videoResolution || "").slice(0, 24) : "";
          var height = Number(resolution.split("x")[1]) || 0;
          var buf = s && Number.isFinite(s.bufferSize) ? s.bufferSize : -1;
          var rate = s && Number.isFinite(s.playbackRate) ? s.playbackRate : -1;
          var fps = s && Number.isFinite(s.fps) ? s.fps : -1;
          var codecs = s ? String(s.codecs || "").slice(0, 28) : "";

          state.videoResolution = resolution;
          state.fps = fps >= 0 ? Math.round(fps) : -1;
          state.playbackRate = rate >= 0 ? Math.round(rate) : -1;
          state.bufferSize = buf >= 0 ? Number(buf.toFixed(2)) : -1;
          state.skippedFrames = drops !== null ? Math.round(drops) : -1;
          state.codecs = codecs;

          var parts = [];
          if (height > 0) parts.push(resolution);
          if (buf >= 0) parts.push("缓冲 " + buf.toFixed(1) + "s");
          if (rate >= 0) parts.push(Math.round(rate) + " kbps");
          if (fps >= 0) parts.push(Math.round(fps) + " FPS");
          if (drops !== null) parts.push("掉帧 " + Math.round(drops));
          if (codecs) parts.push(codecs);
          state.statsLabel = parts.join(" · ");

          // Detect abrupt resolution or stats reset (common at Twitch ad start/end) -> 16s conservative guard
          if (lastResHeight > 0 && height > 0 && Math.abs(height - lastResHeight) >= 240 && now - lastSwitch > 4000) {
            adOrTransitionGuardUntil = Math.max(adOrTransitionGuardUntil, now + 16000);
            lowNetSamples = 0;
            highDropSamples = 0;
            stallSuspectSamples = 0;
          }
          if (height > 0) lastResHeight = height;
          state.adOrTransitionActive = now < adOrTransitionGuardUntil;

          // Conservative 6-state recovery evaluation (only after stream has started playing at least once!)
          if (playingSinceMs > 0) {
            var stuckAfterAdOrBuffer = (timeStalled && (buf <= 0.3 || !s || state.paused)) || (state.phase === "BUFFERING" && !timeAdvanced);
            if (timeAdvanced && state.playing && !state.paused) {
              if (state.recoveryState !== "NORMAL") {
                clearRecoveryState();
                notifyHost("RECOVERED");
              }
            } else if (stuckAfterAdOrBuffer) {
              if (stallStartedAtMs === 0) stallStartedAtMs = now;
              stallSuspectSamples += 1;
              var stallElapsed = now - stallStartedAtMs;
              if (stallSuspectSamples <= 2 || stallElapsed < 4000) {
                state.recoveryState = "BRIEF_BUFFERING";
              } else if (stallSuspectSamples <= 4 || stallElapsed < 8000) {
                state.recoveryState = "SUSPECTED_STALL";
              } else {
                if (state.recoveryState !== "CONFIRMED_STALL" && state.recoveryState !== "RECOVERING" && state.recoveryState !== "RECOVERY_FAILED") {
                  state.recoveryState = "CONFIRMED_STALL";
                  state.stutterCount += 1;
                  notifyHost("CONFIRMED_STALL");
                }
                attemptGentleRecovery(now);
              }
            }
          }

          if (!state.playing || state.paused || manualQuality || state.adOrTransitionActive || !(height > 0)) return;
          var playAgeMs = now - playingSinceMs;
          if (playAgeMs < 5000) return;

          var netStarved = buf >= 0 && buf < 0.7;
          var decoderDropped = dropDelta >= 15 && (buf < 0 || buf >= 1.4);

          lowNetSamples = netStarved ? lowNetSamples + 1 : 0;
          highDropSamples = decoderDropped ? highDropSamples + 1 : 0;
          healthySamples = (!netStarved && !decoderDropped && buf >= 3.5) ? healthySamples + 1 : 0;

          if (now - lastSwitch < 25000) return;

          if (lowNetSamples >= 3 || highDropSamples >= 3) {
            state.stutterCount += 1;
            state.stutterReason = lowNetSamples >= 3 ? "网络缓冲偏低" : "解码掉帧偏高";
            var limit = Math.min(cap - 1, height > 720 ? 720 : 480, height - 1);
            var down = findQualityNear(360, limit, true);
            lowNetSamples = 0;
            highDropSamples = 0;
            healthySamples = 0;
            if (down && down.group !== state.currentQuality) {
              lastSwitch = now;
              state.autoSwitchCount++;
              player.setQuality(down.group);
              cap = down.height;
              notifyHost("AUTO_STEP_DOWN");
            } else if (cap !== Infinity && height <= 480) {
              lastSwitch = now;
              state.autoSwitchCount++;
              player.setQuality("auto");
              cap = Infinity;
              notifyHost("AUTO_RESTORE_ABR");
            }
          } else if (playAgeMs >= 10000 && healthySamples >= 5) {
            if (qualityPref === "hd" && height < 1080) {
              var hd = findQualityNear(1080, 1080, false) || findQualityNear(720, 1080, false);
              if (hd && hd.group !== state.currentQuality) {
                lastSwitch = now;
                healthySamples = 0;
                state.autoSwitchCount++;
                player.setQuality(hd.group);
                notifyHost("AUTO_STEP_UP");
              }
            } else if (qualityPref === "balanced" && height < 720) {
              var bal = findQualityNear(720, 720, true);
              if (bal && bal.group !== state.currentQuality) {
                lastSwitch = now;
                healthySamples = 0;
                state.autoSwitchCount++;
                player.setQuality(bal.group);
                notifyHost("AUTO_STEP_UP");
              }
            } else if (cap !== Infinity && qualityPref === "auto") {
              lastSwitch = now;
              healthySamples = 0;
              cap = Infinity;
              state.autoSwitchCount++;
              player.setQuality("auto");
              notifyHost("AUTO_RESTORE_ABR");
            }
          }
        } catch (e) {
          lowNetSamples = 0;
          highDropSamples = 0;
        }
      }

      window.mikuTwitchControl = {
        getState: function () {
          syncMetrics();
          syncPlayerProperties();
          samplePlayback();
          return JSON.stringify(state);
        },
        setQuality: function (group) {
          try {
            var g = String(group);
            if (!state.qualities.some(function(q) { return q.group === g; })) return false;
            player.setQuality(g);
            manualQuality = (g !== "auto");
            if (g === "auto") { cap = Infinity; }
            syncPlayerProperties();
            notifyHost("QUALITY_CHANGED");
            return true;
          } catch (e) {
            return false;
          }
        },
        setQualityPreference: function (pref) {
          try {
            var p = String(pref || "auto").toLowerCase();
            if (p !== "auto" && p !== "smooth" && p !== "balanced" && p !== "hd") p = "auto";
            qualityPref = p;
            state.qualityPref = p;
            manualQuality = false;
            startupPrefApplied = false;
            cap = Infinity;
            if (p === "auto") {
              player.setQuality("auto");
            } else if (p === "smooth" || p === "balanced") {
              applyStartupPreferenceIfNeeded();
            } else if (p === "hd") {
              var hd = findQualityNear(1080, 1080, false) || findQualityNear(720, 1080, false);
              if (hd) player.setQuality(hd.group);
            }
            syncPlayerProperties();
            notifyHost("PREF_CHANGED");
            return true;
          } catch (e) {
            return false;
          }
        },
        play: function () {
          try {
            userExplicitlyPaused = false;
            player.play();
            notifyHost("API_PLAY");
            return true;
          } catch (e) {
            return false;
          }
        },
        playWithSound: function () {
          try {
            userExplicitlyPaused = false;
            player.setMuted(false);
            player.play();
            syncPlayerProperties();
            notifyHost("API_PLAY_WITH_SOUND");
            return true;
          } catch (e) {
            return false;
          }
        },
        playMuted: function () {
          try {
            userExplicitlyPaused = false;
            player.setMuted(true);
            player.play();
            syncPlayerProperties();
            notifyHost("API_PLAY_MUTED");
            return true;
          } catch (e) {
            return false;
          }
        },
        recoverPlayback: function () {
          try {
            userExplicitlyPaused = false;
            var keepMuted = Boolean(state.muted);
            if (typeof player.setMuted === "function") player.setMuted(keepMuted);
            player.play();
            syncPlayerProperties();
            notifyHost("API_RECOVER");
            return true;
          } catch (e) {
            return false;
          }
        },
        pause: function () {
          try {
            userExplicitlyPaused = true;
            player.pause();
            return true;
          } catch (e) {
            return false;
          }
        },
        setMuted: function (m) {
          try {
            player.setMuted(Boolean(m));
            syncPlayerProperties();
            notifyHost("MUTED_CHANGED");
            return true;
          } catch (e) {
            return false;
          }
        }
      };

      notifyHost("BOOT");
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
  const url = new URL(request.url);
  const path = url.pathname.replace(/\/+$/, "") || "/";

  const isOAuthPostRoute =
    path === "/api/twitch/oauth/exchange" ||
    path === "/api/twitch/oauth/refresh" ||
    path === "/api/twitch/oauth/revoke";

  if (request.method === "POST") {
    if (!isOAuthPostRoute) {
      return jsonResponse({ error: "METHOD_NOT_ALLOWED", message: "此路由仅支持 GET 请求" }, 405);
    }
  } else if (request.method !== "GET" && request.method !== "HEAD") {
    return jsonResponse({ error: "METHOD_NOT_ALLOWED", message: "不支持的请求方法" }, 405);
  }

  // Health probe
  if (path === "/api/twitch/health") {
    const configured = Boolean((env.TWITCH_CLIENT_ID ?? "").trim() && (env.TWITCH_CLIENT_SECRET ?? "").trim());
    return jsonResponse({
      ok: true,
      service: "mikumiku-twitch-worker",
      credentialsConfigured: configured,
      embedHost: url.hostname,
      playerVersion: 3,
      oauthSupported: true,
      oauthCallbackUrl: `${url.origin}/api/twitch/oauth/callback`,
    });
  }

  if (path === "/favicon.ico") {
    return new Response(null, { status: 204, headers: { "cache-control": "public, max-age=86400" } });
  }

  // Official Twitch OAuth 2.0 Authorization Code Start (redirects browser to id.twitch.tv)
  if (path === "/api/twitch/oauth/start") {
    const clientId = (env.TWITCH_CLIENT_ID ?? "").trim();
    if (!clientId) {
      return jsonResponse({ error: "TWITCH_CREDENTIALS_NOT_CONFIGURED", message: "服务端尚未配置 TWITCH_CLIENT_ID" }, 503);
    }
    const stateParam = (url.searchParams.get("state") ?? "").trim();
    if (!OAUTH_STATE_REGEX.test(stateParam)) {
      return jsonResponse({ error: "INVALID_STATE", message: "无效的 OAuth state 参数" }, 400);
    }
    const redirectUri = `${url.origin}/api/twitch/oauth/callback`;
    const authUrl = new URL(OAUTH_AUTHORIZE_URL);
    authUrl.searchParams.set("client_id", clientId);
    authUrl.searchParams.set("redirect_uri", redirectUri);
    authUrl.searchParams.set("response_type", "code");
    authUrl.searchParams.set("scope", OAUTH_SCOPES);
    authUrl.searchParams.set("state", stateParam);
    if (url.searchParams.get("force_verify") === "true") {
      authUrl.searchParams.set("force_verify", "true");
    }
    return new Response(null, {
      status: 302,
      headers: {
        location: authUrl.toString(),
        "cache-control": "no-store",
      },
    });
  }

  // Official Twitch OAuth 2.0 Callback -> hands ONLY short-lived `code` + `state` (or `error`) back to Android deep link (NEVER tokens!)
  if (path === "/api/twitch/oauth/callback") {
    const err = (url.searchParams.get("error") ?? "").trim();
    const errDesc = (url.searchParams.get("error_description") ?? "").trim();
    const code = (url.searchParams.get("code") ?? "").trim();
    const stateParam = (url.searchParams.get("state") ?? "").trim();
    const deepParams = new URLSearchParams();
    if (err) {
      deepParams.set("error", err.slice(0, 64));
      if (errDesc) deepParams.set("error_description", errDesc.slice(0, 160));
    } else if (OAUTH_CODE_REGEX.test(code) && OAUTH_STATE_REGEX.test(stateParam)) {
      deepParams.set("code", code);
      deepParams.set("state", stateParam);
    } else {
      deepParams.set("error", "invalid_callback");
    }
    const deepLink = `${APP_DEEP_LINK_CALLBACK}?${deepParams.toString()}`;
    return new Response(buildOAuthCallbackHtml(deepLink, Boolean(err || !OAUTH_CODE_REGEX.test(code))), {
      status: 200,
      headers: {
        "content-type": "text/html; charset=utf-8",
        "cache-control": "no-store",
        "x-content-type-options": "nosniff",
      },
    });
  }

  // Official Twitch Interactive Embed Host Page: /player?channel=<login>&autoplay=true&muted=false&qpref=auto
  if (path === "/player") {
    const channel = (url.searchParams.get("channel") ?? "").trim().toLowerCase();
    if (!LOGIN_REGEX.test(channel)) {
      return jsonResponse({ error: "INVALID_CHANNEL", message: "无效的 Twitch 主播名称" }, 400);
    }
    const autoplayParam = url.searchParams.get("autoplay");
    const mutedParam = url.searchParams.get("muted");
    const qprefParam = (url.searchParams.get("qpref") ?? "auto").trim().toLowerCase();
    const autoplay = autoplayParam === null ? true : autoplayParam !== "false";
    const muted = mutedParam === null ? false : mutedParam !== "false";
    const qualityPref =
      qprefParam === "smooth" || qprefParam === "balanced" || qprefParam === "hd" ? qprefParam : "auto";
    const extraParents = (env.EXTRA_EMBED_PARENTS ?? "")
      .split(",")
      .map((s) => s.trim())
      .filter((s) => /^[a-zA-Z0-9.-]+$/.test(s));
    const parents = Array.from(new Set([url.hostname, ...extraParents]));
    const html = buildOfficialEmbedHtml(channel, parents, { autoplay, muted, qualityPref });
    return new Response(html, {
      status: 200,
      headers: {
        "content-type": "text/html; charset=utf-8",
        "cache-control": "no-store",
        "x-content-type-options": "nosniff",
        "permissions-policy": "autoplay=*, fullscreen=*, encrypted-media=*",
      },
    });
  }

  // Per-IP rate limit on API routes
  const ip = request.headers.get("cf-connecting-ip") ?? "local";
  const rateLimit = Math.max(10, Number.parseInt(env.RATE_LIMIT_PER_MIN ?? "90", 10) || 90);
  if (!checkRateLimit(ip, rateLimit, Date.now())) {
    return jsonResponse({ error: "RATE_LIMITED", message: "请求过于频繁，请稍后重试" }, 429);
  }

  // Handle Confidential OAuth POST endpoints (NEVER cached, NEVER leaks client_secret!)
  if (request.method === "POST" && isOAuthPostRoute) {
    try {
      const clientId = (env.TWITCH_CLIENT_ID ?? "").trim();
      const clientSecret = (env.TWITCH_CLIENT_SECRET ?? "").trim();
      if (!clientId || !clientSecret) {
        return jsonResponse({ error: "TWITCH_CREDENTIALS_NOT_CONFIGURED", message: "服务端尚未配置 Twitch 凭证" }, 503);
      }
      const rawBody = (await request.json().catch(() => null)) as Record<string, unknown> | null;
      if (!rawBody || typeof rawBody !== "object") {
        return jsonResponse({ error: "INVALID_JSON", message: "请求体格式无效" }, 400);
      }

      if (path === "/api/twitch/oauth/exchange") {
        const code = String(rawBody.code ?? "").trim();
        if (!OAUTH_CODE_REGEX.test(code)) {
          return jsonResponse({ error: "INVALID_CODE", message: "授权码格式无效" }, 400);
        }
        const form = new URLSearchParams({
          client_id: clientId,
          client_secret: clientSecret,
          code,
          grant_type: "authorization_code",
          redirect_uri: `${url.origin}/api/twitch/oauth/callback`,
        });
        const tokenResp = await fetchFn(OAUTH_TOKEN_URL, {
          method: "POST",
          headers: { "content-type": "application/x-www-form-urlencoded" },
          body: form.toString(),
        });
        const tokenJson = (await tokenResp.json().catch(() => ({}))) as {
          access_token?: string;
          refresh_token?: string;
          expires_in?: number;
          scope?: string[];
          message?: string;
        };
        if (!tokenResp.ok || !tokenJson.access_token) {
          return jsonResponse(
            { error: "OAUTH_EXCHANGE_FAILED", message: tokenJson.message || `授权码交换失败 (HTTP ${tokenResp.status})` },
            tokenResp.status === 400 ? 400 : 502,
          );
        }
        const me = await helixUserGet<{ data?: Array<Record<string, unknown>> }>(
          env,
          tokenJson.access_token,
          "/users",
          new URLSearchParams(),
          fetchFn,
        );
        const user = me.data?.[0] ?? null;
        return jsonResponse(
          {
            access_token: tokenJson.access_token,
            refresh_token: tokenJson.refresh_token ?? "",
            expires_in: tokenJson.expires_in ?? 14400,
            scope: tokenJson.scope ?? [],
            user,
          },
          200,
          0,
        );
      }

      if (path === "/api/twitch/oauth/refresh") {
        const refreshToken = String(rawBody.refresh_token ?? "").trim();
        if (refreshToken.length < 10 || refreshToken.length > 512) {
          return jsonResponse({ error: "INVALID_REFRESH_TOKEN", message: "无效的续期令牌" }, 400);
        }
        const form = new URLSearchParams({
          client_id: clientId,
          client_secret: clientSecret,
          grant_type: "refresh_token",
          refresh_token: refreshToken,
        });
        const tokenResp = await fetchFn(OAUTH_TOKEN_URL, {
          method: "POST",
          headers: { "content-type": "application/x-www-form-urlencoded" },
          body: form.toString(),
        });
        const tokenJson = (await tokenResp.json().catch(() => ({}))) as {
          access_token?: string;
          refresh_token?: string;
          expires_in?: number;
          scope?: string[];
          message?: string;
        };
        if (!tokenResp.ok || !tokenJson.access_token) {
          return jsonResponse(
            { error: "OAUTH_REFRESH_FAILED", message: tokenJson.message || "Twitch 登录续期失败" },
            tokenResp.status === 400 || tokenResp.status === 401 ? 401 : 502,
          );
        }
        return jsonResponse(
          {
            access_token: tokenJson.access_token,
            refresh_token: tokenJson.refresh_token ?? refreshToken,
            expires_in: tokenJson.expires_in ?? 14400,
            scope: tokenJson.scope ?? [],
          },
          200,
          0,
        );
      }

      if (path === "/api/twitch/oauth/revoke") {
        const token = String(rawBody.token ?? "").trim();
        if (token.length >= 10 && token.length <= 512) {
          const form = new URLSearchParams({ client_id: clientId, token });
          await fetchFn(OAUTH_REVOKE_URL, {
            method: "POST",
            headers: { "content-type": "application/x-www-form-urlencoded" },
            body: form.toString(),
          }).catch(() => null);
        }
        return jsonResponse({ ok: true }, 200, 0);
      }
    } catch (err) {
      if (err instanceof HttpError) {
        return jsonResponse({ error: err.code, message: err.message }, err.status);
      }
      return jsonResponse({ error: "OAUTH_ERROR", message: "Twitch 账号授权服务异常" }, 500);
    }
  }

  // Edge cache check for public GET API endpoints ONLY (never cache user-authenticated `/me/*` routes!)
  const isPrivateUserRoute = path.startsWith("/api/twitch/me/");
  const cacheStorage = !isPrivateUserRoute && typeof caches !== "undefined"
    ? (caches as unknown as { default?: Cache }).default
    : undefined;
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

      case "/api/twitch/me/user": {
        const userToken = extractBearerToken(request);
        const raw = await helixUserGet<{ data?: unknown[] }>(env, userToken, "/users", new URLSearchParams(), fetchFn);
        response = jsonResponse({ data: raw.data ?? [] }, 200, 0);
        break;
      }

      case "/api/twitch/me/followed-channels": {
        const userToken = extractBearerToken(request);
        const userId = (url.searchParams.get("user_id") ?? "").trim();
        if (!NUMERIC_ID_REGEX.test(userId)) {
          return jsonResponse({ error: "INVALID_USER_ID", message: "请提供有效的 user_id 参数" }, 400);
        }
        const q = new URLSearchParams({
          user_id: userId,
          first: String(clampFirst(url.searchParams.get("first"), 100, 100)),
        });
        const after = url.searchParams.get("after")?.trim();
        if (after && CURSOR_REGEX.test(after)) q.set("after", after);
        const raw = await helixUserGet<{ data?: unknown[]; pagination?: { cursor?: string }; total?: number }>(
          env,
          userToken,
          "/channels/followed",
          q,
          fetchFn,
        );
        response = jsonResponse({ data: raw.data ?? [], pagination: raw.pagination ?? {}, total: raw.total ?? 0 }, 200, 0);
        break;
      }

      case "/api/twitch/me/followed-streams": {
        const userToken = extractBearerToken(request);
        const userId = (url.searchParams.get("user_id") ?? "").trim();
        if (!NUMERIC_ID_REGEX.test(userId)) {
          return jsonResponse({ error: "INVALID_USER_ID", message: "请提供有效的 user_id 参数" }, 400);
        }
        const q = new URLSearchParams({
          user_id: userId,
          first: String(clampFirst(url.searchParams.get("first"), 100, 100)),
        });
        const after = url.searchParams.get("after")?.trim();
        if (after && CURSOR_REGEX.test(after)) q.set("after", after);
        const raw = await helixUserGet<{ data?: Array<Record<string, unknown>>; pagination?: { cursor?: string } }>(
          env,
          userToken,
          "/streams/followed",
          q,
          fetchFn,
        );
        const enriched = await attachUserAvatars(env, raw.data ?? [], fetchFn);
        response = jsonResponse({ data: enriched, pagination: raw.pagination ?? {} }, 200, 0);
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
