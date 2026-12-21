# MikuMiku Twitch Worker（游客免登录聚合服务端 + 官方播放器承载页）

本服务运行在 Cloudflare Workers 免费额度上，用于为 MikuMiku Android 客户端提供：
1. **Twitch 官方 Helix API 应用级授权代理**（使用 `client_credentials` App Access Token，前端用户无需登录 Twitch、无需配置 API Key）
2. **Twitch 官方嵌入式播放器 HTTPS 承载页**（`/player?channel=<主播名>`，自动填写合规 `parent` 域名）

## 安全边界
- `TWITCH_CLIENT_ID` 与 `TWITCH_CLIENT_SECRET` 仅保存在 Cloudflare Workers Secrets 中，绝不提交到 GitHub，也绝不下发给客户端。
- 仅开放 7 个固定白名单 Helix 查询接口，不提供任意 URL 转发代理，不转发视频流，不存储用户隐私。

## 一、申请 Twitch 开发者应用凭证
1. 使用你的 Twitch 账号登录 [Twitch Developer Console](https://dev.twitch.tv/console/apps)。
2. 点击 **Register Your Application**：
   - **Name**：如 `MikuMiku Live Client`
   - **OAuth Redirect URLs**：`https://localhost`（应用级授权不需要用户 OAuth 回调，占位即可）
   - **Category**：`Application Integration`
3. 创建后点击 **Manage**，复制 **Client ID**，并点击 **New Secret** 生成 **Client Secret**（妥善保存）。

## 二、部署到 Cloudflare Workers
1. 注册/登录 [Cloudflare Dashboard](https://dash.cloudflare.com/)（免费套餐每天 10 万次请求，足够个人与轻量使用）。
2. 在本目录安装依赖并登录 Wrangler：
   ```bash
   cd services/twitch-worker
   npm install
   npx wrangler login
   ```
3. 写入加密 Secrets（不会出现在仓库文件中）：
   ```bash
   npx wrangler secret put TWITCH_CLIENT_ID
   npx wrangler secret put TWITCH_CLIENT_SECRET
   ```
4. 部署上线：
   ```bash
   npm run deploy
   ```
5. 部署成功后会获得一个 HTTPS 域名，例如：
   `https://mikumiku-twitch-worker.<你的子域>.workers.dev`
6. 验证健康接口：
   打开 `https://mikumiku-twitch-worker.<你的子域>.workers.dev/api/twitch/health`，确认返回 `"credentialsConfigured": true`。

## 三、在 MikuMiku 客户端中使用
MikuMiku Android 客户端已内置默认官方服务地址 `https://mikumiku-twitch-worker.mikumiku-live.workers.dev`，新安装用户无需任何配置即可直接浏览公开 Twitch 直播。

如需切换到你自行部署的 Worker，可在 App 中进入 **直播专区 → Twitch → 右上角高级设置图标**，填写自定义 HTTPS 域名并保存；清空或点击「恢复默认」可随时切回默认官方服务。

## 开放接口一览
- `GET /api/twitch/health` — 服务与凭证配置状态检查
- `GET /api/twitch/streams` — 公开直播列表（支持 `game_id`, `language`, `first`, `after`, `user_login`）
- `GET /api/twitch/games` — 热门游戏与分类列表
- `GET /api/twitch/search/channels` — 搜索主播与直播间
- `GET /api/twitch/search/categories` — 搜索游戏分类
- `GET /api/twitch/users` — 批量获取主播公开资料
- `GET /api/twitch/channels` — 批量获取频道公开信息
- `GET /api/twitch/status` — 批量查询主播开播状态（供本地关注列表使用）
- `GET /player?channel=<login>` — Twitch 官方 Interactive Embed HTTPS 播放页
