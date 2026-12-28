export interface FaqItem {
  id: string
  question: string
  answer: string
}

export const faqItems: FaqItem[] = [
  {
    id: 'what-is',
    question: 'MikuMiku 是什么？',
    answer:
      'MikuMiku 是一款用 Kotlin 与 Jetpack Compose 开发的 Android 原生开源应用，以音乐为核心入口，同时整合小电视视频、直播、图文资讯、小说与电子书、内置浏览器、常恒学习生活工具，并规划了 AI Agent 能力。项目代码采用 MIT 许可证。',
  },
  {
    id: 'free',
    question: '软件是否免费？',
    answer:
      '应用本身免费且开源，不收取软件授权费用。但第三方平台的内容与服务可能受会员权限、版权、地区限制或接口规则影响；AI 功能需要你自行配置服务商，相关调用费用由服务商收取。MikuMiku 不会绕过任何平台的付费或会员限制。',
  },
  {
    id: 'bili-login',
    question: '是否必须登录 B 站？',
    answer:
      '不必须。未登录也可以使用基础音乐搜索与播放、图文浏览、评论查看和游客推荐等能力。登录后可以同步收藏夹、使用更高音质权限等；登录凭证仅保存在本机应用私有目录。',
  },
  {
    id: 'bili-app',
    question: '是否必须安装 B 站客户端？',
    answer:
      '不必须。MikuMiku 直接与公开接口交互，不需要安装哔哩哔哩客户端，也不需要依赖其后台进程。',
  },
  {
    id: 'ai-key',
    question: '是否必须配置 AI API Key？',
    answer:
      '不必须。游客听歌、歌单匹配、视频、直播、阅读、浏览器与常恒等基础功能不依赖 AI Key。AI 音乐推荐、AI 识歌、歌单智能匹配、阅读助手与 Agent 对话需要你在应用内配置支持的服务商 API Key，密钥只保存在本机。',
  },
  {
    id: 'import-netease',
    question: '如何导入网易云音乐歌单？',
    answer:
      '在歌单导入入口粘贴公开歌单链接、短链或歌单 ID，应用会读取曲目并按批次匹配 B 站音源，每批最多 300 首。遇到同名歌曲可以精确锁源，减少错配。请确保歌单为公开状态，导入结果会保存到本机自建歌单。',
  },
  {
    id: 'import-qq-kugou',
    question: '如何导入 QQ 音乐和酷狗歌单？',
    answer:
      '同一入口支持 QQ 音乐与酷狗音乐的链接、短链、歌单 ID 或酷狗码；QQ 音乐还支持通过 QQ / 微信扫码授权后选择多个歌单同步到本机自建歌单。这里的「同步」是从外部平台拉取并匹配到 MikuMiku，不是实时双向同步，也不会回写外部平台；部分歌单可能需要相应账号权限。',
  },
  {
    id: 'heartbeat',
    question: '如何开启心动模式？',
    answer:
      '先收藏一些红心歌曲，再在音乐首页进入「心动模式」。它会分析红心歌单的风格、歌手与语言偏好，寻找相似歌曲并尽量排除已经收藏的曲目和换 UP 搬运版本。收藏越丰富，偏好画像越准确；AI 参与的部分需要配置 API Key，未配置时仍可基于本地画像与公开检索工作。',
  },
  {
    id: 'cannot-play',
    question: '为什么部分音乐无法播放？',
    answer:
      '常见原因包括音源下架、版权或地区限制、账号权限不足、登录状态失效、网络波动以及平台接口变更。Hi-Res 与杜比音轨需要原始音源支持及相应账号权限，默认优先选择 192K，实际音质以音源和账号权限为准。',
  },
  {
    id: 'landscape-player',
    question: '如何使用横屏播放器？',
    answer:
      '在播放页旋转手机或点击横屏入口即可切换。纯白卡片、经典黑胶、纯白黑胶三套样式都支持横竖屏；如果屏幕没有旋转，请检查系统的自动旋转或应用内横屏设置。',
  },
  {
    id: 'novel-ebook',
    question: '如何使用小说与电子书功能？',
    answer:
      '在阅读入口进入小说与电子书库：小说支持自定义书源、多来源搜索、书架、目录与更新检查；电子书支持导入本地 TXT、EPUB、PDF，也支持 OPDS 目录。阅读器提供字号、行距、背景、TTS 朗读与进度记忆。在线书源与 OPDS 的可用性取决于来源本身，AI 伴读只会在你同意后发送已读章节片段。',
  },
  {
    id: 'kazumi',
    question: '如何使用 Kazumi 追番？',
    answer:
      'MikuMiku 与 Predidit 开发的独立开源追番应用 Kazumi 联动，而不是内置自研追番功能。完整版随包附带未经修改的官方原版 Kazumi 2.5.0 安装包，首次使用会引导校验并安装；轻量版可前往 Kazumi 官方 Releases 单独安装。Kazumi 独立运行、独立更新，数据与 MikuMiku 隔离。',
  },
  {
    id: 'twitch',
    question: '如何使用 Twitch 直播？',
    answer:
      '在直播页面顶部切换到 Twitch 即可。v1.4.0 内置免登录、免配置的聚合服务，可浏览分类、筛选语言、查看匿名只读聊天并保存本地关注与观看历史。实际可用性受网络环境与 Twitch 服务影响；MikuMiku 与 Twitch 不存在官方合作或背书关系。',
  },
  {
    id: 'update',
    question: '如何更新软件？',
    answer:
      '可以在应用内「检测更新」中检查新版本，更新包会经过 SHA-256 与签名校验；也可以在本站下载最新版 APK 覆盖安装。完整版与轻量版使用同一包名与签名，可直接切换，但完整版额外附带 Kazumi 安装包。请勿使用第三方修改版覆盖安装。',
  },
  {
    id: 'agent',
    question: 'Agent 是否需要额外安装？',
    answer:
      'Agent 智能助手采用可选独立运行环境设计，主应用之外需要单独安装同签名的 MikuMiku Agent Runtime APK，可独立更新与卸载。目前公开 GitHub Releases 尚未上架 Runtime 安装包，官网只提供功能预览与交互演示，不提供下载。模型推理依赖你自行配置的云端 API。',
  },
  {
    id: 'permissions',
    question: '软件需要哪些权限？',
    answer:
      '基础功能使用网络、网络状态、媒体播放前台服务与通知权限；识歌可能使用麦克风，常恒读取日历需要日历权限，应用内更新或安装扩展需要「安装未知应用」权限；Agent 预览中的屏幕识别与辅助操作需要无障碍与录屏授权，且可随时关闭。所有敏感权限均按需申请，你可以拒绝并继续使用不依赖该权限的功能。',
  },
  {
    id: 'feedback',
    question: '如何反馈问题？',
    answer:
      '请前往 GitHub 仓库的 Issues 页面提交问题，尽量附上应用版本、手机型号与系统版本、复现步骤和已脱敏的日志。请勿上传 B 站 Cookie、AI API Key、账号二维码或任何签名密钥。',
  },
  {
    id: 'contribute',
    question: '如何参与开源项目？',
    answer:
      '欢迎阅读 README、LICENSE 与第三方声明后参与贡献。本地构建需要 JDK 21、Android SDK Platform 36 与仓库自带的 Gradle Wrapper 9.1.0。你可以提交 Issue、改进文档、修复问题或发起 Pull Request；新增依赖时请确认许可证兼容。',
  },
]
