import {
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
  type CSSProperties,
} from 'react'
import {
  ArrowLeft,
  BatteryFull,
  Check,
  ChevronRight,
  ExternalLink,
  Gauge,
  Headphones,
  Heart,
  Maximize2,
  MessageCircle,
  Minimize2,
  Pause,
  Play,
  Plus,
  Radio,
  RectangleHorizontal,
  Search,
  Signal,
  SlidersHorizontal,
  Subtitles,
  Users,
  Wifi,
  X,
} from 'lucide-react'
import { demoVideos, videoCategories, liveRooms, kazumiFacts, type DemoVideo } from '../data/media'
import { useDemoActive } from '../hooks/useInView'
import { useHorizontalSwipe } from '../hooks/useSwipe'
import { formatTime } from '../utils/format'
import { EXTERNAL_LINK_PROPS } from '../utils/url'

type Tab = 'video' | 'live' | 'anime'
type LivePlatform = 'bilibili' | 'twitch'
type LiveSubTab = 'chat' | 'profile' | 'related'

const TABS: { id: Tab; label: string; sub: string }[] = [
  { id: 'video', label: '小电视', sub: 'B站 · A站 · YouTube' },
  { id: 'live', label: '直播', sub: '6 大平台聚合' },
  { id: 'anime', label: '追番', sub: 'Kazumi 联动' },
]

const ASPECTS = ['适应', '铺满', '16:9', '4:3'] as const
const QUALITIES = ['1080P', '720P', '480P'] as const
const SPEEDS = [1, 1.25, 1.5, 2] as const
const VIDEO_DURATION = 204

const INFO: Record<Tab, { eyebrow: string; title: string; desc: string; points: string[]; note: string }> = {
  video: {
    eyebrow: '小电视视频空间',
    title: '把想看的视频，放进小电视的二楼。',
    desc: '单列大图推荐流融合 B 站与 AcFun（A 站），底部配备白色磨砂悬浮导航栏，外网环境自动开启 YouTube 与 Twitch 全屏网页端频道。',
    points: [
      '单列大图流支持每条横排 15 条同类型视频左右滑动切换（中间主推 + 左右各 7 条同类）与竖屏刷视频模式。',
      'B 站与 A 站合流推荐（A 站清晰标注红色标签），外网/代理环境自动切换海外高速镜像 CDN 与 WebP 封面压缩。',
      '原生 Media3 播放页：HEVC/1080P 清晰度切换、倍速、5 档画面比例与可调实时弹幕。',
      '一键「仅听音频」，把视频收进音乐播放胶囊；底部磨砂导航栏一键直达直播、追番、Twitch 与 YouTube。',
    ],
    note: '演示使用本地样例画面与弹幕，不加载真实视频流；点击卡片、弹幕、倍速、横屏与仅听音频均可操作。',
  },
  live: {
    eyebrow: '6 平台直播聚合',
    title: '把直播间，也放进同一个应用。',
    desc: '顶部缩放轮播卡片自由切换哔哩哔哩、虎牙、斗鱼、AcFun、YouTube 与 Twitch 六大直播平台（大陆直连网络自动隐藏海外平台）。',
    points: [
      '国内 4 平台：B 站、虎牙、斗鱼（自动优先蓝光 4M/原画）、AcFun（蓝光 8M）免配置聚合，支持账号登录同步关注。',
      '海外 2 平台：YouTube 直播与 Twitch 直播在外网环境下自动解锁，原生全屏适配与账号 Cookie 共享。',
      '双列直播卡片 + 顶部关注主播横向头像条，支持统一搜索、本地关注与观看历史。',
      '实际直播内容、清晰度与可用性受网络环境、地区与平台服务影响。',
    ],
    note: '直播卡片、聊天消息与关注状态均为本地演示数据；MikuMiku 与上述平台不存在官方合作或背书关系。',
  },
  anime: {
    eyebrow: '追番联动',
    title: '追番，交给独立的 Kazumi。',
    desc: 'MikuMiku 不重复造一个追番轮子，而是与 Predidit 的独立开源应用 Kazumi 联动。',
    points: [
      '完整版随包附带未经修改的官方原版 Kazumi 2.5.0 安装包，校验签名后由你确认安装。',
      '轻量版不附带安装包，首次使用会引导前往 Kazumi 官方 Releases 下载。',
      'Kazumi 拥有独立包名、独立签名、独立存储与独立更新机制，可随时卸载。',
      'Kazumi 采用 GPL-3.0 许可证，是独立开源项目，并非 MikuMiku 自主开发的功能。',
    ],
    note: '追番能力由关联应用 Kazumi 提供，可能需要额外安装；MikuMiku 保留关联应用自身的播放与内容能力。',
  },
}

const BILI_COLORS = { accent: '#fb7299', accentSoft: '#ffe8f0', accentStrong: '#e25687' }
const TWITCH_COLORS = { accent: '#9146ff', accentSoft: '#f0e9ff', accentStrong: '#7b32e8' }

function danmakuItems(video: DemoVideo) {
  const base = video.danmaku.length ? video.danmaku : ['演示弹幕', '画面好舒服', '支持一下']
  return [...base, ...base.slice(0, 2), ...base.slice(1, 3)]
}

function DanmakuLayer({
  video,
  playing,
  enabled,
  opacity,
  speed,
  className = '',
}: {
  video: DemoVideo
  playing: boolean
  enabled: boolean
  opacity: number
  speed: number
  className?: string
}) {
  if (!enabled) return null
  const items = danmakuItems(video)
  return (
    <div
      className={`vl-danmaku ${playing ? '' : 'is-paused'} ${className}`.trim()}
      style={{ '--dm-opacity': opacity } as CSSProperties}
      aria-hidden="true"
    >
      {items.map((text, i) => (
        <span
          key={`${text}-${i}`}
          style={
            {
              top: `${10 + ((i * 23) % 68)}%`,
              animationDuration: `${((9 + (i % 3) * 2.6) / speed).toFixed(2)}s`,
              animationDelay: `${(-((i * 2.9) % 14)).toFixed(2)}s`,
            } as CSSProperties
          }
        >
          {text}
        </span>
      ))}
    </div>
  )
}

function SceneArt({ video }: { video: DemoVideo }) {
  return (
    <div
      className={`vl-scene vl-scene--${video.art.motif}`}
      style={
        {
          '--scene-from': video.art.from,
          '--scene-to': video.art.to,
          '--scene-ink': video.art.ink,
        } as CSSProperties
      }
    >
      <span className="vl-scene__orb" />
      <span className="vl-scene__orb vl-scene__orb--two" />
      <span className="vl-scene__bar" />
      <span className="vl-scene__ring" />
      <div className="vl-scene__text">
        <span className="vl-scene__tag">视频演示画面 · 静音</span>
        <strong>{video.title}</strong>
        <small>{video.author}</small>
      </div>
    </div>
  )
}

export function VideoLiveDemo() {
  const rootRef = useRef<HTMLDivElement>(null)
  const active = useDemoActive(rootRef, 0.04)
  const [tab, setTab] = useState<Tab>('video')

  // 视频状态
  const [videoCat, setVideoCat] = useState<DemoVideo['category']>('主页')
  const [videoView, setVideoView] = useState<'feed' | 'player'>('feed')
  const [videoId, setVideoId] = useState('v1')
  const [playing, setPlaying] = useState(false)
  const [time, setTime] = useState(24)
  const [danmakuOn, setDanmakuOn] = useState(true)
  const [danmakuPanel, setDanmakuPanel] = useState(false)
  const [danmakuOpacity, setDanmakuOpacity] = useState(0.86)
  const [danmakuSpeed, setDanmakuSpeed] = useState(1)
  const [speedIdx, setSpeedIdx] = useState(0)
  const [qualityIdx, setQualityIdx] = useState(0)
  const [aspectIdx, setAspectIdx] = useState(0)
  const [audioOnly, setAudioOnly] = useState(false)
  const [cinema, setCinema] = useState(false)

  // 直播状态
  const [livePlatform, setLivePlatform] = useState<LivePlatform>('bilibili')
  const [liveQuery, setLiveQuery] = useState('')
  const [liveTag, setLiveTag] = useState('全部')
  const [liveRoomId, setLiveRoomId] = useState<string | null>(null)
  const [liveSubTab, setLiveSubTab] = useState<LiveSubTab>('chat')
  const [followed, setFollowed] = useState<Set<string>>(new Set())
  const [chatLog, setChatLog] = useState<{ uid: number; user: string; text: string; color: string }[]>([])
  const chatBoxRef = useRef<HTMLDivElement>(null)

  const video = useMemo(() => demoVideos.find((v) => v.id === videoId) ?? demoVideos[0], [videoId])
  const filteredVideos = useMemo(
    () => (videoCat === '主页' ? demoVideos : demoVideos.filter((v) => v.category === videoCat)),
    [videoCat],
  )
  const liveRoom = useMemo(() => liveRooms.find((r) => r.id === liveRoomId) ?? null, [liveRoomId])
  const platformRooms = useMemo(() => liveRooms.filter((r) => r.platform === livePlatform), [livePlatform])
  const platformTags = useMemo(() => ['全部', ...Array.from(new Set(platformRooms.map((r) => r.tag)))], [platformRooms])
  const filteredRooms = useMemo(() => {
    const q = liveQuery.trim().toLowerCase()
    return platformRooms.filter((r) => {
      const tagOk = liveTag === '全部' || r.tag === liveTag
      const queryOk = !q || `${r.title} ${r.streamer} ${r.category} ${r.tag}`.toLowerCase().includes(q)
      return tagOk && queryOk
    })
  }, [platformRooms, liveTag, liveQuery])
  const liveColors = livePlatform === 'twitch' ? TWITCH_COLORS : BILI_COLORS

  // 视频模拟播放
  useEffect(() => {
    if (!playing || !active || videoView !== 'player') return
    const timer = window.setInterval(() => {
      setTime((t) => (t + 0.5 >= VIDEO_DURATION ? 0 : t + 0.5))
    }, 500)
    return () => window.clearInterval(timer)
  }, [playing, active, videoView, audioOnly])

  // 横屏时按 Esc 退出
  useEffect(() => {
    if (!cinema) return
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setCinema(false)
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [cinema])

  // 进入直播间时初始化聊天
  useEffect(() => {
    if (!liveRoomId) {
      setChatLog([])
      return
    }
    const room = liveRooms.find((r) => r.id === liveRoomId)
    if (!room) return
    setChatLog(room.chat.slice(0, 2).map((m, i) => ({ ...m, uid: i })))
  }, [liveRoomId])

  // 模拟实时聊天
  useEffect(() => {
    if (!liveRoom || liveSubTab !== 'chat' || !active) return
    const timer = window.setInterval(() => {
      setChatLog((prev) => {
        const next = liveRoom.chat[prev.length % liveRoom.chat.length]
        const item = { ...next, uid: prev.length ? prev[prev.length - 1].uid + 1 : 0 }
        return [...prev.slice(-26), item]
      })
    }, 2400)
    return () => window.clearInterval(timer)
  }, [liveRoom, liveSubTab, active])

  useEffect(() => {
    if (liveSubTab !== 'chat') return
    const el = chatBoxRef.current
    if (el) el.scrollTop = el.scrollHeight
  }, [chatLog, liveSubTab])

  const selectTab = useCallback((next: Tab) => {
    setTab(next)
    setVideoView('feed')
    setPlaying(false)
    setCinema(false)
    setAudioOnly(false)
    setDanmakuPanel(false)
    setLiveRoomId(null)
    setLiveSubTab('chat')
    setLiveQuery('')
    setLiveTag('全部')
  }, [])

  const swipe = useHorizontalSwipe(
    () => {
      const idx = TABS.findIndex((t) => t.id === tab)
      selectTab(TABS[(idx + 1) % TABS.length].id)
    },
    () => {
      const idx = TABS.findIndex((t) => t.id === tab)
      selectTab(TABS[(idx - 1 + TABS.length) % TABS.length].id)
    },
    { threshold: 46, ignoreSelector: 'button, a, input, select, textarea, [data-no-swipe], .vl-stage, .vl-live-stage' },
  )

  function openVideo(id: string) {
    setVideoId(id)
    setVideoView('player')
    setTime(0)
    setPlaying(true)
    setAudioOnly(false)
    setDanmakuPanel(false)
    setDanmakuOn(true)
    setSpeedIdx(0)
    setQualityIdx(0)
    setAspectIdx(0)
  }

  function closeVideo() {
    setPlaying(false)
    setVideoView('feed')
    setCinema(false)
    setAudioOnly(false)
    setDanmakuPanel(false)
  }

  function switchVideo(step: number) {
    const idx = demoVideos.findIndex((v) => v.id === videoId)
    const next = demoVideos[(idx + step + demoVideos.length) % demoVideos.length]
    setVideoId(next.id)
    setTime(0)
  }

  function switchPlatform(p: LivePlatform) {
    setLivePlatform(p)
    setLiveRoomId(null)
    setLiveSubTab('chat')
    setLiveQuery('')
    setLiveTag('全部')
  }

  function toggleFollow(id: string) {
    setFollowed((prev) => {
      const next = new Set(prev)
      if (next.has(id)) next.delete(id)
      else next.add(id)
      return next
    })
  }

  function renderProgress(extraClass = '') {
    return (
      <input
        type="range"
        className={`vl-range ${extraClass}`.trim()}
        min={0}
        max={VIDEO_DURATION}
        step={0.5}
        value={time}
        onChange={(e) => setTime(Number(e.target.value))}
        aria-label="视频播放进度"
        style={{ '--fill': `${(time / VIDEO_DURATION) * 100}%` } as CSSProperties}
      />
    )
  }

  function renderVideoTools(compact = false) {
    return (
      <div className={`vl-tools ${compact ? 'vl-tools--compact' : ''}`.trim()}>
        <button type="button" className="vl-tool" onClick={() => setSpeedIdx((i) => (i + 1) % SPEEDS.length)} aria-label="切换播放倍速">
          <Gauge size={13} aria-hidden="true" />
          {SPEEDS[speedIdx]}x
        </button>
        <button type="button" className="vl-tool" onClick={() => setQualityIdx((i) => (i + 1) % QUALITIES.length)} aria-label="切换清晰度">
          <span className="vl-tool__glyph" aria-hidden="true">HD</span>
          {QUALITIES[qualityIdx]}
        </button>
        <button type="button" className="vl-tool" onClick={() => setAspectIdx((i) => (i + 1) % ASPECTS.length)} aria-label="切换画面比例">
          <RectangleHorizontal size={13} aria-hidden="true" />
          {ASPECTS[aspectIdx]}
        </button>
        <button
          type="button"
          className={`vl-tool ${danmakuOn ? 'is-on' : ''}`.trim()}
          onClick={() => setDanmakuOn((v) => !v)}
          aria-pressed={danmakuOn}
        >
          <Subtitles size={13} aria-hidden="true" />
          弹幕{danmakuOn ? '开' : '关'}
        </button>
        <button
          type="button"
          className={`vl-tool ${danmakuPanel ? 'is-active' : ''}`.trim()}
          onClick={() => setDanmakuPanel((v) => !v)}
          aria-expanded={danmakuPanel}
        >
          <SlidersHorizontal size={13} aria-hidden="true" />
          调节
        </button>
        <button
          type="button"
          className={`vl-tool ${audioOnly ? 'is-on' : ''}`.trim()}
          onClick={() => {
            setAudioOnly((v) => !v)
            setCinema(false)
          }}
        >
          <Headphones size={13} aria-hidden="true" />
          {audioOnly ? '返回视频' : '仅听音频'}
        </button>
      </div>
    )
  }

  function renderDanmakuPanel() {
    if (!danmakuPanel) return null
    return (
      <div className="vl-dm-panel" role="group" aria-label="弹幕设置演示">
        <div className="vl-dm-panel__head">
          <strong>弹幕设置</strong>
          <button type="button" className="vl-mini-x" onClick={() => setDanmakuPanel(false)} aria-label="关闭弹幕设置">
            <X size={14} />
          </button>
        </div>
        <label className="vl-dm-row">
          <span>不透明度</span>
          <input
            type="range"
            min={0.25}
            max={1}
            step={0.05}
            value={danmakuOpacity}
            onChange={(e) => setDanmakuOpacity(Number(e.target.value))}
            aria-label="弹幕不透明度"
          />
          <em>{Math.round(danmakuOpacity * 100)}%</em>
        </label>
        <label className="vl-dm-row">
          <span>滚动速度</span>
          <input
            type="range"
            min={0.5}
            max={2}
            step={0.25}
            value={danmakuSpeed}
            onChange={(e) => setDanmakuSpeed(Number(e.target.value))}
            aria-label="弹幕滚动速度"
          />
          <em>{danmakuSpeed.toFixed(2)}x</em>
        </label>
        <small>演示：真实应用中还支持显示区域与字体大小调节。</small>
      </div>
    )
  }

  const info = INFO[tab]

  return (
    <div className={`vl-demo vl-demo--${tab}`.trim()} ref={rootRef} data-active={active}>
      <div className="vl-tabs" role="tablist" aria-label="视频、直播与追番演示切换">
        {TABS.map((t) => (
          <button
            key={t.id}
            type="button"
            role="tab"
            id={`vl-tab-${t.id}`}
            aria-selected={tab === t.id}
            aria-controls="vl-phone-panel"
            className={`vl-tab ${tab === t.id ? 'is-active' : ''}`.trim()}
            onClick={() => selectTab(t.id)}
          >
            <strong>{t.label}</strong>
            <small>{t.sub}</small>
          </button>
        ))}
      </div>

      <div className="vl-body">
        <div className="vl-phone-wrap">
          <div
            className={`vl-phone vl-phone--${tab} ${tab === 'live' ? `vl-phone--${livePlatform}` : ''}`.trim()}
            id="vl-phone-panel"
            role="tabpanel"
            aria-labelledby={`vl-tab-${tab}`}
            {...swipe}
          >
            <div className="vl-phone__frame">
              <div className="vl-phone__notch" aria-hidden="true" />
              <div className="vl-phone__screen">
                <div className="vl-status" aria-hidden="true">
                  <span>9:41</span>
                  <span className="vl-status__icons">
                    <Signal size={9} />
                    <Wifi size={9} />
                    <BatteryFull size={12} />
                  </span>
                </div>

                {/* ---------------- 小电视 ---------------- */}
                {tab === 'video' && videoView === 'feed' && (
                  <div className="vl-page vl-video-feed">
                    <div className="vl-page__head">
                      <div>
                        <span className="vl-eyebrow">小电视</span>
                        <strong>今天看点什么</strong>
                      </div>
                      <span className="vl-head-badge">静音演示</span>
                    </div>
                    <div className="vl-chips" role="tablist" aria-label="视频分区">
                      {videoCategories.map((c) => (
                        <button
                          key={c}
                          type="button"
                          role="tab"
                          aria-selected={videoCat === c}
                          className={`vl-chip ${videoCat === c ? 'is-active' : ''}`.trim()}
                          onClick={() => setVideoCat(c)}
                        >
                          {c}
                        </button>
                      ))}
                    </div>
                    <div className="vl-video-list">
                      {filteredVideos.map((v, idx) => (
                        <button
                          key={v.id}
                          type="button"
                          className={`vl-video-card ${idx === 0 ? 'vl-video-card--hero' : ''}`.trim()}
                          onClick={() => openVideo(v.id)}
                          aria-label={`播放演示视频：${v.title}`}
                        >
                          <span className="vl-video-card__cover">
                            <SceneArt video={v} />
                            <span className="vl-video-card__dur">{v.duration}</span>
                            <span className="vl-video-card__play" aria-hidden="true">
                              <Play size={idx === 0 ? 18 : 13} fill="currentColor" />
                            </span>
                          </span>
                          <span className="vl-video-card__meta">
                            <strong>{v.title}</strong>
                            <small>
                              {v.author} · {v.views} 播放
                            </small>
                          </span>
                        </button>
                      ))}
                    </div>
                    <p className="vl-page__note">本地演示画面与弹幕，不加载真实视频流。</p>
                  </div>
                )}

                {tab === 'video' && videoView === 'player' && (
                  <div className="vl-page vl-player-page">
                    <div className="vl-player-bar">
                      <button type="button" className="vl-back" onClick={closeVideo} aria-label="返回视频列表">
                        <ArrowLeft size={17} />
                      </button>
                      <div className="vl-player-bar__title">
                        <strong>{video.title}</strong>
                        <small>{video.author} · 静音演示</small>
                      </div>
                      <span className="vl-live-dot">演示</span>
                    </div>

                    {audioOnly ? (
                      <div className="vl-audio-mode">
                        <div className="vl-audio-mode__art">
                          <SceneArt video={video} />
                        </div>
                        <span className="vl-audio-mode__tag">
                          <Headphones size={13} aria-hidden="true" />
                          仅听音频模式
                        </span>
                        <h4>{video.title}</h4>
                        <p>{video.author} · 视频画面已收起，播放状态保留</p>
                        {renderProgress()}
                        <div className="vl-audio-mode__times">
                          <span>{formatTime(time)}</span>
                          <span>{formatTime(VIDEO_DURATION)}</span>
                        </div>
                        <div className="vl-audio-mode__controls">
                          <button type="button" className="vl-round-btn" onClick={() => switchVideo(-1)} aria-label="上一条音频">
                            <ArrowLeft size={16} />
                          </button>
                          <button type="button" className="vl-round-btn vl-round-btn--play" onClick={() => setPlaying((v) => !v)} aria-label={playing ? '暂停' : '播放'}>
                            {playing ? <Pause size={18} fill="currentColor" /> : <Play size={18} fill="currentColor" />}
                          </button>
                          <button type="button" className="vl-round-btn" onClick={() => switchVideo(1)} aria-label="下一条音频">
                            <ChevronRight size={17} />
                          </button>
                        </div>
                        <div className={`vl-audio-wave ${playing ? 'is-playing' : ''}`.trim()} aria-hidden="true">
                          {Array.from({ length: 22 }).map((_, i) => (
                            <i key={i} style={{ height: `${10 + ((i * 11) % 24)}px` }} />
                          ))}
                        </div>
                        {renderVideoTools()}
                        {renderDanmakuPanel()}
                        <p className="vl-page__note">演示：真实应用会将音频交给音乐播放器与音乐胶囊继续播放。</p>
                      </div>
                    ) : (
                      <>
                        <div className={`vl-stage vl-aspect--${aspectIdx}`}>
                          <SceneArt video={video} />
                          <DanmakuLayer
                            video={video}
                            playing={playing}
                            enabled={danmakuOn}
                            opacity={danmakuOpacity}
                            speed={danmakuSpeed}
                          />
                          <div className="vl-stage__top">
                            <span className="vl-stage__badge">小电视 · {QUALITIES[qualityIdx]} · {SPEEDS[speedIdx]}x</span>
                            <button type="button" className="vl-stage__cinema" onClick={() => setCinema(true)} aria-label="横屏展开播放器">
                              <Maximize2 size={13} />
                              横屏
                            </button>
                          </div>
                          <button
                            type="button"
                            className="vl-stage__play"
                            onClick={() => setPlaying((v) => !v)}
                            aria-label={playing ? '暂停视频演示' : '播放视频演示'}
                          >
                            {playing ? <Pause size={20} fill="currentColor" /> : <Play size={20} fill="currentColor" />}
                          </button>
                          <div className="vl-stage__bottom">
                            <button type="button" className="vl-stage__mini-play" onClick={() => setPlaying((v) => !v)} aria-label={playing ? '暂停' : '播放'}>
                              {playing ? <Pause size={13} fill="currentColor" /> : <Play size={13} fill="currentColor" />}
                            </button>
                            <span className="vl-stage__time">{formatTime(time)}</span>
                            {renderProgress('vl-range--overlay')}
                            <span className="vl-stage__time">{formatTime(VIDEO_DURATION)}</span>
                          </div>
                        </div>
                        {renderVideoTools()}
                        {renderDanmakuPanel()}
                        <p className="vl-page__note">
                          点击画面中央播放 / 暂停；弹幕、倍速、清晰度、比例与仅听音频均可实际操作。演示为静音模拟。
                        </p>
                      </>
                    )}
                  </div>
                )}

                {/* ---------------- 直播 ---------------- */}
                {tab === 'live' && !liveRoom && (
                  <div className="vl-page vl-live-feed" style={{ '--live-accent': liveColors.accent, '--live-accent-soft': liveColors.accentSoft, '--live-accent-strong': liveColors.accentStrong } as CSSProperties}>
                    <div className="vl-page__head">
                      <div>
                        <span className="vl-eyebrow">直播</span>
                        <strong>正在发生</strong>
                      </div>
                      <div className="vl-platform-switch" role="group" aria-label="直播平台">
                        <button
                          type="button"
                          className={livePlatform === 'bilibili' ? 'is-active' : ''}
                          onClick={() => switchPlatform('bilibili')}
                          aria-pressed={livePlatform === 'bilibili'}
                        >
                          哔哩哔哩
                        </button>
                        <button
                          type="button"
                          className={livePlatform === 'twitch' ? 'is-active' : ''}
                          onClick={() => switchPlatform('twitch')}
                          aria-pressed={livePlatform === 'twitch'}
                        >
                          Twitch
                        </button>
                      </div>
                    </div>

                    <label className="vl-search">
                      <Search size={14} aria-hidden="true" />
                      <input
                        type="search"
                        value={liveQuery}
                        onChange={(e) => setLiveQuery(e.target.value)}
                        placeholder="搜索主播、分区或标题"
                        aria-label="搜索演示直播间"
                      />
                      {liveQuery && (
                        <button type="button" onClick={() => setLiveQuery('')} aria-label="清空搜索">
                          <X size={13} />
                        </button>
                      )}
                    </label>

                    <div className="vl-chips" role="tablist" aria-label="直播分类">
                      {platformTags.map((tag) => (
                        <button
                          key={tag}
                          type="button"
                          role="tab"
                          aria-selected={liveTag === tag}
                          className={`vl-chip ${liveTag === tag ? 'is-active' : ''}`.trim()}
                          onClick={() => setLiveTag(tag)}
                        >
                          {tag}
                        </button>
                      ))}
                    </div>

                    <div className="vl-live-meta">
                      <span>
                        <Radio size={12} aria-hidden="true" />
                        {filteredRooms.length} 个演示直播间
                      </span>
                      <span>
                        <Heart size={12} aria-hidden="true" />
                        已关注 {followed.size} 位主播
                      </span>
                    </div>

                    {filteredRooms.length === 0 ? (
                      <div className="vl-empty">
                        <p>没有找到匹配的演示直播间。</p>
                        <button
                          type="button"
                          className="btn btn-outline btn-sm"
                          onClick={() => {
                            setLiveQuery('')
                            setLiveTag('全部')
                          }}
                        >
                          清除筛选
                        </button>
                      </div>
                    ) : (
                      <div className="vl-live-grid">
                        {filteredRooms.map((room) => {
                          const isFollowed = followed.has(room.id)
                          return (
                            <button
                              key={room.id}
                              type="button"
                              className="vl-live-card"
                              onClick={() => {
                                setLiveRoomId(room.id)
                                setLiveSubTab('chat')
                              }}
                              aria-label={`进入演示直播间：${room.title}`}
                            >
                              <span
                                className="vl-live-card__cover"
                                style={{ background: `linear-gradient(135deg, ${room.art.from}, ${room.art.to})` }}
                              >
                                <span className="vl-live-card__badge">
                                  <i aria-hidden="true" />
                                  LIVE
                                </span>
                                <span className="vl-live-card__viewers">{room.viewers}</span>
                                <span className="vl-live-card__shape" aria-hidden="true" />
                                {isFollowed && <span className="vl-live-card__followed">已关注</span>}
                              </span>
                              <span className="vl-live-card__title">{room.title}</span>
                              <span className="vl-live-card__host">
                                <i style={{ background: room.art.ink }} aria-hidden="true" />
                                {room.streamer} · {room.category}
                              </span>
                            </button>
                          )
                        })}
                      </div>
                    )}
                    <p className="vl-page__note">演示卡片与聊天均为本地样例；Twitch 聚合服务在 v1.4.0 中提供。</p>
                  </div>
                )}

                {tab === 'live' && liveRoom && (
                  <div className="vl-page vl-live-room" style={{ '--live-accent': liveColors.accent, '--live-accent-soft': liveColors.accentSoft, '--live-accent-strong': liveColors.accentStrong } as CSSProperties}>
                    <div className="vl-player-bar">
                      <button
                        type="button"
                        className="vl-back"
                        onClick={() => {
                          setLiveRoomId(null)
                          setLiveSubTab('chat')
                        }}
                        aria-label="返回直播列表"
                      >
                        <ArrowLeft size={17} />
                      </button>
                      <div className="vl-player-bar__title">
                        <strong>{liveRoom.title}</strong>
                        <small>{livePlatform === 'twitch' ? 'Twitch' : '哔哩哔哩'} · 演示直播间</small>
                      </div>
                      <span className="vl-live-dot">LIVE</span>
                    </div>

                    <div
                      className="vl-live-stage"
                      style={{ background: `linear-gradient(135deg, ${liveRoom.art.from}, ${liveRoom.art.to})` }}
                    >
                      <span className="vl-live-stage__shape" aria-hidden="true" />
                      <span className="vl-live-stage__ring" aria-hidden="true" />
                      <div className="vl-live-stage__top">
                        <span className="vl-live-stage__badge">
                          <i aria-hidden="true" />
                          LIVE
                        </span>
                        <span className="vl-live-stage__viewers">
                          <Users size={12} aria-hidden="true" />
                          {liveRoom.viewers}
                        </span>
                      </div>
                      <div className="vl-live-stage__center">
                        <span>直播画面演示 · 静音</span>
                        <strong>{liveRoom.streamer}</strong>
                        <small>{liveRoom.category}</small>
                      </div>
                      <div className="vl-live-stage__ticker" aria-hidden="true">
                        <span>实时聊天演示连接中</span>
                        <i />
                        <i />
                        <i />
                      </div>
                    </div>

                    <div className="vl-live-host">
                      <span className="vl-live-host__avatar" style={{ background: `linear-gradient(135deg, ${liveRoom.art.from}, ${liveRoom.art.to})` }}>
                        {liveRoom.streamer.slice(0, 1)}
                      </span>
                      <div className="vl-live-host__text">
                        <strong>{liveRoom.streamer}</strong>
                        <small>
                          {liveRoom.category} · {livePlatform === 'twitch' ? 'Twitch' : '哔哩哔哩'}
                        </small>
                      </div>
                      <button
                        type="button"
                        className={`vl-follow ${followed.has(liveRoom.id) ? 'is-followed' : ''}`.trim()}
                        onClick={() => toggleFollow(liveRoom.id)}
                        aria-pressed={followed.has(liveRoom.id)}
                      >
                        {followed.has(liveRoom.id) ? <Check size={13} aria-hidden="true" /> : <Plus size={13} aria-hidden="true" />}
                        {followed.has(liveRoom.id) ? '已关注' : '关注'}
                      </button>
                    </div>

                    <div className="vl-live-subtabs" role="tablist" aria-label="直播间信息">
                      {(
                        [
                          ['chat', '聊天'],
                          ['profile', '主播资料'],
                          ['related', '相关推荐'],
                        ] as [LiveSubTab, string][]
                      ).map(([id, label]) => (
                        <button
                          key={id}
                          type="button"
                          role="tab"
                          aria-selected={liveSubTab === id}
                          className={liveSubTab === id ? 'is-active' : ''}
                          onClick={() => setLiveSubTab(id)}
                        >
                          {label}
                        </button>
                      ))}
                    </div>

                    {liveSubTab === 'chat' && (
                      <div className="vl-chat" ref={chatBoxRef} aria-live="polite" aria-label="实时聊天演示">
                        <div className="vl-chat__system">
                          <MessageCircle size={12} aria-hidden="true" />
                          {livePlatform === 'twitch' ? '匿名只读聊天演示 · 实际支持可选 AI 翻译' : '实时弹幕与聊天演示 · 只读模式'}
                        </div>
                        {chatLog.map((msg) => (
                          <div className="vl-chat__row" key={msg.uid}>
                            <span className="vl-chat__user" style={{ color: msg.color }}>
                              {msg.user}
                            </span>
                            <span className="vl-chat__text">{msg.text}</span>
                          </div>
                        ))}
                      </div>
                    )}

                    {liveSubTab === 'profile' && (
                      <div className="vl-profile">
                        <div className="vl-profile__top">
                          <span className="vl-live-host__avatar vl-live-host__avatar--lg" style={{ background: `linear-gradient(135deg, ${liveRoom.art.from}, ${liveRoom.art.to})` }}>
                            {liveRoom.streamer.slice(0, 1)}
                          </span>
                          <div>
                            <strong>{liveRoom.streamer}</strong>
                            <small>{liveRoom.category}</small>
                            <span className="vl-profile__platform">{livePlatform === 'twitch' ? 'Twitch' : '哔哩哔哩'} · 演示资料</span>
                          </div>
                        </div>
                        <p>这里是主播资料演示。真实应用中可查看主播信息、关注状态，并在「关注」页查看开播状态与观看历史。</p>
                        <div className="vl-profile__stats">
                          <span>
                            <strong>{liveRoom.viewers}</strong>
                            <small>当前观看（演示）</small>
                          </span>
                          <span>
                            <strong>{liveRoom.tag}</strong>
                            <small>直播分区</small>
                          </span>
                          <span>
                            <strong>{followed.has(liveRoom.id) ? '已关注' : '未关注'}</strong>
                            <small>本地关注状态</small>
                          </span>
                        </div>
                      </div>
                    )}

                    {liveSubTab === 'related' && (
                      <div className="vl-related">
                        {platformRooms
                          .filter((r) => r.id !== liveRoom.id)
                          .map((r) => (
                            <button
                              key={r.id}
                              type="button"
                              className="vl-related__row"
                              onClick={() => {
                                setLiveRoomId(r.id)
                                setLiveSubTab('chat')
                              }}
                            >
                              <span className="vl-related__art" style={{ background: `linear-gradient(135deg, ${r.art.from}, ${r.art.to})` }} aria-hidden="true" />
                              <span className="vl-related__text">
                                <strong>{r.title}</strong>
                                <small>
                                  {r.streamer} · {r.viewers}
                                </small>
                              </span>
                              <ChevronRight size={15} aria-hidden="true" />
                            </button>
                          ))}
                      </div>
                    )}
                    <p className="vl-page__note">直播画面、聊天与资料均为本地演示数据，不会连接真实直播间。</p>
                  </div>
                )}

                {/* ---------------- 追番 ---------------- */}
                {tab === 'anime' && (
                  <div className="vl-page vl-anime">
                    <div className="vl-page__head">
                      <div>
                        <span className="vl-eyebrow">追番联动</span>
                        <strong>和 Kazumi 一起</strong>
                      </div>
                      <span className="vl-head-badge">关联应用</span>
                    </div>

                    <div className="vl-kazumi-card">
                      <span className="vl-kazumi-card__logo" aria-hidden="true">K</span>
                      <div className="vl-kazumi-card__text">
                        <strong>Kazumi</strong>
                        <small>独立开源追番应用 · v{kazumiFacts.version}</small>
                      </div>
                      <span className="vl-kazumi-card__tag">GPL-3.0</span>
                    </div>

                    <p className="vl-kazumi-desc">
                      MikuMiku 与 Predidit 开发的独立开源应用 Kazumi 联动，不把追番包装成自研功能。关联应用可能需要额外安装。
                    </p>

                    <ol className="vl-kazumi-steps">
                      <li>
                        <span>01</span>
                        <div>
                          <strong>完整版：随包附带官方原版</strong>
                          <p>首次使用引导校验并安装未经修改的 Kazumi 2.5.0 APK，由你确认系统安装。</p>
                        </div>
                      </li>
                      <li>
                        <span>02</span>
                        <div>
                          <strong>轻量版：前往官方 Releases</strong>
                          <p>轻量版不附带安装包，可直接跳转 Kazumi 官方发布页单独安装。</p>
                        </div>
                      </li>
                      <li>
                        <span>03</span>
                        <div>
                          <strong>独立运行，独立更新</strong>
                          <p>Kazumi 拥有独立包名、签名、存储与更新机制，可随时卸载，不共享账号与密钥。</p>
                        </div>
                      </li>
                    </ol>

                    <div className="vl-schedule" aria-label="追番排期示意">
                      <div className="vl-schedule__head">
                        <span>本周追番 · 排期示意</span>
                        <small>演示数据</small>
                      </div>
                      {[
                        { day: '周一', title: '星屑电车物语', ep: '第 6 话', from: '#FFC2DA', to: '#B9DFFF' },
                        { day: '周三', title: '午后三点的乐团', ep: '第 9 话', from: '#FFE2B8', to: '#FFC7DD' },
                        { day: '周六', title: '蓝色频率', ep: '第 11 话', from: '#B9DFFF', to: '#D7C8FF' },
                      ].map((row) => (
                        <div className="vl-schedule__row" key={row.day}>
                          <span className="vl-schedule__day">{row.day}</span>
                          <span className="vl-schedule__art" style={{ background: `linear-gradient(135deg, ${row.from}, ${row.to})` }} aria-hidden="true" />
                          <span className="vl-schedule__text">
                            <strong>{row.title}</strong>
                            <small>{row.ep} · 示意</small>
                          </span>
                        </div>
                      ))}
                    </div>

                    <div className="vl-kazumi-links">
                      <a className="btn btn-outline btn-sm" href={kazumiFacts.repo} {...EXTERNAL_LINK_PROPS}>
                        Kazumi 项目
                        <ExternalLink size={13} aria-hidden="true" />
                      </a>
                      <a className="btn btn-primary btn-sm" href={kazumiFacts.releases} {...EXTERNAL_LINK_PROPS}>
                        官方 Releases
                        <ExternalLink size={13} aria-hidden="true" />
                      </a>
                    </div>
                    <p className="vl-page__note">{kazumiFacts.note}</p>
                  </div>
                )}
              </div>
            </div>
          </div>
          <p className="vl-swipe-hint">在手机界面向左 / 向右滑动，切换小电视、直播与追番</p>
        </div>

        <aside className="vl-info" aria-live="polite">
          <span className="vl-info__eyebrow">{info.eyebrow}</span>
          <h3>{info.title}</h3>
          <p className="vl-info__desc">{info.desc}</p>
          <ul className="vl-info__points">
            {info.points.map((p) => (
              <li key={p}>
                <span aria-hidden="true">
                  <Check size={12} />
                </span>
                {p}
              </li>
            ))}
          </ul>
          {tab === 'anime' && (
            <div className="vl-info__links">
              <a className="text-link" href={kazumiFacts.repo} {...EXTERNAL_LINK_PROPS}>
                Predidit/Kazumi
                <ExternalLink size={13} aria-hidden="true" />
              </a>
              <a className="text-link" href={kazumiFacts.releases} {...EXTERNAL_LINK_PROPS}>
                官方 Releases
                <ExternalLink size={13} aria-hidden="true" />
              </a>
            </div>
          )}
          <p className="vl-info__note">{info.note}</p>
        </aside>
      </div>

      {cinema && tab === 'video' && videoView === 'player' && (
        <div className="vl-cinema" role="dialog" aria-modal="true" aria-label="横屏视频播放器演示">
          <div className="vl-cinema__frame">
            <div className="vl-cinema__screen">
              <SceneArt video={video} />
              <DanmakuLayer
                video={video}
                playing={playing}
                enabled={danmakuOn}
                opacity={danmakuOpacity}
                speed={danmakuSpeed}
                className="vl-danmaku--cinema"
              />
              <div className="vl-cinema__top">
                <span className="vl-cinema__badge">横屏播放器 · 静音演示 · {QUALITIES[qualityIdx]} · {SPEEDS[speedIdx]}x</span>
                <button type="button" className="vl-cinema__close" onClick={() => setCinema(false)}>
                  <Minimize2 size={15} aria-hidden="true" />
                  退出横屏
                </button>
              </div>
              <button
                type="button"
                className="vl-cinema__play"
                onClick={() => setPlaying((v) => !v)}
                aria-label={playing ? '暂停视频演示' : '播放视频演示'}
              >
                {playing ? <Pause size={26} fill="currentColor" /> : <Play size={26} fill="currentColor" />}
              </button>
              <div className="vl-cinema__bottom">
                <button type="button" className="vl-cinema__mini" onClick={() => setPlaying((v) => !v)} aria-label={playing ? '暂停' : '播放'}>
                  {playing ? <Pause size={15} fill="currentColor" /> : <Play size={15} fill="currentColor" />}
                </button>
                <span>{formatTime(time)}</span>
                {renderProgress('vl-range--overlay')}
                <span>{formatTime(VIDEO_DURATION)}</span>
                <div className="vl-cinema__tools">
                  <button type="button" onClick={() => setSpeedIdx((i) => (i + 1) % SPEEDS.length)}>
                    {SPEEDS[speedIdx]}x
                  </button>
                  <button type="button" onClick={() => setQualityIdx((i) => (i + 1) % QUALITIES.length)}>
                    {QUALITIES[qualityIdx]}
                  </button>
                  <button type="button" onClick={() => setAspectIdx((i) => (i + 1) % ASPECTS.length)}>
                    {ASPECTS[aspectIdx]}
                  </button>
                  <button type="button" className={danmakuOn ? 'is-on' : ''} onClick={() => setDanmakuOn((v) => !v)}>
                    弹幕
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      setAudioOnly(true)
                      setCinema(false)
                    }}
                  >
                    仅听音频
                  </button>
                </div>
              </div>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}
