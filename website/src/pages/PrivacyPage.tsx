import { Link } from 'react-router-dom'
import {
  Bot,
  Cookie,
  Database,
  Download,
  ExternalLink,
  FileText,
  Globe2,
  KeyRound,
  Lock,
  Puzzle,
  Scale,
  ShieldCheck,
  Trash2,
  UserCheck,
} from 'lucide-react'
import { usePageMeta } from '../hooks/usePageMeta'
import { site } from '../config'
import { EXTERNAL_LINK_PROPS } from '../utils/url'

const SECTIONS = [
  { id: 'overview', label: '01 · 概述' },
  { id: 'local-data', label: '02 · 应用内保存的数据' },
  { id: 'ai', label: '03 · AI 功能与数据流' },
  { id: 'third-party', label: '04 · 第三方平台与内容' },
  { id: 'permissions', label: '05 · 权限使用' },
  { id: 'extensions', label: '06 · 可选扩展组件' },
  { id: 'download', label: '07 · 下载与更新安全' },
  { id: 'website', label: '08 · 官网隐私' },
  { id: 'rights', label: '09 · 数据删除与权利' },
  { id: 'statement', label: '10 · 声明与更新' },
]

export default function PrivacyPage() {
  usePageMeta({
    title: '隐私与安全 - MikuMiku',
    description: 'MikuMiku 隐私与安全说明：本地优先的数据保存方式、AI 数据流、第三方平台边界、权限使用、可选扩展组件、下载校验与官网隐私。',
    path: '/privacy',
  })

  return (
    <div className="legal-page">
      <header className="page-hero">
        <div className="page-hero__glow" aria-hidden="true" />
        <div className="container page-hero__inner">
          <div className="kicker">
            <span className="kicker__index">PRIVACY</span>
            <span className="kicker__line" aria-hidden="true" />
            <span className="kicker__label">隐私与安全</span>
          </div>
          <h1>
            你的数据，<span className="text-accent">首先属于你</span>。
          </h1>
          <p>
            这份说明基于 MikuMiku v1.4.0 的实际实现整理，解释应用会处理哪些数据、数据流向哪里，以及官网本身如何做到不追踪。
          </p>
          <div className="page-hero__meta">
            <span>
              <ShieldCheck size={14} aria-hidden="true" />
              最后更新：2026 年 12 月 22 日
            </span>
            <span>
              <Lock size={14} aria-hidden="true" />
              适用版本：v1.4.0
            </span>
            <span>
              <FileText size={14} aria-hidden="true" />
              纯静态官网 · 无账号系统
            </span>
          </div>
        </div>
      </header>

      <div className="container legal-layout">
        <aside className="legal-toc" aria-label="本页目录">
          <span>本页目录</span>
          <nav>
            {SECTIONS.map((s) => (
              <a key={s.id} href={`#${s.id}`}>
                {s.label}
              </a>
            ))}
          </nav>
          <div className="legal-toc__note">
            <ShieldCheck size={14} aria-hidden="true" />
            <p>本页不使用任何追踪脚本；目录跳转仅发生在当前页面内。</p>
          </div>
        </aside>

        <div className="legal-content">
          <section id="overview" className="legal-section">
            <div className="legal-section__head">
              <span className="legal-section__icon">
                <ShieldCheck size={18} />
              </span>
              <h2>01 · 概述</h2>
            </div>
            <p>
              MikuMiku 是一款独立开发的第三方开源 Android 应用。我们采用「本地优先」的设计：播放历史、歌单、缓存、登录凭证与 AI 配置默认保存在你的设备上，而不是上传到 MikuMiku 的服务器。项目本身不运营用于收集用户数据的云端账号系统或中转服务。
            </p>
            <div className="legal-callout">
              <Lock size={17} aria-hidden="true" />
              <p>
                <strong>一句话总结：</strong>
                不登录也能使用基础功能；需要联网的功能直接访问对应平台或你配置的服务商；MikuMiku 不搭建中间服务器来汇总你的个人数据。
              </p>
            </div>
          </section>

          <section id="local-data" className="legal-section">
            <div className="legal-section__head">
              <span className="legal-section__icon">
                <Database size={18} />
              </span>
              <h2>02 · 应用内保存的数据</h2>
            </div>
            <p>以下数据保存在应用私有目录（如 SQLite 数据库、SharedPreferences 与内部缓存目录）中，其他普通应用无法直接读取：</p>
            <ul className="legal-list">
              <li>
                <strong>音乐数据：</strong>播放历史、红心收藏、自建歌单、导入的外部歌单匹配结果、听歌自动缓存与主动下载的文件。
              </li>
              <li>
                <strong>账号凭证：</strong>如果你选择扫码登录 B 站或授权 QQ 音乐 / 酷狗音乐，相关 Cookie 或授权令牌保存在本机应用私有存储，用于维持登录与同步收藏。
              </li>
              <li>
                <strong>AI 配置：</strong>你在应用内填写的 API Key、服务地址与模型名称只保存在本机，不会随日志、截图或代码提交。
              </li>
              <li>
                <strong>阅读与浏览器数据：</strong>书架、阅读进度、书源配置、书签、历史记录、下载记录与阅读模式离线文章。
              </li>
              <li>
                <strong>常恒数据：</strong>专注记录、待办与计划、笔记与手写草图、饮水与运动记录、系统日历授权信息。
              </li>
              <li>
                <strong>Agent 数据：</strong>会话历史、授权工作目录 URI、权限设置与任务记录（仅在你使用 Agent 功能时产生）。
              </li>
            </ul>
            <p>
              你可以在应用内「设置 → 数据管理」中按类别清理缓存、历史与本地数据，或退出登录。卸载应用会移除应用私有目录中的数据；已经导出到公共目录的文件（例如 <code>Music/LiteMusic/</code> 中的下载音乐）不会被自动删除，需要你手动管理。
            </p>
          </section>

          <section id="ai" className="legal-section">
            <div className="legal-section__head">
              <span className="legal-section__icon">
                <KeyRound size={18} />
              </span>
              <h2>03 · AI 功能与数据流</h2>
            </div>
            <p>
              AI 能力默认关闭或不可用，只有你在应用内主动配置服务商并触发相关功能时，才会产生网络请求。应用会将完成该次请求所必需的最小信息直接发送给你配置的服务商接口，不经过 MikuMiku 的中转服务器：
            </p>
            <ul className="legal-list">
              <li>
                <strong>AI 音乐推荐 / 心动模式：</strong>可能发送歌名、歌手、红心歌单摘要与偏好标签。
              </li>
              <li>
                <strong>AI 识歌 / 歌词找歌 / 歌单匹配：</strong>可能发送你输入的歌词片段、识别结果或待匹配歌曲的标题与歌手信息。
              </li>
              <li>
                <strong>AI 阅读助手：</strong>仅在你同意后发送你已经读过的最近数章正文片段，用于前情回顾、人物关系或选词问答；不会读取未读章节。
              </li>
              <li>
                <strong>AI 网页助手：</strong>仅在你主动点击总结时读取当前普通标签页内容；无痕页面禁止 AI 读取。
              </li>
              <li>
                <strong>Agent 智能助手（预览）：</strong>模型推理依赖你自行配置的云端 API；本地工具调用与授权目录内容仅按任务需要发送。支付、密码、验证码等敏感界面会强制暂停。
              </li>
            </ul>
            <div className="legal-callout legal-callout--warn">
              <Bot size={17} aria-hidden="true" />
              <p>
                <strong>请注意：</strong>
                第三方 AI 服务商对数据的处理、存储与计费遵循其自身隐私政策与条款。请在使用前核对服务地址、隐私政策与价格，并避免在对话中提交密码、证件号、支付信息等敏感内容。
              </p>
            </div>
          </section>

          <section id="third-party" className="legal-section">
            <div className="legal-section__head">
              <span className="legal-section__icon">
                <Globe2 size={18} />
              </span>
              <h2>04 · 第三方平台与内容</h2>
            </div>
            <p>
              MikuMiku 本身不存储、不分发或提供任何受版权保护的音视频资源。在线内容由客户端在运行时从各平台公开接口实时请求，部分功能需要你的账号授权。第三方平台可能按照其规则记录请求日志、限制访问频率或根据账号权限返回不同内容。
            </p>
            <ul className="legal-list">
              <li>
                <strong>内容平台：</strong>哔哩哔哩、网易云音乐、QQ 音乐、酷狗音乐、Twitch、知乎、机核 GCORES、触乐、IT之家、爱范儿、V2EX、Bangumi 等名称与商标归各自权利人所有。
              </li>
              <li>
                <strong>授权与权限：</strong>高音质、会员内容、完整正文与直播清晰度受账号权限、版权、地区限制与平台接口规则影响；MikuMiku 不会绕过付费或会员限制。
              </li>
              <li>
                <strong>独立关系：</strong>MikuMiku 是独立开发的第三方应用，与上述平台不存在未经证实的官方合作、授权或背书关系。
              </li>
              <li>
                <strong>Kazumi：</strong>追番联动依赖 Predidit 开发的独立开源应用 Kazumi（GPL-3.0），其数据处理遵循 Kazumi 自身的隐私说明。
              </li>
            </ul>
          </section>

          <section id="permissions" className="legal-section">
            <div className="legal-section__head">
              <span className="legal-section__icon">
                <UserCheck size={18} />
              </span>
              <h2>05 · 权限使用</h2>
            </div>
            <p>
              应用只会在对应功能需要时申请权限：网络与媒体播放前台服务用于在线内容与后台播放；通知用于媒体控制与进度提醒；麦克风仅在识歌等场景使用；日历权限仅在常恒读取日程时使用；「安装未知应用」用于应用内更新或安装你确认的可选扩展；忽略电池优化用于提升后台播放稳定性。
            </p>
            <p>
              无障碍服务、屏幕捕获与本地 OCR 仅属于 Agent 预览的可选能力，需要你单独、显式授权，默认关闭，可随时在系统设置中撤销。完整的权限用途列表见{" "}
              <Link to="/help#permissions" className="text-link">
                使用帮助 · 权限说明
              </Link>
              。
            </p>
          </section>

          <section id="extensions" className="legal-section">
            <div className="legal-section__head">
              <span className="legal-section__icon">
                <Puzzle size={18} />
              </span>
              <h2>06 · 可选扩展组件</h2>
            </div>
            <ul className="legal-list">
              <li>
                <strong>Kazumi（追番联动）：</strong>
                完整版随包附带未经修改的官方原版 Kazumi 2.5.0 APK，由你确认后通过系统安装器安装；轻量版引导前往官方 Releases。Kazumi 使用独立包名、独立签名、独立存储与独立更新机制，不共享 MikuMiku 的 Cookie 或 API Key，可随时单独卸载。
              </li>
              <li>
                <strong>MikuMiku Agent Runtime（开发中，尚未公开发布）：</strong>
                设计为独立 UID 的隔离运行环境 APK，与主应用同签名并通过签名级 AIDL 权限通信，无桌面图标，可独立更新与卸载。本地工作文件仅限你通过系统文件选择器授权的目录；屏幕识别与辅助操作受原生安全围栏与审批卡约束；任务运行需要前台服务通知，系统强制停止后无法静默自启。
              </li>
              <li>
                <strong>第三方开源组件：</strong>
                GeckoView（MPL-2.0）、AndroidX / Media3（Apache-2.0）等组件遵循各自许可证，详见{" "}
                <Link to="/opensource#third-party" className="text-link">
                  第三方声明
                </Link>
                。
              </li>
            </ul>
          </section>

          <section id="download" className="legal-section">
            <div className="legal-section__head">
              <span className="legal-section__icon">
                <Download size={18} />
              </span>
              <h2>07 · 下载与更新安全</h2>
            </div>
            <ul className="legal-list">
              <li>
                <strong>官方分发路径：</strong>安装包通过 GitHub Releases 的 HTTPS 地址分发。官网展示的完整版、轻量版链接均经过 HTTPS 与仓库下载路径白名单校验，SHA-256 与文件大小由 Release 配套的 <code>update.json</code> 同步并交叉核对。
              </li>
              <li>
                <strong>应用内更新校验：</strong>应用内更新会校验更新清单的 ECDSA 签名、APK 的 SHA-256 与官方签名证书；多线路下载仍要求同样的校验通过。
              </li>
              <li>
                <strong>第三方托管说明：</strong>GitHub Releases 的访问速度、可用性与限流由 GitHub 管理，本站无法控制第三方托管链路，也不能承诺其始终可用。遇到限流时请稍后重试或通过 GitHub 页面下载。
              </li>
              <li>
                <strong>请勿使用修改版：</strong>不要从来源不明的网盘、群文件或第三方下载站获取被重新打包、签名不一致的安装包。
              </li>
            </ul>
          </section>

          <section id="website" className="legal-section">
            <div className="legal-section__head">
              <span className="legal-section__icon">
                <Cookie size={18} />
              </span>
              <h2>08 · 官网隐私</h2>
            </div>
            <p>
              本官网是纯静态站点，可直接部署到 Cloudflare Pages、GitHub Pages 或 Netlify 等静态托管平台，不设置账号系统、数据库、评论、文件上传或后台管理，也不接入任何第三方分析、广告或追踪脚本。
            </p>
            <ul className="legal-list">
              <li>
                <strong>本地存储：</strong>站点仅使用浏览器 <code>localStorage</code> 保存你选择的深浅色主题，以及常恒速记演示的草稿内容；这些数据只留在你的浏览器中，不会发送给本站。
              </li>
              <li>
                <strong>GitHub 仓库统计：</strong>开源区块会在页面加载时向 GitHub 公共 API 请求一次仓库统计（Stars / Forks / Issues）。该请求由你的浏览器直接发往 GitHub，GitHub 可能按其规则记录 IP 等常规访问日志；请求失败时统计信息自动隐藏。
              </li>
              <li>
                <strong>外链：</strong>所有外部链接均使用 <code>noopener noreferrer</code> 在新标签页打开，指向 GitHub、Kazumi 项目等真实地址；访问外部站点时适用其各自的隐私政策。
              </li>
              <li>
                <strong>无前端密钥：</strong>本站不包含任何 GitHub Token、签名私钥、AI API Key 或开发者个人敏感信息。
              </li>
            </ul>
          </section>

          <section id="rights" className="legal-section">
            <div className="legal-section__head">
              <span className="legal-section__icon">
                <Trash2 size={18} />
              </span>
              <h2>09 · 数据删除与权利</h2>
            </div>
            <p>
              由于 MikuMiku 不运营云端账号系统，你无需向任何服务器申请导出或删除个人数据。你可以在应用内直接控制本机数据：在「设置 → 数据管理」中清理缓存、历史、离线内容与本地数据；在系统设置中撤销已授予的权限；卸载应用以移除私有目录；或手动删除导出到公共目录的文件。对于官网问题，可通过 GitHub Issues 联系。
            </p>
            <a className="btn btn-outline" href={site.repo.issuesUrl} {...EXTERNAL_LINK_PROPS}>
              前往 GitHub Issues 反馈
              <ExternalLink size={14} aria-hidden="true" />
            </a>
          </section>

          <section id="statement" className="legal-section">
            <div className="legal-section__head">
              <span className="legal-section__icon">
                <Scale size={18} />
              </span>
              <h2>10 · 声明与更新</h2>
            </div>
            <p>
              本说明可能随应用版本与功能变化而更新，重大变更会在新版本发布说明或本页顶部标注更新时间。若某项功能尚未正式发布（例如 Agent Runtime 安装包），本页会明确标注其开发状态，不将规划中的能力描述为已上线服务。
            </p>
            <div className="legal-callout">
              <ShieldCheck size={17} aria-hidden="true" />
              <p>
                <strong>独立第三方应用声明：</strong>
                MikuMiku 是独立开发的第三方应用，与哔哩哔哩、网易云音乐、QQ 音乐、酷狗音乐、Twitch、DeepSeek 及其他提及的平台或服务不存在未经证实的官方合作或背书关系。相关名称与商标归各自权利人所有。
              </p>
            </div>
            <div className="legal-links">
              <Link to="/opensource#license" className="text-link">
                查看 MIT 开源许可
              </Link>
              <Link to="/opensource#third-party" className="text-link">
                查看第三方声明
              </Link>
              <Link to="/help" className="text-link">
                返回使用帮助
              </Link>
            </div>
          </section>
        </div>
      </div>
    </div>
  )
}
