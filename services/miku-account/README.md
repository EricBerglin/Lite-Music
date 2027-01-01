# MikuMiku 账号测试服务

目标为上海 mikumiku-test。此目录不包含生产凭据。当前仅本地验证，不要直接用于生产。

## 本地验证

Node 24，运行 npm ci 和 npm test。测试以随机端口监听回环地址，注入两个虚拟身份，用 PGlite 的临时 PostgreSQL 库和受限角色运行 role.sql。测试不读写云端数据，不发邮件。单连接串行测试不能证明多实例争用行为。Android 测试使用模拟 HTTP 响应和内存凭证存储。

## 待审批的环境改动

1. 确认微型实例能从 Node HTTP 云函数经可信网络和证书校验连接 PostgreSQL、创建受限角色并允许事务级 advisory lock。先用受限连接执行 SELECT current_user、BEGIN 和 ROLLBACK。若不支持，不使用管理员凭据替代，不开放客户端权限，继续本地验证。可再评估同地域内网云托管及受限数据库 RPC，先核实当前套餐支持情况。
2. 仅在测试环境建立无继承、非表所有者、无 BYPASSRLS 和管理权限的登录角色 miku_api。确认无其他宽松策略后，由有权管理员审核并应用 role.sql。无表结构变更。角色仅供此服务使用，用户身份由服务验证，事务本地设置仅约束查询归属，不能将此角色给客户端。回退先停路由和服务，再执行 rollback.sql，核查角色其他依赖后停用独立角色。保留业务数据。
3. 新建一个 Node.js HTTP 云函数 miku-account（Node 22 或 24，需支持 fetch），只打包 index.js、package.json、package-lock.json 和 npm ci --omit=dev 生成的生产依赖。启动命令 node index.js，监听 PORT 或 9000。配置服务端 PGHOST、PGPORT、PGDATABASE、PGUSER=miku_api，密码从受保护的服务端配置注入 PGPASSWORD。必要时配置受信 CA。禁止记录 Authorization、请求体和凭据。评估连接上限，每实例池上限 3。
4. 仅绑定 GET /v1/me、GET /v1/favorites、PUT /v1/favorites、DELETE /v1/favorites，保持路径和 Authorization。启用兼容 CloudBase 用户凭证的网关鉴权，确认不会干扰现有默认路由。每次请求调用官方 GET /auth/v1/user/me，要求非空邮箱和 sub。业务身份键为 cloudbase、环境 ID、sub。禁止缓存私有响应。若网关改写令牌或不支持 DELETE JSON 体，先解决再联调。添加网关限流，应用每实例 600 次/分钟仅作兜底。发码走 CloudBase，单独核对服务端发码限制、反滥用和额度。
5. Android 构建用 -PmikuAccountUrl=https://实际测试主机（可含路由前缀，不含 /v1 或末尾斜杠）。不填时只可测试认证。测试入口在设置的 MikuMiku 分组。未集成密码登录、找回、自动同步等。单账号最多 500 条，列表展示媒体标识，删除直接生效，暂不做跨设备增量同步。
6. 用两个受控邮箱测试验证码注册、登录、验证码过期、未注册登录不创建用户。A 添加同一 BV 号两次，重启后仅有一条。B 查不到 A 的记录，B 添加再删除相同 BV 号后 A 仍可见。匿名和过期凭证应被拒绝，伪造 user_id 应报错。复核同身份并发首次访问仅一条映射且无孤立用户。验证刷新轮换、单设备限制、断网恢复、退出后本地清理。已签发访问令牌到期前仍可能有效。正式使用前另做备份恢复和隐私验收。

[身份接口](https://docs.cloudbase.net/http-api/auth/user-me) · [数据库连接](https://docs.cloudbase.net/database/postgresql/connecting-to-postgresql)
