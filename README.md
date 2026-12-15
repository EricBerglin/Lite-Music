# Lite Music

一个用 Kotlin 和 Jetpack Compose 编写的 Android 音乐播放器。搜索 B 站音频，听歌时读评论、看双语歌词，或把不同平台的歌单整理到一起。

[下载最新版](https://github.com/EricBerglin/Lite-Music/releases/latest) · [构建与签名](#本地构建) · [MIT 许可证](LICENSE)

> **使用声明**
>
> 本项目供个人学习 Jetpack Compose、Media3 音视频架构与 AI 应用开发、技术交流使用。仓库和安装包不存储、不分发、不提供任何受版权保护的音视频资源。在线内容由客户端运行时从各平台公开接口实时请求，部分功能需要账号授权。缓存和主动下载的文件保存在用户设备上。
>
> 请遵守各平台用户协议、版权规定和当地法律法规。禁止利用本项目绕过付费会员限制、恶意高频爬取或未经授权商业使用第三方内容。项目代码采用 MIT 许可，第三方内容、服务和商标需分别取得相应授权。
>
> Lite Music 是独立项目。Bilibili、网易云音乐、QQ 音乐、酷狗音乐、DeepSeek、通义千问、智谱、Kimi、MiniMax、硅基流动、OpenAI 等名称与商标归各自权利人所有。

## 下载安装

1. 确认设备运行 Android 8.0 或以上版本，且支持 **64 位 ARM（arm64-v8a）**。
2. 打开 [Releases](https://github.com/EricBerglin/Lite-Music/releases)，在最新版的 Assets 中下载以 `.apk` 结尾的文件。同名 `.sha256` 文件用于校验下载内容。
3. 在手机上打开 APK，按系统提示安装。正式版包名为 `com.bilipure.music`，与 `.debug` 测试版分开安装、分别保存数据。

## 可以做什么

- **游客听歌**　无需登录 B 站、安装 B 站客户端或配置 AI 密钥，即可搜索歌曲和图文、播放音频、看评论并使用游客随机推荐。默认优先选择 192K，实际音质取决于音源和账号权限。
- **找回歌单**　支持网易云音乐、QQ 音乐和酷狗音乐的歌单导入，按批次匹配 B 站音源，每批最多 300 首。遇到同名曲目可精确锁源。AI 也可根据歌词识歌，或通过红心歌单的心动模式推荐歌曲。
- **播放与歌词**　纯白卡片、经典黑胶和纯白黑胶均支持横竖屏。支持双语滚动歌词、均衡器、睡眠定时、音量与进度触感反馈，以及息屏播放和断流恢复。Hi-Res 与杜比音轨需要对应音源和权限。
- **缓存与下载**　可调整后台缓存上限，按时间浏览缓存并逐首删除。独立下载可选 M4A、FLAC、WAV 或 AAC，保存到 `Music/LiteMusic/`。转换封装或编码无法提升源音质。
- **图文阅读**　从首页右滑进入「帖子专栏」（B 站专栏与空间动态），支持独立帖子搜索页（含独立搜索历史与热门话题直达）、头像框与认证角标、小黑盒风格排版、横滑切换正文与评论、多图放大、表情与点赞动画。冷启动时会在后台预取最多 90 篇内容，遇到访问限制会暂停请求。
- **小电视视频空间**　在纯白卡片首页继续下拉进入二楼「小电视」视频空间（主页、二次元、学习、初音未来四分区）。内置原生 Media3 DASH 视频播放页，支持清晰度/倍速切换、5 档画面比例调节（适应 / 铺满 / 拉伸 / 16:9 / 4:3）、一键转「仅听音频」，以及实时 B 站弹幕渲染与弹幕调节面板（开关、显示区域、字体大小、不透明度、滚动速度）。

## 界面预览

| 首页与推荐 | 横屏播放与歌词 | 歌单匹配 | 图文阅读 |
| --- | --- | --- | --- |
| 待补充 | 待补充 | 待补充 | 待补充 |

补图时，请先遮盖账号、头像、二维码和密钥，再将有权公开的图片放入 `docs/screenshots/`。把对应单元格替换为类似 `![首页](docs/screenshots/home.webp)` 的相对链接即可。

## 配置 AI

在「我的」中打开 AI 配置，选择服务商并填写自己的 API Key。DeepSeek 官方接口可选 `deepseek-flash` 或 `deepseek-v4-pro`。也可以选择通义千问、智谱 GLM、Kimi、MiniMax、硅基流动、OpenAI，或填写兼容 OpenAI 的服务地址及模型名。

调用 AI 功能时，相关歌名、歌词或偏好信息可能发送给所选服务商。请核对服务地址、隐私政策和计费规则。密钥只在客户端配置，请勿随日志、截图或代码提交。

## 本地构建

使用 JDK 21、Android SDK Platform 36、Build Tools 36.0.0 和仓库内的 Gradle Wrapper 9.1.0。设置 `JAVA_HOME`、`ANDROID_HOME`，也可用本地 `local.properties` 指定 SDK 路径。最低 API 26，编译和目标 API 36。

在 Windows PowerShell 中，从项目根目录选择对应命令执行。Linux 和 macOS 将 `.\gradlew.bat` 换为 `./gradlew`。

| 用途 | 命令 | 输出 |
| --- | --- | --- |
| 调试 | `.\gradlew.bat assembleDebug --no-daemon` | `app/build/outputs/apk/debug/` |
| 本地精简版 | `.\gradlew.bat assembleOptimized --no-daemon` | `app/build/outputs/apk/optimized/` |
| 正式版 | `.\gradlew.bat assembleRelease --no-daemon` | `app/build/outputs/apk/release/` |

debug 和 optimized 使用 `.debug` 包名及本机调试签名。optimized 与 release 均开启 R8 和资源缩减。release 在本地缺省使用调试签名，安装这种本地包后无法直接覆盖安装官方签名版。使用自己的正式签名时，同时设置 `KEYSTORE_PATH`、`KEYSTORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD`。其中路径指向工程目录外的签名文件。

### 发布维护

在仓库 **Settings → Secrets and variables → Actions** 中添加四个 Repository secrets。将密钥库文件的 Base64 文本填入 `KEYSTORE_BASE64`，再填写 `KEYSTORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD`。Base64 文本和原文件均需保密。请离线备份密钥库，在密码管理器中单独保存口令和别名。GitHub Secrets 无法导出作为备份。

每次发版先提高 `versionCode`、更新 `versionName`，再推送对应的 `v<versionName>` 标签，或从 main 手动运行 Android release。工作流验证签名证书后上传 APK 和 SHA-256 校验文件。已有版本不会自动覆盖。独立发行的派生项目需配置自己的签名、工作流证书指纹和下载链接。

## 技术栈与许可

Kotlin、Jetpack Compose Material 3、Media3 ExoPlayer、OkHttp、SQLite、Kotlinx Serialization、Coil。

项目原创代码使用 [MIT](LICENSE)。内置 Plus Jakarta Sans ExtraBold 字体使用 [SIL Open Font License 1.1](app/src/main/assets/licenses/PlusJakartaSans-OFL.txt)。Gradle Wrapper 和其他第三方组件分别遵循各自许可证。
