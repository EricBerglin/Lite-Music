import type { CSSProperties } from 'react'
import {
  BatteryFull,
  BookOpen,
  ChevronRight,
  Download,
  Globe2,
  Heart,
  Home,
  ListMusic,
  MessageCircle,
  Palette,
  Pause,
  Play,
  Search,
  Settings,
  Signal,
  SkipBack,
  SkipForward,
  SlidersHorizontal,
  Sparkles,
  Timer,
  Tv,
  User,
  Wifi,
} from 'lucide-react'
import { paletteToCssVars, type AppPalette } from '../data/themes'

export type ThemePreviewPage = 'home' | 'player' | 'mine' | 'landscape'

interface ThemePreviewProps {
  palette: AppPalette
  page: ThemePreviewPage
  className?: string
}

function vars(palette: AppPalette): CSSProperties {
  return paletteToCssVars(palette) as CSSProperties
}

function StatusBar() {
  return (
    <div className="tp-status">
      <span>9:41</span>
      <span className="tp-status__icons">
        <Signal size={9} />
        <Wifi size={9} />
        <BatteryFull size={12} />
      </span>
    </div>
  )
}

function BottomNav({ active }: { active: 'home' | 'player' | 'mine' }) {
  return (
    <div className="tp-nav">
      <span className={active === 'home' ? 'is-active' : ''}>
        <Home size={13} />
        首页
      </span>
      <span>
        <Tv size={13} />
        小电视
      </span>
      <span className={active === 'player' ? 'is-active' : ''}>
        <BookOpen size={13} />
        常恒
      </span>
      <span className={active === 'mine' ? 'is-active' : ''}>
        <User size={13} />
        我的
      </span>
    </div>
  )
}

function MiniPlayer() {
  return (
    <div className="tp-mini">
      <span className="tp-mini__cover" aria-hidden="true">
        <i />
      </span>
      <span className="tp-mini__meta">
        <strong>春岚来信</strong>
        <small>MikuMiku 演示音轨</small>
      </span>
      <span className="tp-mini__eq" aria-hidden="true">
        <i />
        <i />
        <i />
      </span>
      <span className="tp-mini__play" aria-hidden="true">
        <Play size={11} fill="currentColor" />
      </span>
    </div>
  )
}

function HomeScreen() {
  return (
    <>
      <StatusBar />
      <div className="tp-head">
        <div className="tp-brand">
          <img src="/icons/app-icon.png" width={20} height={20} alt="" />
          <span>MikuMiku</span>
        </div>
        <span className="tp-head__avatar">M</span>
      </div>
      <div className="tp-search" aria-hidden="true">
        <Search size={12} />
        搜索音乐、视频与帖子
      </div>
      <div className="tp-hero-card">
        <div className="tp-hero-card__art" aria-hidden="true">
          <span />
          <i />
          <Sparkles size={15} />
        </div>
        <div className="tp-hero-card__text">
          <small>Daily 24</small>
          <strong>每日推荐 24 首</strong>
          <span>红心画像与热歌精选</span>
        </div>
        <span className="tp-hero-card__play" aria-hidden="true">
          <Play size={13} fill="currentColor" />
        </span>
      </div>
      <div className="tp-quick">
        <span>
          <Heart size={15} />
          心动模式
        </span>
        <span>
          <Tv size={15} />
          小电视
        </span>
        <span>
          <BookOpen size={15} />
          帖子
        </span>
        <span>
          <Timer size={15} />
          常恒
        </span>
      </div>
      <div className="tp-section-title">
        <strong>为你推荐</strong>
        <small>换一批</small>
      </div>
      <div className="tp-covers" aria-hidden="true">
        {[
          ['#FFC2DA', '#B9DFFF'],
          ['#D7C8FF', '#BFE3FF'],
          ['#FFE2B8', '#FFC7DD'],
        ].map(([a, b], i) => (
          <div className="tp-cover" key={i}>
            <span style={{ background: `linear-gradient(140deg, ${a}, ${b})` }}>
              <i />
            </span>
            <small>{['春岚来信', '星屑慢行', '蓝色频率'][i]}</small>
          </div>
        ))}
      </div>
      <MiniPlayer />
      <BottomNav active="home" />
    </>
  )
}

function PlayerScreen() {
  return (
    <>
      <StatusBar />
      <div className="tp-player-top">
        <span className="tp-round-icon" aria-hidden="true">
          <ChevronRight size={15} style={{ transform: 'rotate(90deg)' }} />
        </span>
        <div>
          <strong>正在播放</strong>
          <small>纯白卡片 · 静音演示</small>
        </div>
        <span className="tp-round-icon" aria-hidden="true">
          <ListMusic size={15} />
        </span>
      </div>
      <div className="tp-player-art">
        <div className="tp-player-art__card" aria-hidden="true">
          <span className="tp-player-art__orb" />
          <span className="tp-player-art__ring" />
          <span className="tp-player-art__line" />
          <em>MM</em>
        </div>
      </div>
      <div className="tp-player-title">
        <div>
          <strong>春岚来信</strong>
          <small>MikuMiku 演示音轨 · Sample Sessions</small>
        </div>
        <span className="tp-player-heart" aria-hidden="true">
          <Heart size={17} fill="currentColor" />
        </span>
      </div>
      <div className="tp-player-progress" aria-hidden="true">
        <span>
          <i />
        </span>
        <div>
          <small>0:25</small>
          <small>1:04</small>
        </div>
      </div>
      <div className="tp-player-controls" aria-hidden="true">
        <SkipBack size={20} fill="currentColor" />
        <span className="tp-player-controls__play">
          <Pause size={19} fill="currentColor" />
        </span>
        <SkipForward size={20} fill="currentColor" />
      </div>
      <div className="tp-player-tools" aria-hidden="true">
        <span>
          <MessageCircle size={14} />
          歌词
        </span>
        <span>
          <SlidersHorizontal size={14} />
          均衡器
        </span>
        <span>
          <ListMusic size={14} />
          列表
        </span>
      </div>
      <BottomNav active="player" />
    </>
  )
}

function MineScreen() {
  const rows = [
    { icon: Palette, label: '外观主题', value: '当前主题' },
    { icon: Play, label: '播放样式', value: '3 套可选' },
    { icon: Download, label: '缓存与下载', value: 'Music/LiteMusic' },
    { icon: Globe2, label: '内置浏览器', value: 'GeckoView' },
    { icon: Timer, label: '常恒', value: '专注与生活' },
    { icon: Sparkles, label: 'AI 服务配置', value: '自行配置' },
  ]
  return (
    <>
      <StatusBar />
      <div className="tp-mine-head">
        <strong>我的</strong>
        <span className="tp-round-icon" aria-hidden="true">
          <Settings size={15} />
        </span>
      </div>
      <div className="tp-profile">
        <span className="tp-profile__avatar" aria-hidden="true">
          <img src="/icons/app-icon.png" width={34} height={34} alt="" />
        </span>
        <div>
          <strong>本地听众</strong>
          <small>MikuMiku v1.4.0 · 游客模式</small>
        </div>
        <span className="tp-profile__badge">开源</span>
      </div>
      <div className="tp-stats">
        <span>
          <strong>128</strong>
          <small>红心歌曲</small>
        </span>
        <span>
          <strong>6</strong>
          <small>自建歌单</small>
        </span>
        <span>
          <strong>12</strong>
          <small>专注次数</small>
        </span>
      </div>
      <div className="tp-menu">
        {rows.map((row) => {
          const Icon = row.icon
          return (
            <div className="tp-menu__row" key={row.label}>
              <span className="tp-menu__icon" aria-hidden="true">
                <Icon size={15} />
              </span>
              <strong>{row.label}</strong>
              <small>{row.value}</small>
              <ChevronRight size={14} aria-hidden="true" />
            </div>
          )
        })}
      </div>
      <BottomNav active="mine" />
    </>
  )
}

function LandscapeScreen() {
  return (
    <div className="tp-land">
      <div className="tp-land__art">
        <div className="tp-player-art__card" aria-hidden="true">
          <span className="tp-player-art__orb" />
          <span className="tp-player-art__ring" />
          <span className="tp-player-art__line" />
          <em>MM</em>
        </div>
      </div>
      <div className="tp-land__info">
        <div className="tp-land__top">
          <span>正在播放 · 横屏 · 静音演示</span>
          <span className="tp-round-icon" aria-hidden="true">
            <ListMusic size={14} />
          </span>
        </div>
        <div className="tp-player-title">
          <div>
            <strong>春岚来信</strong>
            <small>MikuMiku 演示音轨 · Sample Sessions</small>
          </div>
          <span className="tp-player-heart" aria-hidden="true">
            <Heart size={16} fill="currentColor" />
          </span>
        </div>
        <div className="tp-player-progress" aria-hidden="true">
          <span>
            <i />
          </span>
          <div>
            <small>0:25</small>
            <small>1:04</small>
          </div>
        </div>
        <div className="tp-player-controls" aria-hidden="true">
          <SkipBack size={18} fill="currentColor" />
          <span className="tp-player-controls__play">
            <Pause size={17} fill="currentColor" />
          </span>
          <SkipForward size={18} fill="currentColor" />
        </div>
        <div className="tp-land__lyric">
          <strong>每一次心动，都值得被认真听见</strong>
          <small>Every heartbeat deserves to be heard</small>
        </div>
      </div>
    </div>
  )
}

/**
 * 主题预览：所有颜色通过 --p-* 变量驱动，因此外层可以用同一个组件叠加对比。
 * 预览内部均为静态展示元素，不包含可点击控件。
 */
export function ThemePreview({ palette, page, className = '' }: ThemePreviewProps) {
  const comic = palette.comic ? 'is-comic' : ''
  if (page === 'landscape') {
    return (
      <div className={`tp-landscape ${comic} ${className}`.trim()} style={vars(palette)} aria-label={`${palette.name} 横屏播放器预览`} role="img">
        <LandscapeScreen />
      </div>
    )
  }
  return (
    <div className={`tp-device ${comic} ${className}`.trim()} style={vars(palette)} aria-label={`${palette.name} ${page === 'home' ? '首页' : page === 'player' ? '播放页' : '我的页面'}预览`} role="img">
      <div className="tp-device__frame">
        <div className="tp-screen">
          {page === 'home' && <HomeScreen />}
          {page === 'player' && <PlayerScreen />}
          {page === 'mine' && <MineScreen />}
        </div>
      </div>
    </div>
  )
}
