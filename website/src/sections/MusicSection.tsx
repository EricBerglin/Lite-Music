import { Bot, Compass, Heart, ListMusic, ShieldCheck, Sparkles } from 'lucide-react'
import { Reveal } from '../components/Reveal'
import { SectionHeading } from '../components/SectionHeading'
import { MusicDemo } from '../demos/MusicDemo'
import { PlaylistImportDemo } from '../demos/PlaylistImportDemo'

const notes = [
  {
    icon: ListMusic,
    tag: '游客体验',
    title: '不用登录，也能先听一首',
    text: '无需登录 B 站、安装 B 站客户端或配置 AI Key，即可使用基础音乐搜索与播放。默认优先 192K，实际音质取决于音源与账号权限。',
  },
  {
    icon: Compass,
    tag: '多平台歌单',
    title: '把熟悉的歌单带过来',
    text: '支持网易云音乐、QQ 音乐与酷狗音乐歌单导入，分批匹配 B 站音源，单批最多 300 首；同名曲目可精准锁源。导入为拉取到本机歌单，并非实时双向同步。',
  },
  {
    icon: Heart,
    tag: '心动模式',
    title: '从红心出发，发现下一首',
    text: '分析红心歌单中的风格、歌手与语言偏好，寻找相似歌曲，排除已收藏曲目与换 UP 搬运版本，把新歌留给真正的心动。',
  },
  {
    icon: Sparkles,
    tag: 'Daily 24',
    title: '每天 24 首，刚刚好的新鲜感',
    text: '首页提供 Daily 24 每日推荐、AI Mix 与热门分区；日语、英文、纯音与华语推荐榜分别呈现，并支持换一批。',
  },
  {
    icon: Bot,
    tag: 'AI 音乐',
    title: '让 AI 更懂你的耳朵',
    text: '支持 AI 辅助识歌、根据歌词找歌、歌单智能匹配与基于红心歌单的个性化推荐。需要你在应用内自行配置支持的服务商 API Key，密钥只保存在本机。',
  },
]

export function MusicSection() {
  return (
    <section id="music" className="section music-section">
      <div className="music-section__wash" aria-hidden="true" />
      <div className="container">
        <SectionHeading
          index="02"
          kicker="音乐与智能推荐"
          title={
            <>
              每一次心动，都<span className="text-accent">值得被听见</span>。
            </>
          }
          description="收藏喜欢的音乐，让推荐逐渐了解你的听歌习惯。从一首歌开始，慢慢建立只属于你的频率。"
        />

        <div className="music-layout">
          <Reveal className="music-layout__demo" variant="left">
            <MusicDemo />
          </Reveal>

          <div className="music-notes">
            {notes.map((note, i) => {
              const Icon = note.icon
              return (
                <Reveal key={note.tag} className="music-note" variant="right" delay={i * 60}>
                  <span className="music-note__icon" aria-hidden="true">
                    <Icon size={17} />
                  </span>
                  <div className="music-note__body">
                    <div className="music-note__meta">
                      <span className="music-note__tag">{note.tag}</span>
                      <span className="music-note__no">{String(i + 1).padStart(2, '0')}</span>
                    </div>
                    <h3>{note.title}</h3>
                    <p>{note.text}</p>
                  </div>
                </Reveal>
              )
            })}
          </div>
        </div>

        <Reveal variant="up" delay={80}>
          <PlaylistImportDemo />
        </Reveal>

        <p className="music-boundary">
          <ShieldCheck size={15} aria-hidden="true" />
          边界说明：MikuMiku 不存储、不分发受版权保护的音视频资源，在线内容由客户端在运行时从公开接口请求；请遵守各平台协议与当地法律法规，应用不会绕过付费或会员限制。
        </p>
      </div>
    </section>
  )
}
