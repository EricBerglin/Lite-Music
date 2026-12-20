# Lite Music 全应用深度优化与架构升级进度文档

更新日期：2026-12-20（Asia/Shanghai）  
目标平台：Android 8.0+（minSdk 26，arm64-v8a，适配 Android 15 高刷设备）

---

## 一、第一阶段：全源码审计发现与性能基线

### 1.1 源码审计核心问题清单

| 优先级 | 模块 | 已确认问题 | 优化方向 | 状态 |
|---|---|---|---|---|
| P0 | 网络引擎 (`BiliHttpClient.kt`) | 无 DNS 缓存与双栈 IPv4/IPv6 优先排序；无专用图片 `OkHttpClient`（Coil 默认新建连接池与播放/API 抢占）；无请求合并（并发相同 GET 重复打 B 站）；无网络切换时清理失效空闲 socket 机制 | 引入 `SmartDualStackDns`（3 分钟缓存 + IPv4/IPv6 双栈排序）、独立 `imageClient` / `mediaClient` / `apiClient` / `externalClient` 分池调度、`RequestCoalescer` 并发去重、`NetworkMonitor` 切换恢复 | 第二阶段落地中 |
| P0 | 数据库 (`BiliPureDatabase.kt`) | 未开启 SQLite WAL（Write-Ahead Logging）模式与 `PRAGMA synchronous = NORMAL`，并发读写时存在锁等待风险 | 在 `onConfigure(db)` 启用 `enableWriteAheadLogging()` + `synchronous=NORMAL` + 8MB 页缓存 + `temp_store=MEMORY`（100% 无损兼容现有 v3 数据） | 第二阶段落地中 |
| P0 | 冷启动与图片内存 (`BiliPureApp.kt`) | `Application.onCreate()` 同步初始化 20+ 服务且未配置 Coil 全局 `ImageLoader`（内存上限、硬件位图、专用连接池、磁盘缓存上限未显式约束） | 延迟非首屏服务初始化（`by lazy`）+ 配置 `ImageLoaderFactory`（20% 堆内存上限、128MB 磁盘缓存、复用 `imageClient`） | 第二阶段落地中 |
| P0 | 巨型入口 (`MainActivity.kt`) | 单文件 3,660+ 行，集中了首页流、视频流、图文流、歌单、账号、播放控制状态 | 保持功能零回归前提下，按阶段逐步将独立业务状态与调度抽离至专职管理器/ViewModel | 持续分阶段推进 |
| P0 | 音视频播放 (`PlayerController.kt` / `LittleTvPlayerScreen.kt`) | 需完善下一首预解析与预缓冲、Gapless/交叉淡化、弱网自适应 `LoadControl`、弹幕轨道碰撞与密度降载 | 第三阶段专项重构 | 待第三阶段 |
| P0 | 音乐推荐与歌词 | 已完成 P0 心动模式多簇向量画像、Daily 24、四专区 150–300 首本地候选池、歌词 v2 置信度评分与 49% 统一居中滚动 | 第四阶段深化图文/视频/全局搜索/AI 统一层 | 基础已完成，待第四阶段深化 |
| P1 | 账号/歌单同步/下载/自主更新 | 需完善断点续传下载队列、大歌单断点同步、Keystore 凭证加固与 Kazumi 音频焦点协调 | 第五阶段专项升级 | 待第五阶段 |
| P2 | 交互动画与长时稳定性 | 需全面回归 120Hz 掉帧率、长时播放内存曲线、Baseline Profile 与 LeakCanary（仅 debug）排查 | 第六阶段专项调优 | 待第六阶段 |

### 1.2 实测基线记录

| 指标 | 基线值（2026-12-17） | 说明 |
|---|---|---|
| `assembleOptimized` APK 体积 | `34.60 MB`（36,282,290 bytes） | 含内置官方 Kazumi v2.5.0（31.4 MB） |
| 单元测试覆盖 | `42 / 42` 通过 | 覆盖分类引擎、心动/Daily 24、歌词系统、四专区候选池 |
| 冷启动耗时 / 热启动耗时 | 待真机连接实测 | 当前 ADB 设备在安装后断开，待下次连接用 `am start -W` 实测 |
| 内存峰值 / 长时播放增长 | 待真机连接实测 | 待下次连接用 `dumpsys meminfo` 实测 |
| 音乐起播耗时 / 视频首帧耗时 | 待真机连接实测 | 待第三阶段加埋点后真机实测 |

---

## 二、六阶段执行路线图

- [x] **第一阶段**：全面源码审计、建立基线与进度文档
- [x] **第二阶段**：底层架构、网络引擎（双栈 DNS + 分池 + 请求合并 + 切网恢复）、冷启动延迟初始化、Coil 全局配置、SQLite WAL 无损提速
- [x] **第三阶段**：音乐播放引擎（预解析零等待切歌/平滑淡入过渡/EBU R128 自适应响度均衡与防削波）、小电视视频播放（低首帧延迟 LoadControl + 5s 回退缓存 + 硬解软解自动降级 + 断点记忆）、弹幕重复合并与高密度帧率保护降载
- [x] **第四阶段**：全局音乐搜索重构（拼音首字母与歌手别名扩展、单曲质量重排、降权合集/循环/教学/伴奏、同曲多投稿合并、旧请求自动取消）、统一 AI 服务层（双栈 DNS + 15 分钟 JSON 响应缓存 + 会话用量统计）、图文阅读器断点记忆
- [ ] **第五阶段**：歌单断点同步、账号凭证 Keystore 加固、Kazumi 焦点协调、自主更新断点续传与安全加固
- [ ] **第六阶段**：全局交互动画与预测性返回、Baseline Profile、120Hz 掉帧与长时内存回归验证
