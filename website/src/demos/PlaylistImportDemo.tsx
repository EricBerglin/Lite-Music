import { useEffect, useRef, useState, type CSSProperties } from 'react'
import { ArrowRight, Check, Headphones, Loader2, Music, Play, RotateCw, Sparkles } from 'lucide-react'
import { importPlatforms, importSamples } from '../data/music'
import { useDemoActive } from '../hooks/useInView'

const ROW_THRESHOLDS = [22, 32, 48, 58, 76, 86]
const PLATFORM_DONE = { netease: 26, qq: 58, kugou: 86 } as const
const STEPS = ['读取外部歌单', '匹配 B 站音源', '同名精准锁源', '写入本机歌单']

function stepIndexFor(progress: number): number {
  if (progress < 26) return 0
  if (progress < 72) return 1
  if (progress < 90) return 2
  return 3
}

export function PlaylistImportDemo() {
  const rootRef = useRef<HTMLDivElement>(null)
  const active = useDemoActive(rootRef, 0.06)
  const [status, setStatus] = useState<'idle' | 'running' | 'done'>('idle')
  const [progress, setProgress] = useState(0)

  useEffect(() => {
    if (status !== 'running' || !active) return
    const timer = window.setInterval(() => {
      setProgress((p) => Math.min(100, p + 2.4))
    }, 110)
    return () => window.clearInterval(timer)
  }, [status, active])

  useEffect(() => {
    if (status === 'running' && progress >= 100) setStatus('done')
  }, [status, progress])

  const totalCount = importPlatforms.reduce((sum, p) => sum + p.count, 0)
  const running = status === 'running'
  const done = status === 'done'
  const matched = done ? totalCount : Math.round((totalCount * progress) / 100)
  const stepIdx = done ? STEPS.length : stepIndexFor(progress)
  const visibleRows = done ? importSamples.length : importSamples.filter((_, i) => progress >= ROW_THRESHOLDS[i]).length

  function start() {
    setProgress(0)
    setStatus('running')
  }

  const statusText = done
    ? `匹配完成：${totalCount} 首已写入 MikuMiku 歌单（本地演示）`
    : running
      ? `${STEPS[Math.min(stepIdx, STEPS.length - 1)]}… 已匹配 ${matched} / ${totalCount} 首`
      : `等待开始：3 个平台共 ${totalCount} 首样例曲目`

  return (
    <div className={`pi-panel ${running ? 'is-running' : ''} ${done ? 'is-done' : ''}`.trim()} ref={rootRef}>
      <div className="pi-panel__head">
        <div>
          <span className="demo-badge">
            <span className="status-dot" aria-hidden="true" />
            歌单导入演示 · 本地样例
          </span>
          <h3>把散落在各处的歌单，带回同一个地方。</h3>
          <p>网易云音乐、QQ 音乐、酷狗音乐歌单，按批次匹配 B 站音源，单批最多 300 首。</p>
        </div>
        <button
          type="button"
          className={`btn ${done ? 'btn-outline' : 'btn-primary'} pi-start`}
          onClick={start}
          disabled={running}
        >
          {running ? (
            <>
              <Loader2 size={16} className="is-spinning" aria-hidden="true" />
              正在匹配…
            </>
          ) : done ? (
            <>
              <RotateCw size={16} aria-hidden="true" />
              重新演示
            </>
          ) : (
            <>
              <Play size={16} fill="currentColor" aria-hidden="true" />
              开始导入演示
            </>
          )}
        </button>
      </div>

      <div className="pi-stage">
        <div className="pi-platforms" aria-label="外部歌单平台">
          {importPlatforms.map((p) => {
            const platformDone = done || progress >= PLATFORM_DONE[p.id]
            const platformActive = running && !platformDone && stepIdx >= 0
            const platformMatched = done ? p.count : Math.min(p.count, Math.round((p.count * progress) / 100))
            const Icon = p.id === 'netease' ? Music : p.id === 'qq' ? Sparkles : Headphones
            return (
              <div
                key={p.id}
                className={`pi-platform ${platformDone ? 'is-done' : ''} ${platformActive ? 'is-active' : ''}`.trim()}
                style={{ '--platform-color': p.color } as CSSProperties}
              >
                <span className="pi-platform__icon">
                  <Icon size={18} aria-hidden="true" />
                </span>
                <span className="pi-platform__text">
                  <strong>{p.name}</strong>
                  <small>
                    {platformDone ? `已读取 ${p.count} 首` : running ? `${platformMatched} / ${p.count} 首` : `${p.count} 首样例`}
                  </small>
                </span>
                <span className="pi-platform__state" aria-hidden="true">
                  {platformDone ? <Check size={13} /> : running ? <Loader2 size={13} className="is-spinning" /> : null}
                </span>
              </div>
            )
          })}
        </div>

        <div className="pi-flow" aria-hidden="true">
          {[0, 1, 2].map((i) => (
            <div key={i} className="pi-flow__track" style={{ top: `${24 + i * 26}%` }}>
              <span className="pi-flow__dash" />
              <span className="pi-flow__dot" style={{ animationDelay: `${i * 0.24}s` }} />
            </div>
          ))}
          <div className="pi-flow__badge">
            <ArrowRight size={15} />
          </div>
        </div>

        <div className="pi-target">
          <div className="pi-target__head">
            <div className="pi-target__brand">
              <img src="/icons/app-icon.png" width={26} height={26} alt="" />
              <div>
                <strong>MikuMiku 歌单</strong>
                <small>我的自建歌单 · 演示</small>
              </div>
            </div>
            <span className="pi-target__count">
              {matched}
              <small> / {totalCount} 首</small>
            </span>
          </div>
          <div className="pi-progress" role="progressbar" aria-valuemin={0} aria-valuemax={100} aria-valuenow={Math.round(progress)} aria-label="歌单导入进度">
            <span style={{ width: `${progress}%` }} />
          </div>
          <ul className="pi-rows">
            {importSamples.map((row, i) => {
              const visible = i < visibleRows
              const platform = importPlatforms.find((p) => p.id === row.platform)
              return (
                <li key={row.id} className={`pi-row ${visible ? 'is-visible' : ''}`.trim()}>
                  <span className="pi-row__dot" style={{ background: platform?.color }} aria-hidden="true" />
                  <span className="pi-row__text">
                    <strong>{row.title}</strong>
                    <small>
                      {row.artist} · 来自 {platform?.short}
                    </small>
                  </span>
                  {visible ? (
                    <span className="pi-row__match">
                      {row.locked && <b>精准锁源</b>}
                      <span>{row.match}</span>
                      <small>{row.confidence}%</small>
                    </span>
                  ) : (
                    <span className="pi-row__wait">
                      <i />
                      <i />
                    </span>
                  )}
                </li>
              )
            })}
          </ul>
        </div>
      </div>

      <div className="pi-status" role="status" aria-live="polite">
        <span className="pi-status__steps">
          {STEPS.map((s, i) => (
            <span key={s} className={`${done || i < stepIdx ? 'is-done' : ''} ${running && i === stepIdx ? 'is-active' : ''}`.trim()}>
              {done || i < stepIdx ? <Check size={11} aria-hidden="true" /> : <i aria-hidden="true">{i + 1}</i>}
              {s}
            </span>
          ))}
        </span>
        <span className="pi-status__text">{statusText}</span>
      </div>
      <p className="pi-footnote">
        说明：演示展示的是从外部平台读取歌单并匹配到本机自建歌单的过程，不是实时双向同步，也不会回写外部平台；实际成功率受歌单公开状态、账号权限与音源可用性影响。
      </p>
    </div>
  )
}
