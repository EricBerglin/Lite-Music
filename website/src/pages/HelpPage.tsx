import { useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import {
  ArrowUpRight,
  BookOpen,
  Download,
  ExternalLink,
  Github,
  Heart,
  ListMusic,
  Play,
  Search,
  ShieldCheck,
  Tv,
  Wrench,
  X,
} from 'lucide-react'
import { Accordion } from '../components/Accordion'
import { faqItems } from '../data/faq'
import { usePageMeta } from '../hooks/usePageMeta'
import { site } from '../config'
import { EXTERNAL_LINK_PROPS } from '../utils/url'

const guides = [
  {
    id: 'install',
    icon: Download,
    title: '下载与安装',
    points: [
      '确认设备为 Android 8.0（API 26）或更高版本，且支持 arm64-v8a（64 位 ARM）。',
      '完整版约 39.5 MB，随包附带官方原版 Kazumi 2.5.0；轻量版约 6.6 MB，不含 Kazumi 安装包。',
      '在下载区或 GitHub Releases 获取 APK，并核对官网提供的 SHA-256 校验值。',
      '首次安装需在系统设置中允许当前文件管理器 / 浏览器「安装未知应用」。',
    ],
  },
  {
    id: 'listen',
    icon: Play,
    title: '第一次听歌',
    points: [
      '打开应用即可游客使用：基础搜索、播放、图文与评论都不需要登录。',
      '默认优先选择 192K 音质，实际可用音质取决于音源与账号权限。',
      '登录 B 站后可同步收藏夹并使用更高音质权限；Cookie 只保存在本机私有目录。',
      '无需安装哔哩哔哩客户端，也无需配置 AI Key 即可体验基础功能。',
    ],
  },
  {
    id: 'playlist',
    icon: ListMusic,
    title: '导入外部歌单',
    points: [
      '在歌单导入入口粘贴网易云音乐、QQ 音乐或酷狗音乐的公开歌单链接、短链、歌单 ID 或酷狗码。',
      '应用会读取曲目并按批次匹配 B 站音源，每批最多 300 首；同名曲目可精确锁源。',
      'QQ 音乐还支持通过 QQ / 微信扫码授权后勾选多个歌单同步到本机自建歌单。',
      '导入是拉取并匹配到本机，不是实时双向同步，也不会回写外部平台。',
    ],
  },
  {
    id: 'heartbeat',
    icon: Heart,
    title: '心动模式与每日推荐',
    points: [
      '先收藏一些红心歌曲，心动模式会分析风格、歌手与语言偏好，寻找相似的新歌。',
      '推荐会尽量排除已收藏曲目与换 UP 搬运版本，把发现留给真正没听过的歌。',
      '首页提供 Daily 24 每日推荐、AI Mix、热门分区与华语 / 日语 / 英文 / 纯音推荐榜。',
      'AI 参与的部分需要自行配置 API Key；未配置时仍可使用本地画像与公开检索。',
    ],
  },
  {
    id: 'player',
    icon: Tv,
    title: '播放器与下载',
    points: [
      '三套播放页面（纯白卡片、经典黑胶、纯白黑胶）均支持横竖屏，可旋转手机或点击横屏入口切换。',
      '支持双语滚动歌词、均衡器、睡眠定时、后台与息屏播放；Hi-Res 与杜比需要音源和账号权限。',
      '「听歌自动缓存」与「下载到本地」相互独立：缓存上限可调，下载可选 M4A / FLAC / WAV / AAC，保存到 Music/LiteMusic/。',
      '转换封装或编码不会提升源音质；请尊重版权并遵守平台协议。',
    ],
  },
  {
    id: 'media',
    icon: BookOpen,
    title: '追番、直播与阅读',
    points: [
      '追番由独立的开源应用 Kazumi 提供：完整版会校验并引导安装随包附带的官方原版 APK，轻量版引导前往官方 Releases。',
      '直播页顶部可切换哔哩哔哩与 Twitch；Twitch 聚合服务免配置，支持分类、语言筛选与匿名只读聊天。',
      '小说与电子书支持自定义书源、TXT / EPUB / PDF 导入、OPDS 目录、TTS 朗读与 AI 伴读（防剧透）。',
      '内置浏览器由 GeckoView 驱动，提供多标签、无痕会话、阅读模式、广告拦截与 AI 网页助手。',
    ],
  },
]

const permissions = [
  { name: '网络与网络状态', purpose: '请求公开内容接口、加载歌词与封面、检查更新', need: '基础必需' },
  { name: '媒体播放前台服务', purpose: '后台与息屏播放、通知栏媒体控制', need: '播放必需' },
  { name: '通知', purpose: '显示播放控制、下载进度、专注计时与任务状态通知', need: '可选（Android 13+ 建议开启）' },
  { name: '麦克风', purpose: 'AI 识歌等需要采集声音的功能', need: '可选，仅在使用时申请' },
  { name: '日历读写', purpose: '常恒读取并管理你授权的系统日历日程', need: '可选' },
  { name: '安装未知应用', purpose: '应用内更新、安装随包附带的 Kazumi 或未来的可选扩展', need: '可选' },
  { name: '忽略电池优化', purpose: '提高息屏后台播放与后台内容预加载的稳定性', need: '可选' },
  { name: '无障碍 / 屏幕识别', purpose: '仅 Agent 预览中的授权辅助操作与屏幕理解', need: '可选，默认关闭，敏感界面强制暂停' },
]

const troubleshooting = [
  {
    title: '部分歌曲无法播放',
    text: '可能是音源下架、版权或地区限制、账号权限不足、登录失效或平台接口变化。可尝试切换音源、重新登录或稍后再试。',
  },
  {
    title: '歌单匹配不完整',
    text: '确认外部歌单为公开状态；同名歌曲可尝试精准锁源；私密歌单或需要登录的歌单可能无法读取。',
  },
  {
    title: '直播或 Twitch 加载失败',
    text: '直播可用性受网络环境、地区与平台服务影响；可切换线路、清晰度，或稍后重试。MikuMiku 不保证第三方直播服务持续可用。',
  },
  {
    title: '应用内更新失败',
    text: '请确认网络可访问 GitHub Releases，并确保下载的 APK 通过 SHA-256 与签名校验。不要使用第三方修改版覆盖安装。',
  },
]

export default function HelpPage() {
  usePageMeta({
    title: '使用帮助 - MikuMiku',
    description: 'MikuMiku 使用帮助：下载安装、游客听歌、外部歌单导入、心动模式、播放器与下载、追番直播阅读、权限说明与常见问题。',
    path: '/help',
  })

  const [query, setQuery] = useState('')
  const q = query.trim().toLowerCase()

  const filteredFaq = useMemo(() => {
    if (!q) return faqItems
    return faqItems.filter((f) => `${f.question} ${f.answer}`.toLowerCase().includes(q))
  }, [q])

  const filteredGuides = useMemo(() => {
    if (!q) return guides
    return guides.filter((g) => `${g.title} ${g.points.join(' ')}`.toLowerCase().includes(q))
  }, [q])

  return (
    <div className="help-page">
      <header className="page-hero">
        <div className="page-hero__glow" aria-hidden="true" />
        <div className="container page-hero__inner">
          <div className="kicker">
            <span className="kicker__index">HELP</span>
            <span className="kicker__line" aria-hidden="true" />
            <span className="kicker__label">使用帮助</span>
          </div>
          <h1>
            从第一次打开，到<span className="text-accent">熟练使用</span>。
          </h1>
          <p>
            下载安装、游客听歌、导入歌单、心动模式、播放器、追番直播、阅读与权限说明都在这里。搜索关键词，或直接浏览下方指南。
          </p>
          <div className="help-search">
            <Search size={18} aria-hidden="true" />
            <input
              type="search"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="搜索帮助与常见问题，例如：歌单、音质、Kazumi、权限…"
              aria-label="搜索使用帮助"
            />
            {query && (
              <button type="button" onClick={() => setQuery('')} aria-label="清空搜索">
                <X size={16} />
              </button>
            )}
          </div>
          <div className="help-quick-links">
            <a href="#guides">快速上手</a>
            <a href="#permissions">权限说明</a>
            <a href="#faq-help">常见问题</a>
            <a href="#troubleshooting">故障排查</a>
            <Link to="/privacy">隐私与安全</Link>
          </div>
        </div>
      </header>

      <div className="container help-body">
        {q && (
          <p className="help-result-note" role="status">
            「{query.trim()}」匹配到 {filteredGuides.length} 个指南与 {filteredFaq.length} 个常见问题。
          </p>
        )}

        <section id="guides" className="help-section">
          <div className="help-section__head">
            <span className="help-section__no">01</span>
            <div>
              <h2>快速上手</h2>
              <p>按使用场景整理的入门路径，每一步都标明了真实能力与限制。</p>
            </div>
          </div>
          {filteredGuides.length === 0 ? (
            <div className="help-empty">
              <p>没有匹配「{query.trim()}」的快速上手内容，试试更短的关键词或查看下方常见问题。</p>
            </div>
          ) : (
            <div className="help-guides">
              {filteredGuides.map((g, i) => {
                const Icon = g.icon
                return (
                  <article className="help-guide" key={g.id} id={g.id}>
                    <div className="help-guide__head">
                      <span className="help-guide__icon" aria-hidden="true">
                        <Icon size={18} />
                      </span>
                      <span className="help-guide__no">{String(i + 1).padStart(2, '0')}</span>
                      <h3>{g.title}</h3>
                    </div>
                    <ul>
                      {g.points.map((p) => (
                        <li key={p}>{p}</li>
                      ))}
                    </ul>
                  </article>
                )
              })}
            </div>
          )}
        </section>

        <section id="permissions" className="help-section">
          <div className="help-section__head">
            <span className="help-section__no">02</span>
            <div>
              <h2>权限说明</h2>
              <p>权限按需申请，敏感权限可以拒绝；拒绝后仍可使用不依赖该权限的其他功能。</p>
            </div>
          </div>
          <div className="help-table-wrap">
            <table className="help-table">
              <thead>
                <tr>
                  <th scope="col">权限</th>
                  <th scope="col">用途</th>
                  <th scope="col">是否必需</th>
                </tr>
              </thead>
              <tbody>
                {permissions.map((p) => (
                  <tr key={p.name}>
                    <td>
                      <strong>{p.name}</strong>
                    </td>
                    <td>{p.purpose}</td>
                    <td>
                      <span className={`pill ${p.need.includes('必需') ? 'pill--brand' : 'pill--ice'}`}>{p.need}</span>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <p className="help-permission-note">
            <ShieldCheck size={15} aria-hidden="true" />
            登录凭证、播放历史、歌单、缓存、API Key 与 Agent 授权工作目录均保存在本机；Agent 的屏幕识别与辅助操作属于可选的预览能力，需要你单独授权系统权限，支付、密码、验证码等敏感界面会强制暂停并交还用户。详见 <Link to="/privacy">隐私与安全说明</Link>。
          </p>
        </section>

        <section id="faq-help" className="help-section">
          <div className="help-section__head">
            <span className="help-section__no">03</span>
            <div>
              <h2>常见问题</h2>
              <p>共 {faqItems.length} 个问题，点击展开查看回答。</p>
            </div>
          </div>
          {filteredFaq.length === 0 ? (
            <div className="help-empty">
              <p>没有找到与「{query.trim()}」相关的常见问题。可以前往 GitHub Issues 反馈，或换一个关键词。</p>
              <a className="btn btn-outline btn-sm" href={site.repo.issuesUrl} {...EXTERNAL_LINK_PROPS}>
                前往 GitHub Issues
                <ExternalLink size={13} aria-hidden="true" />
              </a>
            </div>
          ) : (
            <Accordion items={filteredFaq} allowMultiple defaultOpenId={q ? filteredFaq[0]?.id : null} tone="compact" />
          )}
        </section>

        <section id="troubleshooting" className="help-section">
          <div className="help-section__head">
            <span className="help-section__no">04</span>
            <div>
              <h2>故障排查与反馈</h2>
              <p>先看常见原因；如果仍然无法解决，欢迎到 GitHub 提交问题。</p>
            </div>
          </div>
          <div className="help-trouble">
            {troubleshooting.map((t, i) => (
              <div className="help-trouble__item" key={t.title}>
                <span className="help-trouble__no">{String(i + 1).padStart(2, '0')}</span>
                <div>
                  <h3>
                    <Wrench size={15} aria-hidden="true" />
                    {t.title}
                  </h3>
                  <p>{t.text}</p>
                </div>
              </div>
            ))}
          </div>
          <div className="help-feedback">
            <div>
              <h3>提交问题时，请尽量附上这些信息</h3>
              <p>应用版本（如 v1.4.0）、完整版或轻量版、手机型号与 Android 版本、复现步骤、预期与实际结果，以及已脱敏的日志。请勿上传 B 站 Cookie、AI API Key、账号二维码或签名密钥。</p>
            </div>
            <div className="help-feedback__actions">
              <a className="btn btn-primary" href={site.repo.newIssueUrl} {...EXTERNAL_LINK_PROPS}>
                <Github size={16} aria-hidden="true" />
                提交 GitHub Issue
                <ArrowUpRight size={14} aria-hidden="true" />
              </a>
              <a className="btn btn-outline" href={site.repo.readmeUrl} {...EXTERNAL_LINK_PROPS}>
                阅读 README
                <ExternalLink size={13} aria-hidden="true" />
              </a>
            </div>
          </div>
        </section>
      </div>
    </div>
  )
}
