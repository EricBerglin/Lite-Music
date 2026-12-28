import { useEffect, useMemo, useRef, useState, type CSSProperties } from 'react'
import {
  Check,
  Heart,
  ListMusic,
  Loader2,
  Pause,
  Play,
  RefreshCw,
  Sparkles,
} from 'lucide-react'
import { musicCategories, demoMusicTracks, type DemoMusicTrack, type MusicCategory } from '../data/music'
import { useDemoActive } from '../hooks/useInView'
import { formatTime } from '../utils/format'

const HEARTBEAT_STEPS = [
  '读取红心歌单的风格与歌手偏好',
  '寻找相似歌曲，过滤已收藏曲目',
  '排除换 UP 搬运版本，保留新歌',
  '生成心动推荐',
]

function Art({ track, size = 'md' }: { track: DemoMusicTrack; size?: 'sm' | 'md' | 'lg' }) {
  return (
    <span
      className={`md-art md-art--${size} md-art--${track.art.shape}`}
      style={{ '--art-from': track.art.from, '--art-to': track.art.to } as CSSProperties}
      aria-hidden="true"
    >
      <i />
      <b />
    </span>
  )
}

export function MusicDemo() {
  const rootRef = useRef<HTMLDivElement>(null)
  const active = useDemoActive(rootRef)
  const [category, setCategory] = useState<MusicCategory>('all')
  const [heartbeat, setHeartbeat] = useState(false)
  const [phase, setPhase] = useState<'idle' | 'analyzing' | 'done'>('idle')
  const [step, setStep] = useState(0)
  const [refreshIndex, setRefreshIndex] = useState(0)
  const [spinning, setSpinning] = useState(false)
  const [currentId, setCurrentId] = useState('m01')
  const [playing, setPlaying] = useState(false)
  const [liked, setLiked] = useState<Set<string>>(new Set(['m02', 'j02']))
  const [heartPulse, setHeartPulse] = useState<string | null>(null)

  // 心动模式分析动画：仅在演示可见且页面处于前台时推进
  useEffect(() => {
    if (phase !== 'analyzing' || !active) return
    const timer = window.setTimeout(() => {
      if (step >= HEARTBEAT_STEPS.length - 1) {
        setPhase('done')
        setStep(HEARTBEAT_STEPS.length)
        setRefreshIndex(0)
      } else {
        setStep((s) => s + 1)
      }
    }, 760)
    return () => window.clearTimeout(timer)
  }, [phase, step, active])

  const list = useMemo(() => {
    const pool = heartbeat
      ? demoMusicTracks.filter((t) => t.heartbeat && (category === 'all' || t.category === category))
      : demoMusicTracks.filter((t) => !t.heartbeat && (category === 'all' || t.category === category))
    const arr = pool.slice()
    const offset = pool.length ? refreshIndex % pool.length : 0
    const rotated = [...arr.slice(offset), ...arr.slice(0, offset)]
    return rotated.slice(0, 6)
  }, [category, heartbeat, refreshIndex])

  const current = useMemo(() => {
    const fromList = list.find((t) => t.id === currentId)
    if (fromList) return fromList
    return demoMusicTracks.find((t) => t.id === currentId) ?? list[0] ?? demoMusicTracks[0]
  }, [currentId, list])

  function selectCategory(next: MusicCategory) {
    setCategory(next)
    setRefreshIndex(0)
    if (phase === 'analyzing') {
      setHeartbeat(false)
      setPhase('idle')
      setStep(0)
    }
  }

  function toggleHeartbeat() {
    if (heartbeat) {
      setHeartbeat(false)
      setPhase('idle')
      setStep(0)
      return
    }
    setHeartbeat(true)
    setPhase('analyzing')
    setStep(0)
    setPlaying(false)
    const firstHeartbeat = demoMusicTracks.find((t) => t.heartbeat)
    if (firstHeartbeat) setCurrentId(firstHeartbeat.id)
  }

  function refresh() {
    if (phase === 'analyzing') return
    setSpinning(true)
    setRefreshIndex((i) => i + 1)
    window.setTimeout(() => setSpinning(false), 520)
  }

  function toggleLike(id: string) {
    setLiked((prev) => {
      const next = new Set(prev)
      if (next.has(id)) next.delete(id)
      else next.add(id)
      return next
    })
    setHeartPulse(id)
    window.setTimeout(() => setHeartPulse((cur) => (cur === id ? null : cur)), 480)
  }

  function playTrack(id: string) {
    if (id === currentId) {
      setPlaying((v) => !v)
    } else {
      setCurrentId(id)
      setPlaying(true)
    }
  }

  const likedCount = liked.size
  const isAnalyzing = phase === 'analyzing'

  return (
    <div className={`md-panel ${isAnalyzing ? 'is-analyzing' : ''}`.trim()} ref={rootRef} data-active={active}>
      <div className="md-panel__top">
        <div>
          <span className="demo-badge">
            <span className="status-dot" aria-hidden="true" />
            本地样例数据 · 功能演示
          </span>
          <h3 className="md-panel__title">今天想听点什么？</h3>
        </div>
        <div className="md-panel__top-actions">
          <span className="md-liked-count" aria-live="polite">
            <Heart size={13} fill="currentColor" aria-hidden="true" />
            已收藏 {likedCount} 首
          </span>
          <button
            type="button"
            className={`md-heartbeat-btn ${heartbeat ? 'is-on' : ''}`.trim()}
            onClick={toggleHeartbeat}
            aria-pressed={heartbeat}
          >
            <Sparkles size={15} aria-hidden="true" />
            {heartbeat ? '心动模式已开启' : '开启心动模式'}
          </button>
        </div>
      </div>

      <div className="md-toolbar">
        <div className="md-tabs" role="tablist" aria-label="音乐分类">
          {musicCategories.map((c) => (
            <button
              key={c.id}
              type="button"
              role="tab"
              aria-selected={category === c.id}
              className={`md-tab ${category === c.id ? 'is-active' : ''}`.trim()}
              onClick={() => selectCategory(c.id)}
            >
              {c.label}
            </button>
          ))}
        </div>
        <button type="button" className="md-refresh" onClick={refresh} disabled={isAnalyzing}>
          <RefreshCw size={14} className={spinning ? 'is-spinning' : ''} aria-hidden="true" />
          换一批
        </button>
      </div>

      {heartbeat && phase === 'done' && (
        <div className="md-heartbeat-banner" role="status">
          <Sparkles size={14} aria-hidden="true" />
          <span>心动模式：基于 {Math.max(likedCount, 2)} 首红心样例，优先推荐相似风格的新歌，并排除已收藏曲目。</span>
        </div>
      )}

      <div className="md-list-wrap">
        <ul className="md-list" aria-label="推荐歌曲列表">
          {list.map((track, idx) => {
            const isCurrent = track.id === current.id
            const isLiked = liked.has(track.id)
            return (
              <li
                key={track.id}
                className={`md-track ${isCurrent ? 'is-current' : ''}`.trim()}
                style={{ '--row-delay': `${idx * 35}ms` } as CSSProperties}
              >
                <button
                  type="button"
                  className="md-track__main"
                  onClick={() => playTrack(track.id)}
                  aria-label={`${isCurrent && playing ? '暂停' : '播放'} ${track.title} - ${track.artist}`}
                >
                  <span className="md-track__index" aria-hidden="true">
                    {isCurrent && playing ? (
                      <span className="md-row-eq">
                        <i />
                        <i />
                        <i />
                      </span>
                    ) : (
                      String(idx + 1).padStart(2, '0')
                    )}
                  </span>
                  <Art track={track} size="sm" />
                  <span className="md-track__text">
                    <strong>{track.title}</strong>
                    <small>
                      {track.artist} · {track.mood} · {track.bpm} BPM
                    </small>
                  </span>
                  {heartbeat && <span className="md-track__tag">心动推荐</span>}
                  <span className="md-track__dur">{formatTime(track.duration)}</span>
                </button>
                <button
                  type="button"
                  className={`md-heart ${isLiked ? 'is-liked' : ''} ${heartPulse === track.id ? 'is-pulsing' : ''}`.trim()}
                  onClick={() => toggleLike(track.id)}
                  aria-pressed={isLiked}
                  aria-label={isLiked ? `取消收藏 ${track.title}` : `收藏 ${track.title}`}
                >
                  <Heart size={16} fill={isLiked ? 'currentColor' : 'none'} aria-hidden="true" />
                </button>
              </li>
            )
          })}
        </ul>

        {isAnalyzing && (
          <div className="md-analyzing" role="status" aria-live="polite">
            <div className="md-analyzing__card">
              <div className="md-analyzing__head">
                <span className="md-analyzing__icon">
                  <Sparkles size={17} aria-hidden="true" />
                </span>
                <div>
                  <strong>正在理解你的红心歌单</strong>
                  <small>根据样例收藏生成偏好画像</small>
                </div>
              </div>
              <ol className="md-analyzing__steps">
                {HEARTBEAT_STEPS.map((label, i) => {
                  const done = i < step
                  const running = i === step
                  return (
                    <li key={label} className={`${done ? 'is-done' : ''} ${running ? 'is-running' : ''}`.trim()}>
                      <span className="md-analyzing__dot">
                        {done ? <Check size={12} /> : running ? <Loader2 size={12} className="is-spinning" /> : i + 1}
                      </span>
                      {label}
                    </li>
                  )
                })}
              </ol>
              <div className="md-analyzing__bar">
                <span style={{ width: `${Math.min(100, ((step + 0.5) / HEARTBEAT_STEPS.length) * 100)}%` }} />
              </div>
            </div>
          </div>
        )}
      </div>

      <div className="md-player">
        <Art track={current} size="md" />
        <div className="md-player__meta">
          <span className="md-player__now">
            {playing ? '正在播放 · 静音演示' : '已暂停 · 点击播放'}
          </span>
          <strong>{current.title}</strong>
          <small>{current.artist}</small>
        </div>
        <div className={`md-eq ${playing ? 'is-playing' : ''}`.trim()} aria-hidden="true">
          <i />
          <i />
          <i />
          <i />
          <i />
        </div>
        <button
          type="button"
          className="md-player__btn"
          onClick={() => setPlaying((v) => !v)}
          aria-label={playing ? '暂停当前演示歌曲' : '播放当前演示歌曲'}
          aria-pressed={playing}
        >
          {playing ? <Pause size={16} fill="currentColor" /> : <Play size={16} fill="currentColor" />}
        </button>
      </div>
      <div className="md-progress" aria-hidden="true">
        <span className={playing ? 'is-playing' : ''} />
      </div>
      <p className="md-footnote">
        <ListMusic size={13} aria-hidden="true" />
        演示曲目均为原创虚构样例，不代表真实在线推荐结果；不访问任何账号或密钥。
      </p>
    </div>
  )
}
