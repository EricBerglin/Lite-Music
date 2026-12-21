import { beforeEach, describe, expect, it } from "vitest";
import { Env, handleRequest, resetInternalStateForTest } from "../src/index";

const TEST_ENV: Env = {
  TWITCH_CLIENT_ID: "test_client_id_123",
  TWITCH_CLIENT_SECRET: "super_secret_never_leak",
  RATE_LIMIT_PER_MIN: "60",
};

describe("MikuMiku Twitch Cloudflare Worker", () => {
  beforeEach(() => {
    resetInternalStateForTest();
  });

  it("fetches and caches App Access Token, enriches streams with avatars, and NEVER leaks secret or token", async () => {
    let tokenCalls = 0;
    const mockFetch: typeof fetch = async (input) => {
      const url = typeof input === "string" ? input : input instanceof URL ? input.toString() : input.url;
      if (url.startsWith("https://id.twitch.tv/oauth2/token")) {
        tokenCalls++;
        return new Response(JSON.stringify({ access_token: "app_token_xyz", expires_in: 3600 }), { status: 200 });
      }
      if (url.startsWith("https://api.twitch.tv/helix/streams")) {
        return new Response(
          JSON.stringify({
            data: [
              {
                id: "999",
                user_id: "42",
                user_login: "shroud",
                user_name: "shroud",
                game_id: "516575",
                game_name: "VALORANT",
                title: "Ranked grind",
                viewer_count: 15200,
                language: "en",
                thumbnail_url: "https://static-cdn.jtvnw.net/previews-ttv/live_user_shroud-{width}x{height}.jpg",
              },
            ],
            pagination: { cursor: "eyJiIjpudWxsfQ" },
          }),
          { status: 200 },
        );
      }
      if (url.startsWith("https://api.twitch.tv/helix/users")) {
        return new Response(
          JSON.stringify({
            data: [{ id: "42", profile_image_url: "https://static-cdn.jtvnw.net/avatar.png", description: "FPS player" }],
          }),
          { status: 200 },
        );
      }
      return new Response("not found", { status: 404 });
    };

    const r1 = await handleRequest(new Request("https://twitch-api.example.workers.dev/api/twitch/streams?language=en&first=10"), TEST_ENV, mockFetch);
    expect(r1.status).toBe(200);
    const bodyText = await r1.text();
    expect(bodyText).not.toContain("super_secret_never_leak");
    expect(bodyText).not.toContain("app_token_xyz");
    const json = JSON.parse(bodyText);
    expect(json.data).toHaveLength(1);
    expect(json.data[0].profile_image_url).toBe("https://static-cdn.jtvnw.net/avatar.png");

    // Second request reuses cached token
    const r2 = await handleRequest(new Request("https://twitch-api.example.workers.dev/api/twitch/streams?first=10"), TEST_ENV, mockFetch);
    expect(r2.status).toBe(200);
    expect(tokenCalls).toBe(1);
  });

  it("renders official HTTPS /player embed with validated channel & parent, and rejects invalid channels", async () => {
    const ok = await handleRequest(new Request("https://my-worker.workers.dev/player?channel=Monstercat"), TEST_ENV);
    expect(ok.status).toBe(200);
    const html = await ok.text();
    expect(html).toContain("https://player.twitch.tv/js/embed/v1.js");
    expect(html).toContain('"monstercat"');
    expect(html).toContain('"my-worker.workers.dev"');

    const bad = await handleRequest(new Request("https://my-worker.workers.dev/player?channel=<script>alert(1)</script>"), TEST_ENV);
    expect(bad.status).toBe(400);
  });

  it("rejects arbitrary non-allowlisted paths and missing credentials cleanly", async () => {
    const unknown = await handleRequest(new Request("https://my-worker.workers.dev/proxy?url=https://evil.com"), TEST_ENV);
    expect(unknown.status).toBe(404);

    const noCreds = await handleRequest(new Request("https://my-worker.workers.dev/api/twitch/streams"), {});
    expect(noCreds.status).toBe(503);
  });

  it("batches channel live status checks accurately", async () => {
    const mockFetch: typeof fetch = async (input) => {
      const url = typeof input === "string" ? input : input instanceof URL ? input.toString() : input.url;
      if (url.startsWith("https://id.twitch.tv/oauth2/token")) {
        return new Response(JSON.stringify({ access_token: "tok", expires_in: 3600 }), { status: 200 });
      }
      if (url.startsWith("https://api.twitch.tv/helix/streams")) {
        return new Response(
          JSON.stringify({
            data: [{ user_id: "1", user_login: "liveguy", title: "Live now", game_name: "Just Chatting", viewer_count: 888, language: "zh" }],
          }),
          { status: 200 },
        );
      }
      return new Response("{}", { status: 200 });
    };

    const res = await handleRequest(
      new Request("https://my-worker.workers.dev/api/twitch/status?user_login=liveguy&user_login=offlineguy"),
      TEST_ENV,
      mockFetch,
    );
    expect(res.status).toBe(200);
    const parsed = (await res.json()) as { data: Array<{ user_login: string; is_live: boolean; viewer_count: number }> };
    expect(parsed.data).toEqual([
      expect.objectContaining({ user_login: "liveguy", is_live: true, viewer_count: 888 }),
      expect.objectContaining({ user_login: "offlineguy", is_live: false, viewer_count: 0 }),
    ]);
  });
});
