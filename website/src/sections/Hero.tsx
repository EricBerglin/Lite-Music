import { useEffect, useRef, useState, type CSSProperties, type PointerEvent as ReactPointerEvent } from 'react'
import {
  ArrowDown,
  ArrowRight,
  BatteryFull,
  BookOpen,
  Github,
  Heart,
  Home,
  Music2,
  Music4,
  Pause,
  Play,
  Search,
  Signal,
  Sparkles,
  Star,
  Tv,
  User,
  Wifi,
} from 'lucide-react'
import { release, hasValidRelease, site } from '../config'
import { useDownload } from '../services/download/DownloadContext'
import { formatBytes, formatDate } from '../utils/format'
import { EXTERNAL_LINK_PROPS } from '../utils/url'
import { scrollToId } from '../utils/scroll'
import { prefersReducedMotion } from '../utils/theme'
import { TvMascot, tvExpressionLabel, type TvExpression } from '../components/TvMascot'

const TV_MESSAGES: Record<TvExpression, string> = {
  happy: '今天也要听见喜欢的歌！',
  wink: '嗨，欢迎来到 MikuMiku',
  love: '心动模式，启动！',
  wow: '发现了一首新歌！',
  sleepy: '夜深了，记得休息呀',
}

const HERO_TRACKS = [
  { title: '春岚来信', from: '#FFC2DA', to: '#B9DFFF', shape: 'petal' },
  { title: '星屑慢行', from: '#D7C8FF', to: '#BFE3FF', shape: 'orbit' },
  { title: '蓝色频率', from: '#B9DFFF', to: '#E3DCFF', shape: 'wave' },
]

export function Hero() {
  const { activeTarget, activeEdition, notifyDownloadTriggered } = useDownload()
  const visualRef = useRef<HTMLDivElement>(null)
  const [playing, setPlaying] = useState(false)
  const [liked, setLiked] = useState(false)
  const [burstKey, setBurstKey] = useState(0)
  const [expression, setExpression] = useState<TvExpression>('wink')

  // 离开视口时暂停界面内的演示动画
  const heroRef = useRef<HTMLElement>(null)
  const [heroActive, setHeroActive] = useState(true)
  useEffect(() => {
    const el = heroRef.current
    if (!el || typeof IntersectionObserver === 'undefined') return
    const io = new IntersectionObserver(
      (entries) => setHeroActive(Boolean(entries[0]?.isIntersecting)),
      { threshold: 0.02 },
    )
    io.observe(el)
    return () => io.disconnect()
  }, [])

  function handlePointerMove(e: ReactPointerEvent<HTMLDivElement>) {
    if (e.pointerType !== 'mouse' || prefersReducedMotion()) return
    const el = visualRef.current
    if (!el) return
    const rect = el.getBoundingClientRect()
    const nx = Math.max(-1, Math.min(1, ((e.clientX - rect.left) / rect.width - 0.5) * 2))
    const ny = Math.max(-1, Math.min(1, ((e.clientY - rect.top) / rect.height - 0.5) * 2))
    el.style.setProperty('--mx', nx.toFixed(3))
    el.style.setProperty('--my', ny.toFixed(3))
  }

  function handlePointerLeave() {
    const el = visualRef.current
    if (!el) return
    el.style.setProperty('--mx', '0')
    el.style.setProperty('--my', '0')
  }

  function toggleLike() {
    setLiked((v) => {
      if (!v) setBurstKey((k) => k + 1)
      return !v
    })
  }

  const heroEdition = activeEdition
  const metaItems = [
    release.versionName && { label: '当前版本', value: `v${release.versionName}` },
    heroEdition &&
      heroEdition.apkSize > 0 && {
        label: '安装包大小',
        value: `${formatBytes(heroEdition.apkSize)} · ${heroEdition.label}`,
      },
    release.minSdk && { label: 'Android 兼容版本', value: `${site.app.minAndroid} 及以上` },
    release.publishedAt && { label: '更新时间', value: formatDate(release.publishedAt) },
  ].filter(Boolean) as { label: string; value: string }[]

  return (
    <section id="home" className="hero" ref={heroRef} data-active={heroActive}>
      <div className="hero__bg" aria-hidden="true">
        <div className="hero__blob hero__blob--pink" />
        <div className="hero__blob hero__blob--ice" />
        <div className="hero__blob hero__blob--lav" />
        <div className="hero__grid" />
        <svg className="hero__wave" viewBox="0 0 1440 280" preserveAspectRatio="none">
          <path d="M-40 190 C 220 90, 390 260, 660 170 S 1120 60, 1480 170" fill="none" stroke="url(#heroWaveA)" strokeWidth="1.5" />
          <path d="M-40 230 C 260 150, 430 290, 720 210 S 1160 110, 1480 210" fill="none" stroke="url(#heroWaveB)" strokeWidth="1.2" />
          <defs>
            <linearGradient id="heroWaveA" x1="0" x2="1">
              <stop offset="0" stopColor="#FF80AE" stopOpacity="0" />
              <stop offset="0.5" stopColor="#FF80AE" stopOpacity="0.45" />
              <stop offset="1" stopColor="#B9DFFF" stopOpacity="0.2" />
            </linearGradient>
            <linearGradient id="heroWaveB" x1="0" x2="1">
              <stop offset="0" stopColor="#B9DFFF" stopOpacity="0.1" />
              <stop offset="0.55" stopColor="#E3DCFF" stopOpacity="0.5" />
              <stop offset="1" stopColor="#FF80AE" stopOpacity="0" />
            </linearGradient>
          </defs>
        </svg>
      </div>

      <div className="container hero__inner">
        <div className="hero__copy">
          <div className="hero__eyebrow hero-enter" style={{ '--enter-delay': '80ms' } as CSSProperties}>
            <span className="hero__eyebrow-dot" aria-hidden="true" />
            <span>Android · 开源 · 持续更新</span>
            <span className="hero__eyebrow-sep" aria-hidden="true" />
            <span className="hero__eyebrow-mit">MIT</span>
          </div>

          <h1 className="hero__title hero-enter" style={{ '--enter-delay': '150ms' } as CSSProperties}>
            MikuMiku<span className="hero__title-star" aria-hidden="true">✦</span>
          </h1>

          <p className="hero__tagline hero-enter" style={{ '--enter-delay': '260ms' } as CSSProperties}>
            听见喜欢，<span>发现更多。</span>
          </p>

          <p className="hero__sub hero-enter" style={{ '--enter-delay': '360ms' } as CSSProperties}>
            从一首喜欢的歌开始，探索音乐、视频、阅读与更多属于你的数字世界。
          </p>

          <div className="hero__actions hero-enter" style={{ '--enter-delay': '460ms' } as CSSProperties}>
            {hasValidRelease && activeTarget ? (
              <a
                className="btn btn-primary btn-lg hero__download"
                href={activeTarget.line.url}
                onClick={notifyDownloadTriggered}
                aria-label={`下载 Android 版（${activeTarget.edition.label} · 当前线路：${activeTarget.line.name}）`}
                title={`当前线路：${activeTarget.line.name}`}
                {...EXTERNAL_LINK_PROPS}
              >
                <ArrowDown size={18} aria-hidden="true" />
                下载 Android 版
              </a>
            ) : (
              <button type="button" className="btn btn-primary btn-lg hero__download" disabled>
                暂未发布
              </button>
            )}
            <button type="button" className="btn btn-outline btn-lg" onClick={() => scrollToId('features')}>
              探索功能
              <ArrowRight size={17} aria-hidden="true" />
            </button>
            <a className="hero__github-link" href={site.repo.url} {...EXTERNAL_LINK_PROPS}>
              <Github size={17} aria-hidden="true" />
              GitHub 开源项目
            </a>
          </div>

          {metaItems.length > 0 && (
            <dl className="hero__meta hero-enter" style={{ '--enter-delay': '560ms' } as CSSProperties}>
              {metaItems.map((item) => (
                <div key={item.label} className="hero__meta-item">
                  <dt>{item.label}</dt>
                  <dd>{item.value}</dd>
                </div>
              ))}
            </dl>
          )}

          <button
            type="button"
            className="hero__scroll-hint hero-enter"
            style={{ '--enter-delay': '760ms' } as CSSProperties}
            onClick={() => scrollToId('features')}
            aria-label="向下滚动查看核心功能"
          >
            <span className="hero__scroll-line" aria-hidden="true" />
            向下滚动，听见更多
          </button>
        </div>

        <div
          className="hero__visual hero-enter-visual"
          ref={visualRef}
          onPointerMove={handlePointerMove}
          onPointerLeave={handlePointerLeave}
          data-playing={playing}
        >
          <div className="hero__visual-glow hero__visual-glow--pink" aria-hidden="true" />
          <div className="hero__visual-glow hero__visual-glow--ice" aria-hidden="true" />
          <div className="hero__orbit hero__orbit--one" aria-hidden="true" />
          <div className="hero__orbit hero__orbit--two" aria-hidden="true" />

          {/* 漂浮音符与星光 */}
          <span className="hero__float hero__float--note1" aria-hidden="true">
            <Music2 size={22} />
          </span>
          <span className="hero__float hero__float--note2" aria-hidden="true">
            <Music4 size={18} />
          </span>
          <span className="hero__float hero__float--note3" aria-hidden="true">
            <Music2 size={16} />
          </span>
          <span className="hero__float hero__float--star1" aria-hidden="true">
            <Star size={15} fill="currentColor" />
          </span>
          <span className="hero__float hero__float--star2" aria-hidden="true">
            <Sparkles size={18} />
          </span>
          <span className="hero__petal hero__petal--1" aria-hidden="true" />
          <span className="hero__petal hero__petal--2" aria-hidden="true" />
          <span className="hero__petal hero__petal--3" aria-hidden="true" />

          {/* 站娘：使用官方开屏立绘裁切，只做整体视差，不拉伸五官与身体 */}
          <div className="hero__mascot-layer">
            <img
              className="hero__mascot"
              src="/mascot/miku-hero.webp"
              width={1075}
              height={1774}
              alt="MikuMiku 站娘：银白高马尾、冰蓝羽翼发饰与长笛，穿着白色与冰蓝色服装"
              decoding="async"
              draggable={false}
            />
          </div>

          {/* 3D 手机模型 */}
          <div className="hero__phone-layer">
            <div className="hero-phone">
              <div className="hero-phone__frame">
                <div className="hero-phone__notch" aria-hidden="true" />
                <div className="hero-phone__screen">
                  <div className="hp-status" aria-hidden="true">
                    <span>9:41</span>
                    <span className="hp-status__icons">
                      <Signal size={9} />
                      <Wifi size={9} />
                      <BatteryFull size={12} />
                    </span>
                  </div>
                  <div className="hp-head">
                    <div className="hp-brand">
                      <img src="/icons/app-icon.png" width={20} height={20} alt="" />
                      <span>MikuMiku</span>
                    </div>
                    <div className="hp-head__actions" aria-hidden="true">
                      <Search size={12} />
                      <span className="hp-avatar">M</span>
                    </div>
                  </div>
                  <div className="hp-greeting">
                    <p>下午好，今天想听点什么？</p>
                    <h3>发现你的下一首喜欢</h3>
                  </div>
                  <div className="hp-hero-card">
                    <div className="hp-hero-card__art" aria-hidden="true">
                      <span className="hp-disc" />
                      <span className="hp-disc hp-disc--two" />
                      <Music2 size={14} />
                    </div>
                    <div className="hp-hero-card__body">
                      <span className="hp-chip">Daily 24</span>
                      <strong>每日推荐 24 首</strong>
                      <small>红心画像与热歌精选</small>
                    </div>
                    <button
                      type="button"
                      className="hp-hero-card__play"
                      onClick={() => setPlaying((v) => !v)}
                      aria-label={playing ? '暂停首页演示播放' : '播放首页演示音乐'}
                      aria-pressed={playing}
                    >
                      {playing ? <Pause size={13} fill="currentColor" /> : <Play size={13} fill="currentColor" />}
                    </button>
                  </div>
                  <div className="hp-section-title">
                    <span>为你推荐</span>
                    <small>换一批</small>
                  </div>
                  <div className="hp-covers" aria-hidden="true">
                    {HERO_TRACKS.map((t) => (
                      <div className="hp-cover" key={t.title}>
                        <div
                          className={`hp-cover__art hp-cover__art--${t.shape}`}
                          style={{ '--c-from': t.from, '--c-to': t.to } as CSSProperties}
                        >
                          <span className="hp-cover__disc" />
                          <span className="hp-cover__spark" />
                        </div>
                        <span>{t.title}</span>
                      </div>
                    ))}
                  </div>
                  <div className="hp-mini-player">
                    <div className="hp-mini-player__cover" aria-hidden="true">
                      <span />
                    </div>
                    <div className="hp-mini-player__meta">
                      <strong>春岚来信</strong>
                      <small>MikuMiku 演示音轨</small>
                      <div className="hp-mini-player__progress">
                        <span className={playing ? 'is-playing' : ''} />
                      </div>
                    </div>
                    <div className={`hp-eq ${playing ? 'is-playing' : ''}`} aria-hidden="true">
                      <i />
                      <i />
                      <i />
                      <i />
                    </div>
                    <button
                      type="button"
                      className="hp-mini-player__btn"
                      onClick={() => setPlaying((v) => !v)}
                      aria-label={playing ? '暂停演示播放' : '播放演示音乐'}
                      aria-pressed={playing}
                    >
                      {playing ? <Pause size={11} fill="currentColor" /> : <Play size={11} fill="currentColor" />}
                    </button>
                  </div>
                  <div className="hp-nav" aria-hidden="true">
                    <span className="is-active">
                      <Home size={12} />
                      首页
                    </span>
                    <span>
                      <Tv size={12} />
                      小电视
                    </span>
                    <span>
                      <BookOpen size={12} />
                      常恒
                    </span>
                    <span>
                      <User size={12} />
                      我的
                    </span>
                  </div>
                </div>
              </div>
              <div className="hero-phone__glare" aria-hidden="true" />
            </div>
          </div>

          {/* 浮动播放胶囊 */}
          <div className="hero__capsule">
            <div className="hero__capsule-cover" aria-hidden="true">
              <span />
            </div>
            <div className="hero__capsule-text">
              <strong>春岚来信</strong>
              <small>{playing ? '正在播放 · 演示' : '已暂停 · 点击播放'}</small>
            </div>
            <div className={`hero__capsule-eq ${playing ? 'is-playing' : ''}`} aria-hidden="true">
              <i />
              <i />
              <i />
              <i />
            </div>
            <button
              type="button"
              className="hero__capsule-play"
              onClick={() => setPlaying((v) => !v)}
              aria-label={playing ? '暂停播放' : '播放春岚来信演示'}
              aria-pressed={playing}
            >
              {playing ? <Pause size={14} fill="currentColor" /> : <Play size={14} fill="currentColor" />}
            </button>
          </div>

          {/* 浮动收藏按钮 */}
          <div className="hero__like-wrap">
            <button
              type="button"
              className={`hero__like ${liked ? 'is-liked' : ''}`.trim()}
              onClick={toggleLike}
              aria-pressed={liked}
              aria-label={liked ? '取消收藏演示歌曲' : '收藏演示歌曲'}
            >
              <Heart size={17} fill={liked ? 'currentColor' : 'none'} />
              <span>{liked ? '已收藏' : '收藏'}</span>
            </button>
            {burstKey > 0 && (
              <div className="hero__like-burst" key={burstKey} aria-hidden="true">
                {Array.from({ length: 7 }).map((_, i) => (
                  <span key={i} style={{ '--i': i } as CSSProperties}>
                    <Heart size={12} fill="currentColor" />
                  </span>
                ))}
              </div>
            )}
          </div>

          {/* 小电视吉祥物 */}
          <div className="hero__tv">
            <div className="hero__tv-bubble" role="status" aria-live="polite">
              <span>{TV_MESSAGES[expression]}</span>
              <small>点小电视换表情 · 当前：{tvExpressionLabel(expression)}</small>
            </div>
            <TvMascot
              size={104}
              expression={expression}
              interactive
              onCycle={(next) => setExpression(next)}
            />
          </div>
        </div>
      </div>
    </section>
  )
}
