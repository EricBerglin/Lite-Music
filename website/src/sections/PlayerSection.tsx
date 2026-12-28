import {
  BadgeCheck,
  Database,
  Download,
  FileAudio,
  Languages,
  Layers,
  MoonStar,
  SlidersHorizontal,
  Timer,
} from 'lucide-react'
import { Reveal } from '../components/Reveal'
import { SectionHeading } from '../components/SectionHeading'
import { PlayerDemo } from '../demos/PlayerDemo'

const capabilities = [
  { icon: Layers, title: '后台播放', text: '切到其他应用后继续播放，由媒体会话接管控制。' },
  { icon: MoonStar, title: '息屏播放', text: '锁屏与息屏时保持播放，支持断流恢复。' },
  { icon: Languages, title: '双语滚动歌词', text: '逐行高亮当前歌词，支持原文与翻译同步显示。' },
  { icon: SlidersHorizontal, title: '均衡器', text: '按喜好调整频段，让同一首歌有不同的听感。' },
  { icon: Timer, title: '睡眠定时', text: '设定时间后自动停止播放，适合睡前听歌。' },
  { icon: Database, title: '音乐缓存', text: '边听边缓存，上限可调，按时间浏览并逐首清理。' },
  { icon: Download, title: '本地下载', text: '保存到 Music/LiteMusic/，与自动缓存相互独立。' },
  { icon: FileAudio, title: '多格式导出', text: '可选 M4A、FLAC、WAV、AAC，转换封装不提升源音质。' },
  { icon: BadgeCheck, title: 'Hi-Res 与杜比', text: '在音源与账号权限允许时，支持更高规格音轨。' },
]

export function PlayerSection() {
  return (
    <section id="showcase" className="section player-section">
      <div className="container">
        <SectionHeading
          index="03"
          kicker="沉浸式播放器"
          align="center"
          title={
            <>
              让音乐，也拥有<span className="text-accent">喜欢的样子</span>。
            </>
          }
          description="纯白卡片、经典黑胶、纯白黑胶三套播放页面，横竖屏都顺手。点击、拖动、滑动，直接体验完整播放器的每一个细节。"
        />

        <Reveal variant="scale">
          <div className="pd-room">
            <div className="pd-room__glow pd-room__glow--one" aria-hidden="true" />
            <div className="pd-room__glow pd-room__glow--two" aria-hidden="true" />
            <PlayerDemo />
          </div>
        </Reveal>

        <div className="pd-capabilities">
          {capabilities.map((cap, i) => {
            const Icon = cap.icon
            return (
              <Reveal key={cap.title} className="pd-capability" variant="up" delay={(i % 3) * 60}>
                <span className="pd-capability__icon" aria-hidden="true">
                  <Icon size={18} />
                </span>
                <h3>{cap.title}</h3>
                <p>{cap.text}</p>
              </Reveal>
            )
          })}
        </div>
        <p className="pd-disclaimer">
          以上播放器为前端重构的交互演示，全程静音、不播放真实音频；三套样式与能力依据 v1.4.0 源码实现整理。Hi-Res 与杜比音轨的实际可用性取决于原始音源、账号权限与设备解码能力。
        </p>
      </div>
    </section>
  )
}
