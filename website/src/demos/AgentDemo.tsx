import { useEffect, useRef, useState } from 'react'
import { Check, Pause, Play, RotateCcw, Send, Sparkles, Square, Wrench } from 'lucide-react'
import { agentTasks, type AgentTask } from '../data/media'
import { useDemoActive } from '../hooks/useInView'
import { TvMascot } from '../components/TvMascot'

type AgentStatus = 'idle' | 'running' | 'paused' | 'done' | 'stopped'

export function AgentDemo() {
  const rootRef = useRef<HTMLDivElement>(null)
  const active = useDemoActive(rootRef, 0.04)
  const chatRef = useRef<HTMLDivElement>(null)

  const [task, setTask] = useState<AgentTask | null>(null)
  const [status, setStatus] = useState<AgentStatus>('idle')
  const [phase, setPhase] = useState(0)
  const [typedChars, setTypedChars] = useState(0)

  const toolCount = task?.tools.length ?? 0
  const finalPhase = 3 + toolCount * 2
  const prompt = task?.prompt ?? ''

  function startTask(next: AgentTask) {
    setTask(next)
    setStatus('running')
    setPhase(0)
    setTypedChars(0)
  }

  // 输入文字动画
  useEffect(() => {
    if (status !== 'running' || !active || !task) return
    if (typedChars >= prompt.length) return
    const timer = window.setTimeout(() => {
      setTypedChars((c) => Math.min(prompt.length, c + 2))
    }, 32)
    return () => window.clearTimeout(timer)
  }, [status, active, task, typedChars, prompt.length])

  // 任务阶段推进
  useEffect(() => {
    if (status !== 'running' || !active || !task) return
    if (typedChars < prompt.length) return
    const timer = window.setTimeout(() => {
      if (phase >= finalPhase) {
        setStatus('done')
      } else {
        setPhase((p) => p + 1)
      }
    }, phase >= finalPhase ? 500 : 840)
    return () => window.clearTimeout(timer)
  }, [status, active, task, typedChars, prompt.length, phase, finalPhase])

  // 自动滚动到最新消息
  useEffect(() => {
    const el = chatRef.current
    if (el) el.scrollTop = el.scrollHeight
  }, [phase, typedChars, status, task])

  function togglePause() {
    if (status === 'running') setStatus('paused')
    else if (status === 'paused') setStatus('running')
  }

  function stop() {
    if (status === 'running' || status === 'paused') setStatus('stopped')
  }

  const isBusy = status === 'running' || status === 'paused'
  const showTyping = Boolean(task) && typedChars < prompt.length && status !== 'idle'
  const showThinking = Boolean(task) && typedChars >= prompt.length && phase >= 1
  const showPlan = Boolean(task) && phase >= 2
  const showFinal = Boolean(task) && phase >= finalPhase
  const progressPct = task ? Math.min(100, (Math.min(phase, finalPhase) / finalPhase) * 100) : 0

  function planState(index: number): 'done' | 'running' | 'pending' {
    if (!task) return 'pending'
    if (phase >= finalPhase) return 'done'
    if (phase >= 4 + index * 2) return 'done'
    if (phase >= 3 + index * 2) return 'running'
    return 'pending'
  }

  return (
    <div className="agent-frame" ref={rootRef}>
      <div className="agent-frame__head">
        <span className="agent-frame__avatar" aria-hidden="true">
          <TvMascot size={34} expression={status === 'done' ? 'love' : status === 'paused' ? 'sleepy' : 'wink'} />
        </span>
        <div className="agent-frame__title">
          <strong>MikuMiku Agent</strong>
          <small>独立 Runtime · 本地模拟对话</small>
        </div>
        <span className="agent-frame__badge">功能预览 · 开发中</span>
      </div>

      <div className="agent-chat" ref={chatRef} aria-live="polite" aria-label="Agent 对话演示">
        <div className="agent-row agent-row--assistant">
          <span className="agent-row__avatar" aria-hidden="true">
            <Sparkles size={12} />
          </span>
          <div className="agent-bubble agent-bubble--assistant">
            你好，我是 MikuMiku Agent。选一个示例任务，看看我如何理解目标、规划步骤并调用工具。
            <small>以下全部为本地模拟，不会连接你的手机，也不会执行真实操作。</small>
          </div>
        </div>

        {task && (
          <div className="agent-row agent-row--user">
            <div className="agent-bubble agent-bubble--user">
              {prompt.slice(0, typedChars)}
              {showTyping && <span className="agent-cursor" aria-hidden="true" />}
            </div>
          </div>
        )}

        {task && showTyping && status === 'running' && (
          <div className="agent-typing" role="status">
            <i />
            <i />
            <i />
            正在输入任务…
          </div>
        )}

        {task && showThinking && (
          <div className="agent-row agent-row--assistant">
            <span className="agent-row__avatar" aria-hidden="true">
              <Sparkles size={12} />
            </span>
            <div className="agent-bubble agent-bubble--assistant agent-bubble--think">
              <span className="agent-think__label">
                <Sparkles size={12} aria-hidden="true" />
                理解目标
              </span>
              {task.thinking}
            </div>
          </div>
        )}

        {task && showPlan && (
          <div className="agent-card agent-plan">
            <div className="agent-card__head">
              <span className="agent-card__icon" aria-hidden="true">
                <Check size={13} />
              </span>
              <strong>任务计划</strong>
              <small>{task.plan.length} 个步骤</small>
            </div>
            <ol>
              {task.plan.map((step, i) => {
                const st = planState(i)
                return (
                  <li key={step} className={`is-${st}`}>
                    <span className="agent-plan__dot" aria-hidden="true">
                      {st === 'done' ? <Check size={11} /> : i + 1}
                    </span>
                    {step}
                  </li>
                )
              })}
            </ol>
          </div>
        )}

        {task &&
          task.tools.map((tool, i) => {
            const startPhase = 3 + i * 2
            if (phase < startPhase) return null
            const running = phase === startPhase
            return (
              <div className="agent-card agent-tool" key={tool.name}>
                <div className="agent-card__head">
                  <span className="agent-card__icon agent-card__icon--tool" aria-hidden="true">
                    <Wrench size={13} />
                  </span>
                  <strong>{tool.name}</strong>
                  <span className={`agent-tool__state ${running ? 'is-running' : 'is-done'}`.trim()}>
                    {running ? '调用中…' : '已完成'}
                  </span>
                </div>
                <p className="agent-tool__args">{tool.args}</p>
                {!running && <p className="agent-tool__result">{tool.result}</p>}
              </div>
            )
          })}

        {task && showFinal && status !== 'stopped' && (
          <div className="agent-row agent-row--assistant">
            <span className="agent-row__avatar" aria-hidden="true">
              <Sparkles size={12} />
            </span>
            <div className="agent-bubble agent-bubble--assistant agent-bubble--final">
              {task.final}
              {status === 'done' && (
                <span className="agent-done">
                  <Check size={12} aria-hidden="true" />
                  模拟任务完成 · 未对真实设备执行操作
                </span>
              )}
            </div>
          </div>
        )}

        {status === 'stopped' && (
          <div className="agent-stopped" role="status">
            已停止当前演示。已展示的步骤仅为本地模拟结果，不会继续执行后续操作。
          </div>
        )}
      </div>

      {task && (
        <div className="agent-progress-row">
          <div className="agent-progress" role="progressbar" aria-valuemin={0} aria-valuemax={100} aria-valuenow={Math.round(progressPct)} aria-label="任务执行进度">
            <span style={{ width: `${progressPct}%` }} />
          </div>
          <span className={`agent-state agent-state--${status}`}>
            {status === 'running' && '执行中'}
            {status === 'paused' && '已暂停'}
            {status === 'done' && '已完成'}
            {status === 'stopped' && '已停止'}
          </span>
        </div>
      )}

      <div className="agent-chips" role="group" aria-label="示例任务">
        {agentTasks.map((t) => (
          <button
            key={t.id}
            type="button"
            className={`agent-chip ${task?.id === t.id ? 'is-active' : ''}`.trim()}
            onClick={() => startTask(t)}
            aria-pressed={task?.id === t.id}
          >
            <span>{t.tag}</span>
            {t.label}
          </button>
        ))}
      </div>

      <div className="agent-controls">
        <div className="agent-controls__buttons">
          <button type="button" className="agent-ctrl" onClick={togglePause} disabled={!isBusy}>
            {status === 'paused' ? <Play size={13} fill="currentColor" aria-hidden="true" /> : <Pause size={13} fill="currentColor" aria-hidden="true" />}
            {status === 'paused' ? '继续' : '暂停'}
          </button>
          <button type="button" className="agent-ctrl agent-ctrl--stop" onClick={stop} disabled={!isBusy}>
            <Square size={12} fill="currentColor" aria-hidden="true" />
            停止
          </button>
          <button type="button" className="agent-ctrl" onClick={() => task && startTask(task)} disabled={!task || isBusy}>
            <RotateCcw size={13} aria-hidden="true" />
            重新演示
          </button>
        </div>
        <span className="agent-sim-label">交互演示 · 本地模拟</span>
      </div>

      <div className="agent-input" aria-disabled="true">
        <input
          type="text"
          value=""
          readOnly
          disabled
          placeholder="演示模式：请选择上方示例任务"
          aria-label="演示模式输入框（不可输入）"
        />
        <button type="button" disabled aria-label="发送（演示模式不可用）">
          <Send size={14} />
        </button>
      </div>
    </div>
  )
}
