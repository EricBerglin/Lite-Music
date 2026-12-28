import {
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
  type CSSProperties,
} from 'react'
import {
  ChevronDown,
  Heart,
  ListMusic,
  Monitor,
  Pause,
  Play,
  ScrollText,
  SkipBack,
  SkipForward,
  SlidersHorizontal,
  Smartphone,
  Volume2,
  X,
} from 'lucide-react'
import { demoTracks, playerStyles, type DemoTrack, type PlayerStyleId } from '../data/tracks'
import { useDemoActive, usePrefersReducedMotion } from '../hooks/useInView'
import { useHorizontalSwipe } from '../hooks/useSwipe'
import { clamp, formatTime } from '../utils/format'

type Orientation = 'portrait' | 'landscape'

const EQ_BANDS = ['60 Hz', '230 Hz', '910 Hz', '3.6 kHz', '14 kHz']
const EQ_PRESETS: Record<string, number[]> = {
  默认: [0, 0, 0, 0, 0],
  清澈: [2, 1, 0, 2, 3],
  温暖: [3, 2, 0, -1, 1],
  现场: [2, 1, -1, 2, 2],
}

function Artwork({ track, className = '' }: { track: DemoTrack; className?: string }) {
  const style = {
    '--art-from': track.art.from,
    '--art-via': track.art.via,
    '--art-to': track.art.to,
    '--art-ink': track.art.ink,
  } as CSSProperties
  return (
    <div className={`pd-artwork pd-artwork--${track.art.shape} ${className}`.trim()} style={style} aria-hidden="true">
      <span className="pd-artwork__orb" />
      <span className="pd-artwork__ring" />
      <span className="pd-artwork__line" />
      <span className="pd-artwork__label">MM</span>
    </div>
  )
}

export function PlayerDemo() {
  const rootRef = useRef<HTMLDivElement>(null)
  const active = useDemoActive(rootRef, 0.05)
  const reduced = usePrefersReducedMotion()

  const [style, setStyle] = useState<PlayerStyleId>('pure_white')
  const [orientation, setOrientation] = useState<Orientation>('portrait')
  const [trackIndex, setTrackIndex] = useState(0)
  const [isPlaying, setIsPlaying] = useState(false)
  const [time, setTime] = useState(25)
  const [liked, setLiked] = useState<Set<string>>(() => new Set(['spring-letter']))
  const [volume, setVolume] = useState(72)
  const [playlistOpen, setPlaylistOpen] = useState(false)
  const [eqOpen, setEqOpen] = useState(false)
  const [eqPreset, setEqPreset] = useState('默认')
  const [eq, setEq] = useState<number[]>([0, 0, 0, 0, 0])
  const [swipeHint, setSwipeHint] = useState('')

  const track = demoTracks[trackIndex]
  const duration = track.duration

  const lyricsRef = useRef<HTMLDivElement>(null)
  const lineRefs = useRef<(HTMLButtonElement | null)[]>([])

  const activeLyric = useMemo(() => {
    let idx = 0
    track.lyrics.forEach((line, i) => {
      if (line.time <= time + 0.05) idx = i
    })
    return idx
  }, [track.lyrics, time])

  // 播放计时：使用 rAF，约每 100ms 提交一次时间，离开视口或页面隐藏时自动暂停
  useEffect(() => {
    if (!isPlaying || !active) return
    let raf = 0
    let last = performance.now()
    let acc = 0
    const tick = (now: number) => {
      const dt = Math.min(0.25, (now - last) / 1000)
      last = now
      acc += dt
      if (acc >= 0.1) {
        const step = acc
        acc = 0
        setTime((prev) => Math.min(duration, prev + step))
      }
      raf = requestAnimationFrame(tick)
    }
    raf = requestAnimationFrame(tick)
    return () => cancelAnimationFrame(raf)
  }, [isPlaying, active, duration])

  // 播放到结尾自动下一首
  useEffect(() => {
    if (time >= duration && isPlaying) {
      setTrackIndex((i) => (i + 1) % demoTracks.length)
      setTime(0)
    }
  }, [time, duration, isPlaying])

  // 歌词自动滚动到当前行
  useEffect(() => {
    const container = lyricsRef.current
    const el = lineRefs.current[activeLyric]
    if (!container || !el) return
    const top = el.offsetTop - container.clientHeight / 2 + el.clientHeight / 2
    container.scrollTo({ top: Math.max(0, top), behavior: reduced ? 'auto' : 'smooth' })
  }, [activeLyric, trackIndex, reduced, orientation])

  // 切歌时回到开头并重置歌词位置
  useEffect(() => {
    lineRefs.current = lineRefs.current.slice(0, track.lyrics.length)
    const container = lyricsRef.current
    if (container) container.scrollTop = 0
  }, [trackIndex, track.lyrics.length])

  const goTrack = useCallback(
    (nextIndex: number, announce = true) => {
      const wrapped = (nextIndex + demoTracks.length) % demoTracks.length
      setTrackIndex(wrapped)
      setTime(0)
      if (announce) {
        setSwipeHint(`已切换到《${demoTracks[wrapped].title}》`)
        window.setTimeout(() => setSwipeHint(''), 1400)
      }
    },
    [],
  )

  const nextTrack = useCallback(() => goTrack(trackIndex + 1), [goTrack, trackIndex])
  const prevTrack = useCallback(() => goTrack(trackIndex - 1), [goTrack, trackIndex])

  const swipeHandlers = useHorizontalSwipe(nextTrack, prevTrack, { threshold: 42 })

  function toggleLike() {
    setLiked((prev) => {
      const next = new Set(prev)
      if (next.has(track.id)) next.delete(track.id)
      else next.add(track.id)
      return next
    })
  }

  function seekTo(next: number) {
    setTime(clamp(next, 0, duration))
  }

  function applyPreset(name: string) {
    setEqPreset(name)
    setEq([...EQ_PRESETS[name]])
  }

  const progress = clamp((time / duration) * 100, 0, 100)
  const isLiked = liked.has(track.id)
  const isVinyl = style !== 'pure_white'

  return (
    <div
      className={`pd-root pd-root--${style} ${orientation === 'landscape' ? 'is-landscape' : ''}`.trim()}
      ref={rootRef}
      data-active={active}
      data-playing={isPlaying}
    >
      <div className="pd-toolbar">
        <div className="pd-toolbar__group" role="group" aria-label="播放页面样式">
          <span className="pd-toolbar__label">播放样式</span>
          <div className="pd-segmented">
            {playerStyles.map((s) => (
              <button
                key={s.id}
                type="button"
                className={`pd-seg-btn ${style === s.id ? 'is-active' : ''}`.trim()}
                onClick={() => setStyle(s.id)}
                aria-pressed={style === s.id}
                title={s.hint}
              >
                <span className={`pd-style-dot pd-style-dot--${s.id}`} aria-hidden="true" />
                {s.label}
              </button>
            ))}
          </div>
        </div>

        <div className="pd-toolbar__group" role="group" aria-label="播放器方向">
          <span className="pd-toolbar__label">屏幕方向</span>
          <div className="pd-segmented">
            <button
              type="button"
              className={`pd-seg-btn ${orientation === 'portrait' ? 'is-active' : ''}`.trim()}
              onClick={() => setOrientation('portrait')}
              aria-pressed={orientation === 'portrait'}
            >
              <Smartphone size={15} aria-hidden="true" />
              竖屏
            </button>
            <button
              type="button"
              className={`pd-seg-btn ${orientation === 'landscape' ? 'is-active' : ''}`.trim()}
              onClick={() => setOrientation('landscape')}
              aria-pressed={orientation === 'landscape'}
            >
              <Monitor size={15} aria-hidden="true" />
              横屏
            </button>
          </div>
        </div>
      </div>

      <div className="pd-stage">
        <div className="pd-device-col">
          <div className="pd-device">
            <div className={`pd-frame pd-frame--${style} ${orientation === 'landscape' ? 'is-landscape' : ''}`.trim()}>
              <div className="pd-screen">
                <div className="pd-topbar">
                  <span className="pd-icon-btn pd-icon-btn--decor" aria-hidden="true">
                    <ChevronDown size={19} />
                  </span>
                  <div className="pd-topbar__title">
                    <strong>{isVinyl ? (style === 'vinyl' ? '经典黑胶' : '纯白黑胶') : '纯白卡片'}</strong>
                    <small>{orientation === 'landscape' ? '横屏播放' : '正在播放'} · 静音演示</small>
                  </div>
                  <button
                    type="button"
                    className="pd-icon-btn"
                    onClick={() => setPlaylistOpen((v) => !v)}
                    aria-label="展开播放列表"
                    aria-expanded={playlistOpen}
                    title="播放列表"
                  >
                    <ListMusic size={19} />
                  </button>
                </div>

                <div className="pd-main">
                  <div className="pd-art-area">
                    {style === 'pure_white' ? (
                      <div className={`pd-cover-card ${isPlaying ? 'is-playing' : ''}`.trim()}>
                        <Artwork track={track} />
                        <div className="pd-cover-card__glow" aria-hidden="true" />
                      </div>
                    ) : (
                      <div className={`pd-turntable ${isPlaying ? 'is-playing' : ''}`.trim()}>
                        <div className="pd-turntable__plinth">
                          <div className="pd-vinyl">
                            <div className="pd-vinyl__grooves" aria-hidden="true" />
                            <div className="pd-vinyl__label">
                              <Artwork track={track} className="pd-artwork--label" />
                              <span className="pd-vinyl__hole" aria-hidden="true" />
                            </div>
                            <div className="pd-vinyl__shine" aria-hidden="true" />
                          </div>
                          <div className="pd-tonearm" aria-hidden="true">
                            <span className="pd-tonearm__pivot" />
                            <span className="pd-tonearm__rod" />
                            <span className="pd-tonearm__head" />
                          </div>
                        </div>
                      </div>
                    )}
                  </div>

                  <div className="pd-info">
                    <div className="pd-title-row">
                      <div className="pd-title-row__text">
                        <h3>{track.title}</h3>
                        <p>{track.artist} · {track.album}</p>
                      </div>
                      <button
                        type="button"
                        className={`pd-heart-btn ${isLiked ? 'is-liked' : ''}`.trim()}
                        onClick={toggleLike}
                        aria-pressed={isLiked}
                        aria-label={isLiked ? `取消收藏 ${track.title}` : `收藏 ${track.title}`}
                      >
                        <Heart size={19} fill={isLiked ? 'currentColor' : 'none'} />
                      </button>
                    </div>

                    <div className="pd-progress">
                      <input
                        type="range"
                        min={0}
                        max={duration}
                        step={0.1}
                        value={time}
                        onChange={(e) => seekTo(Number(e.target.value))}
                        aria-label="播放进度"
                        style={{ '--fill': `${progress}%` } as CSSProperties}
                      />
                      <div className="pd-times">
                        <span>{formatTime(time)}</span>
                        <span>{formatTime(duration)}</span>
                      </div>
                    </div>

                    <div className="pd-controls">
                      <button type="button" className="pd-ctrl pd-ctrl--side" onClick={prevTrack} aria-label="上一首">
                        <SkipBack size={22} fill="currentColor" />
                      </button>
                      <button
                        type="button"
                        className="pd-ctrl pd-ctrl--play"
                        onClick={() => setIsPlaying((v) => !v)}
                        aria-label={isPlaying ? '暂停播放' : '播放'}
                        aria-pressed={isPlaying}
                      >
                        {isPlaying ? <Pause size={22} fill="currentColor" /> : <Play size={22} fill="currentColor" />}
                      </button>
                      <button type="button" className="pd-ctrl pd-ctrl--side" onClick={nextTrack} aria-label="下一首">
                        <SkipForward size={22} fill="currentColor" />
                      </button>
                    </div>

                    <div className="pd-extra">
                      <div className="pd-volume">
                        <Volume2 size={16} aria-hidden="true" />
                        <input
                          type="range"
                          min={0}
                          max={100}
                          value={volume}
                          onChange={(e) => setVolume(Number(e.target.value))}
                          aria-label="音量调节（演示）"
                          style={{ '--fill': `${volume}%` } as CSSProperties}
                        />
                        <span>{volume}</span>
                      </div>
                      <button
                        type="button"
                        className={`pd-mini-btn ${eqOpen ? 'is-active' : ''}`.trim()}
                        onClick={() => setEqOpen((v) => !v)}
                        aria-expanded={eqOpen}
                        aria-label="打开均衡器"
                      >
                        <SlidersHorizontal size={16} />
                      </button>
                    </div>
                  </div>
                </div>

                <div className="pd-bottom">
                  <button type="button" className="pd-bottom__item is-active" onClick={() => lyricsRef.current?.scrollIntoView({ block: 'nearest' })}>
                    <ScrollText size={17} aria-hidden="true" />
                    歌词
                  </button>
                  <button type="button" className="pd-bottom__item" onClick={() => setPlaylistOpen((v) => !v)} aria-expanded={playlistOpen}>
                    <ListMusic size={17} aria-hidden="true" />
                    播放列表
                  </button>
                  <button type="button" className={`pd-bottom__item ${eqOpen ? 'is-active' : ''}`.trim()} onClick={() => setEqOpen((v) => !v)} aria-expanded={eqOpen}>
                    <SlidersHorizontal size={17} aria-hidden="true" />
                    均衡器
                  </button>
                </div>

                {playlistOpen && (
                  <>
                    <button
                      type="button"
                      className="pd-sheet-backdrop"
                      aria-label="关闭播放列表"
                      onClick={() => setPlaylistOpen(false)}
                    />
                    <div className="pd-playlist" role="dialog" aria-label="播放列表" aria-modal="false">
                      <div className="pd-playlist__head">
                        <div>
                          <strong>播放列表</strong>
                          <small>{demoTracks.length} 首 · 原创演示音轨</small>
                        </div>
                        <button type="button" className="pd-icon-btn" onClick={() => setPlaylistOpen(false)} aria-label="关闭播放列表">
                          <X size={17} />
                        </button>
                      </div>
                      <ul>
                        {demoTracks.map((t, i) => (
                          <li key={t.id}>
                            <button
                              type="button"
                              className={`pd-playlist__row ${i === trackIndex ? 'is-current' : ''}`.trim()}
                              onClick={() => {
                                goTrack(i, false)
                                setPlaylistOpen(false)
                              }}
                            >
                              <Artwork track={t} className="pd-artwork--thumb" />
                              <span className="pd-playlist__text">
                                <strong>{t.title}</strong>
                                <small>{t.artist}</small>
                              </span>
                              {i === trackIndex && isPlaying ? (
                                <span className="pd-row-eq" aria-hidden="true">
                                  <i />
                                  <i />
                                  <i />
                                </span>
                              ) : (
                                <span className="pd-playlist__dur">{formatTime(t.duration)}</span>
                              )}
                            </button>
                          </li>
                        ))}
                      </ul>
                    </div>
                  </>
                )}

                {eqOpen && (
                  <div className="pd-eq-panel" role="group" aria-label="均衡器演示">
                    <div className="pd-eq-panel__head">
                      <strong>均衡器</strong>
                      <button type="button" className="pd-icon-btn" onClick={() => setEqOpen(false)} aria-label="关闭均衡器">
                        <X size={16} />
                      </button>
                    </div>
                    <div className="pd-eq-panel__presets">
                      {Object.keys(EQ_PRESETS).map((name) => (
                        <button
                          key={name}
                          type="button"
                          className={`pd-eq-chip ${eqPreset === name ? 'is-active' : ''}`.trim()}
                          onClick={() => applyPreset(name)}
                        >
                          {name}
                        </button>
                      ))}
                    </div>
                    <div className="pd-eq-panel__bands">
                      {EQ_BANDS.map((band, i) => (
                        <label key={band} className="pd-eq-band">
                          <input
                            type="range"
                            min={-6}
                            max={6}
                            step={1}
                            value={eq[i]}
                            onChange={(e) => {
                              const next = [...eq]
                              next[i] = Number(e.target.value)
                              setEq(next)
                              setEqPreset('自定义')
                            }}
                            aria-label={`${band} 增益`}
                          />
                          <span>{eq[i] > 0 ? `+${eq[i]}` : eq[i]}</span>
                          <small>{band}</small>
                        </label>
                      ))}
                    </div>
                    <small className="pd-eq-panel__note">界面演示，不改变实际音频输出</small>
                  </div>
                )}
              </div>
            </div>

            <div className="pd-capsule-wrap">
              <div
                className="pd-capsule"
                {...swipeHandlers}
                role="group"
                aria-label="音乐胶囊，可左右滑动切歌"
              >
                <Artwork track={track} className="pd-artwork--capsule" />
                <div className="pd-capsule__text">
                  <strong>{track.title}</strong>
                  <small>{track.artist}</small>
                </div>
                <div className="pd-capsule__bar" aria-hidden="true">
                  <span style={{ width: `${progress}%` }} />
                </div>
                <button
                  type="button"
                  className="pd-capsule__play"
                  onClick={() => setIsPlaying((v) => !v)}
                  aria-label={isPlaying ? '暂停播放' : '继续播放'}
                >
                  {isPlaying ? <Pause size={15} fill="currentColor" /> : <Play size={15} fill="currentColor" />}
                </button>
              </div>
              <p className="pd-capsule-hint" aria-live="polite">
                {swipeHint || '左右滑动胶囊切歌，也可使用上一首 / 下一首按钮'}
              </p>
            </div>
          </div>
        </div>

        <aside className="pd-lyrics-card" aria-label="双语滚动歌词">
          <div className="pd-lyrics-card__head">
            <div>
              <span className="pd-lyrics-card__kicker">
                <ScrollText size={14} aria-hidden="true" />
                双语滚动歌词
              </span>
              <strong>{track.title}</strong>
            </div>
            <span className="pd-lyrics-card__badge">点击歌词可跳转</span>
          </div>
          <div className="pd-lyrics" ref={lyricsRef} tabIndex={0} aria-label={`${track.title} 歌词`}>
            {track.lyrics.map((line, i) => (
              <button
                key={`${track.id}-${i}`}
                type="button"
                ref={(el) => {
                  lineRefs.current[i] = el
                }}
                className={`pd-lyric ${i === activeLyric ? 'is-active' : ''} ${i < activeLyric ? 'is-past' : ''}`.trim()}
                onClick={() => seekTo(line.time)}
                aria-current={i === activeLyric ? 'true' : undefined}
              >
                <span className="pd-lyric__zh">{line.zh}</span>
                <span className="pd-lyric__en">{line.en}</span>
              </button>
            ))}
          </div>
          <div className="pd-lyrics-card__foot">
            <span>{formatTime(time)} / {formatTime(duration)}</span>
            <span>原创样例歌词 · 静音演示</span>
          </div>
        </aside>
      </div>
    </div>
  )
}
