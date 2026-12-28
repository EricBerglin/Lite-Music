import {
  useEffect,
  useRef,
  useState,
  type CSSProperties,
  type FormEvent,
} from 'react'
import {
  ArrowRight,
  Check,
  CloudRain,
  Pause,
  Play,
  Plus,
  RotateCcw,
  Waves,
  Wind,
  X,
} from 'lucide-react'
import { useDemoActive } from '../hooks/useInView'
import { formatTime } from '../utils/format'

type TimerMode = 'focus' | 'short' | 'long'
type SoundId = 'rain' | 'waves' | 'wind'

interface SoundState {
  id: SoundId
  on: boolean
  vol: number
}

const SOUND_DEFS: { id: SoundId; label: string; desc: string; base: number; icon: typeof CloudRain }[] = [
  { id: 'rain', label: '雨声', desc: '细密雨幕', base: 0.36, icon: CloudRain },
  { id: 'waves', label: '海浪', desc: '缓慢潮汐', base: 0.46, icon: Waves },
  { id: 'wind', label: '晚风', desc: '低缓风声', base: 0.38, icon: Wind },
]

const MODE_META: Record<TimerMode, { label: string; minutes: number }> = {
  focus: { label: '专注', minutes: 25 },
  short: { label: '短休息', minutes: 5 },
  long: { label: '长休息', minutes: 15 },
}

const FOCUS_DURATIONS = [25, 45, 60]
const RING_RADIUS = 118
const RING_CIRCUMFERENCE = 2 * Math.PI * RING_RADIUS

interface AudioEngine {
  ctx: AudioContext
  master: GainNode
  channels: Record<SoundId, GainNode>
}

const NOTE_KEY = 'mikumiku-changheng-demo-note'

function loadNote(): { title: string; body: string } {
  try {
    const raw = window.localStorage.getItem(NOTE_KEY)
    if (raw) {
      const parsed = JSON.parse(raw) as { title?: string; body?: string }
      return { title: parsed.title ?? '午后速记', body: parsed.body ?? '' }
    }
  } catch {
    // ignore
  }
  return {
    title: '午后速记',
    body: '今天想完成的三件小事：\n1. 整理本周读书笔记\n2. 听完一张一直没舍得听的专辑\n3. 傍晚出门走一走，吹吹风。',
  }
}

export function FocusStudio() {
  const rootRef = useRef<HTMLDivElement>(null)
  const active = useDemoActive(rootRef, 0.04)

  // ------------------------------ 专注计时 ------------------------------
  const [mode, setMode] = useState<TimerMode>('focus')
  const [focusMinutes, setFocusMinutes] = useState(25)
  const [timeLeft, setTimeLeft] = useState(25 * 60)
  const [running, setRunning] = useState(false)
  const [finished, setFinished] = useState(false)
  const [completed, setCompleted] = useState(2)
  const endAtRef = useRef(0)

  const totalSeconds = (mode === 'focus' ? focusMinutes : MODE_META[mode].minutes) * 60
  const dashOffset = RING_CIRCUMFERENCE * (1 - Math.max(0, Math.min(1, timeLeft / totalSeconds)))

  useEffect(() => {
    if (!running) return
    const tick = () => {
      const remain = Math.max(0, Math.round((endAtRef.current - Date.now()) / 1000))
      setTimeLeft(remain)
      if (remain <= 0) {
        setRunning(false)
        setFinished(true)
        if (mode === 'focus') setCompleted((c) => c + 1)
      }
    }
    tick()
    const timer = window.setInterval(tick, 250)
    return () => window.clearInterval(timer)
  }, [running, mode])

  function selectMode(next: TimerMode) {
    setRunning(false)
    setFinished(false)
    setMode(next)
    const mins = next === 'focus' ? focusMinutes : MODE_META[next].minutes
    setTimeLeft(mins * 60)
  }

  function selectFocusMinutes(mins: number) {
    setFocusMinutes(mins)
    setRunning(false)
    setFinished(false)
    setMode('focus')
    setTimeLeft(mins * 60)
  }

  function toggleTimer() {
    if (running) {
      const remain = Math.max(0, Math.round((endAtRef.current - Date.now()) / 1000))
      setTimeLeft(remain)
      setRunning(false)
      return
    }
    const startSeconds = timeLeft <= 0 ? totalSeconds : timeLeft
    setFinished(false)
    setTimeLeft(startSeconds)
    endAtRef.current = Date.now() + startSeconds * 1000
    setRunning(true)
  }

  function resetTimer() {
    setRunning(false)
    setFinished(false)
    setTimeLeft(totalSeconds)
  }

  // ------------------------------ 环境音（Web Audio 实时合成） ------------------------------
  const [sounds, setSounds] = useState<SoundState[]>([
    { id: 'rain', on: true, vol: 68 },
    { id: 'waves', on: false, vol: 50 },
    { id: 'wind', on: false, vol: 42 },
  ])
  const [masterOn, setMasterOn] = useState(false)
  const [audioNote, setAudioNote] = useState('')
  const audioRef = useRef<AudioEngine | null>(null)

  function ensureAudio(): AudioEngine | null {
    if (audioRef.current) return audioRef.current
    const Ctor =
      window.AudioContext ??
      (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext
    if (!Ctor) {
      setAudioNote('当前浏览器不支持 Web Audio，环境音演示不可用。')
      return null
    }
    const ctx = new Ctor()
    const master = ctx.createGain()
    master.gain.value = 0.0001
    master.connect(ctx.destination)

    const buffer = ctx.createBuffer(1, ctx.sampleRate * 2, ctx.sampleRate)
    const data = buffer.getChannelData(0)
    for (let i = 0; i < data.length; i++) data[i] = Math.random() * 2 - 1

    const channels = {} as Record<SoundId, GainNode>
    SOUND_DEFS.forEach((def) => {
      const src = ctx.createBufferSource()
      src.buffer = buffer
      src.loop = true
      let node: AudioNode = src
      if (def.id === 'rain') {
        const hp = ctx.createBiquadFilter()
        hp.type = 'highpass'
        hp.frequency.value = 1300
        node.connect(hp)
        node = hp
        const lp = ctx.createBiquadFilter()
        lp.type = 'lowpass'
        lp.frequency.value = 7200
        node.connect(lp)
        node = lp
      } else if (def.id === 'waves') {
        const lp = ctx.createBiquadFilter()
        lp.type = 'lowpass'
        lp.frequency.value = 520
        lp.Q.value = 0.8
        node.connect(lp)
        node = lp
      } else {
        const bp = ctx.createBiquadFilter()
        bp.type = 'bandpass'
        bp.frequency.value = 420
        bp.Q.value = 0.55
        node.connect(bp)
        node = bp
      }
      const gain = ctx.createGain()
      gain.gain.value = 0.0001
      node.connect(gain)
      gain.connect(master)
      src.start()
      channels[def.id] = gain
    })
    audioRef.current = { ctx, master, channels }
    return audioRef.current
  }

  function applyAudio(nextSounds: SoundState[], nextMasterOn: boolean) {
    const engine = audioRef.current
    if (!engine) return
    const now = engine.ctx.currentTime
    engine.master.gain.setTargetAtTime(nextMasterOn ? 0.52 : 0.0001, now, 0.12)
    SOUND_DEFS.forEach((def) => {
      const state = nextSounds.find((s) => s.id === def.id)
      const target = nextMasterOn && state?.on ? (state.vol / 100) * def.base : 0.0001
      engine.channels[def.id].gain.setTargetAtTime(target, now, 0.15)
    })
  }

  function toggleMaster() {
    const nextMaster = !masterOn
    if (nextMaster) {
      const engine = ensureAudio()
      if (!engine) return
      engine.ctx.resume().catch(() => undefined)
      setAudioNote('环境音由浏览器实时合成，仅在你主动点击后播放。')
    } else {
      setAudioNote('已暂停环境音。')
    }
    setMasterOn(nextMaster)
    applyAudio(sounds, nextMaster)
  }

  function toggleSound(id: SoundId) {
    const next = sounds.map((s) => (s.id === id ? { ...s, on: !s.on } : s))
    let nextMaster = masterOn
    const turnedOn = next.find((s) => s.id === id)?.on
    if (turnedOn && !masterOn) {
      const engine = ensureAudio()
      if (engine) {
        engine.ctx.resume().catch(() => undefined)
        nextMaster = true
        setMasterOn(true)
        setAudioNote('已开启环境音，由浏览器实时合成。')
      }
    }
    setSounds(next)
    applyAudio(next, nextMaster)
  }

  function changeVolume(id: SoundId, vol: number) {
    const next = sounds.map((s) => (s.id === id ? { ...s, vol } : s))
    setSounds(next)
    applyAudio(next, masterOn)
  }

  // 离开视口或页面隐藏时暂停音频；回到视口且仍在试听时恢复
  useEffect(() => {
    const engine = audioRef.current
    if (!engine) return
    if (!active) {
      engine.ctx.suspend().catch(() => undefined)
    } else if (masterOn) {
      engine.ctx.resume().catch(() => undefined)
    }
  }, [active, masterOn])

  useEffect(() => {
    return () => {
      const engine = audioRef.current
      if (engine) engine.ctx.close().catch(() => undefined)
      audioRef.current = null
    }
  }, [])

  // ------------------------------ 待办 ------------------------------
  const [todos, setTodos] = useState([
    { id: 't1', text: '整理本周读书笔记', done: false },
    { id: 't2', text: '回复两封邮件', done: true },
    { id: 't3', text: '听完一张专辑', done: false },
    { id: 't4', text: '傍晚散步二十分钟', done: false },
  ])
  const [todoInput, setTodoInput] = useState('')
  const doneCount = todos.filter((t) => t.done).length

  function toggleTodo(id: string) {
    setTodos((prev) => prev.map((t) => (t.id === id ? { ...t, done: !t.done } : t)))
  }

  function addTodo(e: FormEvent) {
    e.preventDefault()
    const text = todoInput.trim()
    if (!text || todos.length >= 8) return
    setTodos((prev) => [...prev, { id: `t${Date.now()}`, text: text.slice(0, 40), done: false }])
    setTodoInput('')
  }

  // ------------------------------ 速记 ------------------------------
  const [noteOpen, setNoteOpen] = useState(false)
  const initialNote = useRef(loadNote())
  const [noteTitle, setNoteTitle] = useState(initialNote.current.title)
  const [noteBody, setNoteBody] = useState(initialNote.current.body)

  useEffect(() => {
    try {
      window.localStorage.setItem(NOTE_KEY, JSON.stringify({ title: noteTitle, body: noteBody }))
    } catch {
      // ignore
    }
  }, [noteTitle, noteBody])

  const timerLabel = running
    ? '保持节奏，专注当下'
    : finished
      ? mode === 'focus'
        ? '专注完成，休息一下吧'
        : '休息结束，准备继续'
      : timeLeft < totalSeconds
        ? '已暂停，随时继续'
        : '准备好后开始'

  return (
    <div className="ch-studio" ref={rootRef} data-active={active}>
      <div className="ch-studio__bar">
        <span className="ch-studio__brand">
          <i aria-hidden="true" />
          常恒 · 此刻
        </span>
        <span className="ch-studio__meta">专注计时 · 环境音 · 待办 · 速记 · 本地演示</span>
      </div>

      <div className="ch-grid">
        <section className="ch-card ch-timer" aria-label="专注计时器">
          <div className="ch-modes" role="tablist" aria-label="计时模式">
            {(['focus', 'short', 'long'] as TimerMode[]).map((m) => (
              <button
                key={m}
                type="button"
                role="tab"
                aria-selected={mode === m}
                className={mode === m ? 'is-active' : ''}
                onClick={() => selectMode(m)}
              >
                {MODE_META[m].label}
              </button>
            ))}
          </div>

          <div className={`ch-ring ${running ? 'is-running' : ''} ${finished ? 'is-finished' : ''}`.trim()}>
            <svg viewBox="0 0 280 280" aria-hidden="true">
              <circle cx="140" cy="140" r={RING_RADIUS} fill="none" stroke="var(--ch-ring-track)" strokeWidth="10" />
              <circle
                cx="140"
                cy="140"
                r={RING_RADIUS}
                fill="none"
                stroke="var(--ch-accent)"
                strokeWidth="10"
                strokeLinecap="round"
                strokeDasharray={RING_CIRCUMFERENCE}
                strokeDashoffset={dashOffset}
                transform="rotate(-90 140 140)"
                className="ch-ring__progress"
              />
            </svg>
            <div className="ch-ring__center">
              <strong aria-live="polite" aria-atomic="true">
                {formatTime(timeLeft)}
              </strong>
              <span>{MODE_META[mode].label}中</span>
              <small>{timerLabel}</small>
            </div>
          </div>

          {mode === 'focus' ? (
            <div className="ch-durations" role="group" aria-label="选择专注时长">
              <span>专注时长</span>
              {FOCUS_DURATIONS.map((mins) => (
                <button
                  key={mins}
                  type="button"
                  className={focusMinutes === mins ? 'is-active' : ''}
                  onClick={() => selectFocusMinutes(mins)}
                  aria-pressed={focusMinutes === mins}
                >
                  {mins} 分钟
                </button>
              ))}
            </div>
          ) : (
            <p className="ch-fixed-duration">{MODE_META[mode].label}固定 {MODE_META[mode].minutes} 分钟</p>
          )}

          <div className="ch-timer__controls">
            <button type="button" className="ch-btn ch-btn--primary" onClick={toggleTimer}>
              {running ? <Pause size={17} fill="currentColor" aria-hidden="true" /> : <Play size={17} fill="currentColor" aria-hidden="true" />}
              {running ? '暂停' : timeLeft < totalSeconds && timeLeft > 0 ? '继续' : mode === 'focus' ? '开始专注' : '开始休息'}
            </button>
            <button type="button" className="ch-btn ch-btn--ghost" onClick={resetTimer} aria-label="重置计时器">
              <RotateCcw size={16} aria-hidden="true" />
              重置
            </button>
          </div>
          <p className="ch-timer__foot">按系统时间计算，切到后台或锁屏也不会走偏 · 今日已完成 {completed} 个专注</p>
        </section>

        <div className="ch-side">
          <section className="ch-card ch-ambient" aria-label="环境音混音">
            <div className="ch-card__head">
              <div>
                <strong>环境音混音</strong>
                <small>原创实时合成 · 无需外部音频素材</small>
              </div>
              <button
                type="button"
                className={`ch-master ${masterOn ? 'is-on' : ''}`.trim()}
                onClick={toggleMaster}
                aria-pressed={masterOn}
              >
                {masterOn ? <Pause size={13} fill="currentColor" aria-hidden="true" /> : <Play size={13} fill="currentColor" aria-hidden="true" />}
                {masterOn ? '暂停环境音' : '试听环境音'}
              </button>
            </div>
            <div className="ch-sounds">
              {SOUND_DEFS.map((def) => {
                const state = sounds.find((s) => s.id === def.id) ?? { id: def.id, on: false, vol: 50 }
                const Icon = def.icon
                return (
                  <div key={def.id} className={`ch-sound ${state.on ? 'is-on' : ''}`.trim()}>
                    <button
                      type="button"
                      className="ch-sound__toggle"
                      onClick={() => toggleSound(def.id)}
                      aria-pressed={state.on}
                      aria-label={`${state.on ? '关闭' : '开启'}${def.label}`}
                    >
                      <span className="ch-sound__icon" aria-hidden="true">
                        <Icon size={15} />
                      </span>
                      <span>
                        <strong>{def.label}</strong>
                        <small>{def.desc}</small>
                      </span>
                    </button>
                    <input
                      type="range"
                      min={0}
                      max={100}
                      value={state.vol}
                      onChange={(e) => changeVolume(def.id, Number(e.target.value))}
                      aria-label={`${def.label}音量`}
                      style={{ '--fill': `${state.vol}%` } as CSSProperties}
                    />
                    <em>{state.vol}%</em>
                  </div>
                )
              })}
            </div>
            <p className="ch-ambient__note" role="status" aria-live="polite">
              {audioNote || '选择声音并点击「试听环境音」后才会发声；离开本区域会自动暂停。'}
            </p>
          </section>

          <section className="ch-card ch-todos" aria-label="今日待办">
            <div className="ch-card__head">
              <div>
                <strong>今日待办</strong>
                <small>
                  已完成 {doneCount} / {todos.length} 项
                </small>
              </div>
              <span className="ch-todos__count" aria-hidden="true">
                {Math.round((doneCount / Math.max(1, todos.length)) * 100)}%
              </span>
            </div>
            <ul className="ch-todo-list">
              {todos.map((todo) => (
                <li key={todo.id}>
                  <button
                    type="button"
                    className={`ch-todo ${todo.done ? 'is-done' : ''}`.trim()}
                    onClick={() => toggleTodo(todo.id)}
                    aria-pressed={todo.done}
                  >
                    <span className="ch-todo__box" aria-hidden="true">
                      {todo.done && <Check size={13} />}
                    </span>
                    <span>{todo.text}</span>
                  </button>
                </li>
              ))}
            </ul>
            <form className="ch-todo-add" onSubmit={addTodo}>
              <input
                type="text"
                value={todoInput}
                onChange={(e) => setTodoInput(e.target.value)}
                placeholder={todos.length >= 8 ? '演示待办最多 8 项' : '添加一件今天想完成的小事'}
                aria-label="添加待办事项"
                maxLength={40}
                disabled={todos.length >= 8}
              />
              <button type="submit" disabled={!todoInput.trim() || todos.length >= 8} aria-label="添加待办">
                <Plus size={15} aria-hidden="true" />
                添加
              </button>
            </form>
          </section>

          <button type="button" className="ch-note-btn" onClick={() => setNoteOpen(true)}>
            <span>
              <strong>打开速记</strong>
              <small>一个不打扰思路的简洁笔记编辑页</small>
            </span>
            <ArrowRight size={17} aria-hidden="true" />
          </button>
        </div>
      </div>

      {noteOpen && (
        <div className="ch-note" role="dialog" aria-modal="true" aria-label="速记编辑页">
          <div className="ch-note__head">
            <div>
              <span className="ch-note__kicker">常恒 · 速记</span>
              <strong>写下此刻的想法</strong>
            </div>
            <div className="ch-note__actions">
              <span className="ch-note__saved">
                <Check size={12} aria-hidden="true" />
                已保存到本机浏览器
              </span>
              <button type="button" onClick={() => setNoteOpen(false)} aria-label="关闭速记">
                <X size={18} />
              </button>
            </div>
          </div>
          <input
            className="ch-note__title"
            value={noteTitle}
            onChange={(e) => setNoteTitle(e.target.value)}
            aria-label="速记标题"
            maxLength={40}
          />
          <textarea
            className="ch-note__body"
            value={noteBody}
            onChange={(e) => setNoteBody(e.target.value)}
            aria-label="速记正文"
            placeholder="从这里开始写…"
            spellCheck={false}
          />
          <div className="ch-note__foot">
            <small>演示笔记仅保存在当前浏览器本地存储，不会上传。</small>
            <button type="button" className="ch-btn ch-btn--primary" onClick={() => setNoteOpen(false)}>
              完成
            </button>
          </div>
        </div>
      )}
    </div>
  )
}
