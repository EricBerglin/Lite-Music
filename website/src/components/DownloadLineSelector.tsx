import { useEffect, useId, useRef, useState } from 'react'
import {
  Check,
  ChevronDown,
  ExternalLink,
  Github,
  Globe,
  RefreshCw,
  Server,
  Sparkles,
  X,
  Zap,
} from 'lucide-react'
import { release } from '../config'
import { useDownload } from '../services/download/DownloadContext'
import type { DownloadLineDescriptor, ProbeResult, ProbeStatus } from '../services/download/downloadTypes'
import { formatProbeLatency, formatProbeSpeed } from '../services/download/downloadSelector'
import { EXTERNAL_LINK_PROPS, isSafeReleasePageUrl } from '../utils/url'

function getStatusColorClass(status: ProbeStatus): string {
  switch (status) {
    case 'ok':
      return 'is-green'
    case 'slow':
      return 'is-orange'
    case 'unavailable':
      return 'is-red'
    case 'probing':
      return 'is-blue'
    case 'cors_blocked':
    case 'idle':
    default:
      return 'is-gray'
  }
}

function getStatusText(probe: ProbeResult, line: DownloadLineDescriptor): string {
  switch (probe.status) {
    case 'probing':
      return '检测中…'
    case 'ok': {
      const parts = ['检测正常']
      const latency = formatProbeLatency(probe.ttfbMs)
      const speed = formatProbeSpeed(probe.speedBytesPerSec)
      if (latency) parts.push(latency)
      if (speed) parts.push(speed)
      return parts.join(' · ')
    }
    case 'slow': {
      const parts = ['速度较慢']
      const latency = formatProbeLatency(probe.ttfbMs)
      const speed = formatProbeSpeed(probe.speedBytesPerSec)
      if (latency) parts.push(latency)
      if (speed) parts.push(speed)
      return parts.join(' · ')
    }
    case 'unavailable':
      return probe.reason ? `不可用 · ${probe.reason}` : '已确认不可用'
    case 'cors_blocked':
      return line.kind === 'official' ? '无法测速（可直接下载）' : '无法测速'
    case 'idle':
    default:
      return line.probeable ? '尚未检测' : '无法测速'
  }
}

function LineIcon({ line }: { line: DownloadLineDescriptor }) {
  if (line.kind === 'official') return <Github size={16} aria-hidden="true" />
  if (line.id.includes('cdn')) return <Zap size={16} aria-hidden="true" />
  if (line.kind === 'self_hosted') return <Server size={16} aria-hidden="true" />
  return <Globe size={16} aria-hidden="true" />
}

interface DownloadLineSelectorProps {
  externalOpenRequest?: number
}

export function DownloadLineSelector({ externalOpenRequest = 0 }: DownloadLineSelectorProps) {
  const {
    lines,
    mode,
    recommendedLineId,
    activeTarget,
    probes,
    isProbing,
    downloadFeedback,
    selectAutoMode,
    selectManualLine,
    triggerLazyProbe,
    reprobe,
    dismissFeedback,
  } = useDownload()

  const [open, setOpen] = useState(false)
  const containerRef = useRef<HTMLDivElement>(null)
  const triggerRef = useRef<HTMLButtonElement>(null)
  const panelId = useId()

  useEffect(() => {
    if (externalOpenRequest > 0) {
      setOpen(true)
      triggerLazyProbe()
    }
  }, [externalOpenRequest, triggerLazyProbe])

  // Close on Escape or outside click
  useEffect(() => {
    if (!open) return
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        setOpen(false)
        triggerRef.current?.focus()
      }
    }
    const onPointerDown = (e: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(e.target as Node)) {
        setOpen(false)
      }
    }
    document.addEventListener('keydown', onKeyDown)
    document.addEventListener('mousedown', onPointerDown)
    return () => {
      document.removeEventListener('keydown', onKeyDown)
      document.removeEventListener('mousedown', onPointerDown)
    }
  }, [open])

  if (!activeTarget || lines.length === 0) return null

  const activeLine = activeTarget.line
  const activeProbe = activeTarget.probe
  const recommendedLine = lines.find((l) => l.id === recommendedLineId) ?? lines[0]

  function handleToggle() {
    setOpen((prev) => {
      const next = !prev
      if (next) triggerLazyProbe()
      return next
    })
  }

  return (
    <div className="dl-line-wrap" ref={containerRef}>
      <div className="dl-line-card">
        <div className="dl-line-row">
          <span className="dl-line-label">下载线路</span>
          <button
            ref={triggerRef}
            type="button"
            className={`dl-line-trigger ${open ? 'is-open' : ''}`.trim()}
            aria-expanded={open}
            aria-controls={panelId}
            aria-haspopup="dialog"
            onClick={handleToggle}
          >
            <span>{mode === 'auto' ? '智能选择' : activeLine.name}</span>
            <ChevronDown size={15} aria-hidden="true" />
          </button>
        </div>

        <div className="dl-line-row dl-line-row--status">
          <span className="dl-line-current">
            <span className="dl-line-label">当前线路</span>
            <span className={`dl-status-dot ${getStatusColorClass(activeProbe.status)}`} aria-hidden="true" />
            <strong className="dl-line-current__name">{activeLine.shortName}</strong>
            <small className="dl-line-current__metric">
              {getStatusText(activeProbe, activeLine)}
            </small>
          </span>
          <button
            type="button"
            className={`dl-line-reprobe ${isProbing ? 'is-spinning' : ''}`.trim()}
            onClick={() => void reprobe(true)}
            disabled={isProbing}
            aria-label="重新测速所有下载线路"
          >
            <RefreshCw size={13} aria-hidden="true" />
            <span>{isProbing ? '测速中' : '重新测速'}</span>
          </button>
        </div>
      </div>

      {downloadFeedback?.visible && (
        <div className="dl-feedback" role="status" aria-live="polite">
          <div className="dl-feedback__text">
            已请求通过 <strong>{downloadFeedback.lineName}</strong> 下载（{downloadFeedback.editionLabel}），若未开始请切换线路。
          </div>
          <div className="dl-feedback__actions">
            <button
              type="button"
              className="dl-feedback__btn"
              onClick={() => {
                setOpen(true)
                triggerLazyProbe()
              }}
            >
              切换线路
            </button>
            {isSafeReleasePageUrl(release.releaseUrl) && (
              <a className="dl-feedback__link" href={release.releaseUrl} {...EXTERNAL_LINK_PROPS}>
                GitHub Releases
                <ExternalLink size={12} aria-hidden="true" />
              </a>
            )}
            <button
              type="button"
              className="dl-feedback__close"
              onClick={dismissFeedback}
              aria-label="关闭下载提示"
            >
              <X size={14} aria-hidden="true" />
            </button>
          </div>
        </div>
      )}

      {open && (
        <>
          <div className="dl-line-backdrop" onClick={() => setOpen(false)} aria-hidden="true" />
          <div
            id={panelId}
            className="dl-line-panel"
            role="dialog"
            aria-label="选择下载线路"
          >
            <div className="dl-line-panel__handle" aria-hidden="true" />
            <div className="dl-line-panel__head">
              <div>
                <h4>选择下载线路</h4>
                <p>默认自动选择已校验的可用线路，也可随时手动切换</p>
              </div>
              <button
                type="button"
                className="dl-line-panel__close"
                onClick={() => setOpen(false)}
                aria-label="关闭线路选择面板"
              >
                <X size={16} aria-hidden="true" />
              </button>
            </div>

            <div className="dl-line-options" role="radiogroup" aria-label="下载线路列表">
              <button
                type="button"
                role="radio"
                aria-checked={mode === 'auto'}
                className={`dl-line-option ${mode === 'auto' ? 'is-selected' : ''}`.trim()}
                onClick={() => {
                  selectAutoMode()
                  setOpen(false)
                }}
              >
                <span className="dl-line-option__icon dl-line-option__icon--auto">
                  <Sparkles size={16} aria-hidden="true" />
                </span>
                <span className="dl-line-option__body">
                  <span className="dl-line-option__title">
                    <strong>智能选择</strong>
                    <span className="dl-badge dl-badge--rec">推荐</span>
                  </span>
                  <small className="dl-line-option__meta">
                    当前自动指向：{recommendedLine.name}
                  </small>
                </span>
                <span className="dl-line-option__check" aria-hidden="true">
                  {mode === 'auto' && <Check size={16} />}
                </span>
              </button>

              {lines.map((line) => {
                const probe = probes[line.id] ?? {
                  lineId: line.id,
                  status: 'idle' as const,
                  ttfbMs: null,
                  speedBytesPerSec: null,
                  bytesRead: 0,
                  rangeSupported: false,
                  checkedAt: 0,
                }
                const isSelected = mode === 'manual' && activeLine.id === line.id
                const isRecommended = line.id === recommendedLineId

                return (
                  <button
                    key={line.id}
                    type="button"
                    role="radio"
                    aria-checked={isSelected}
                    className={`dl-line-option ${isSelected ? 'is-selected' : ''}`.trim()}
                    onClick={() => {
                      selectManualLine(line.id)
                      setOpen(false)
                    }}
                  >
                    <span className="dl-line-option__icon">
                      <LineIcon line={line} />
                    </span>
                    <span className="dl-line-option__body">
                      <span className="dl-line-option__title">
                        <strong>{line.name}</strong>
                        {line.kind === 'official' ? (
                          <span className="dl-badge dl-badge--official">官方源</span>
                        ) : (
                          <span className="dl-badge dl-badge--mirror">第三方镜像</span>
                        )}
                        {isRecommended && <span className="dl-badge dl-badge--rec">推荐</span>}
                        {line.kind !== 'official' && !line.verified && (
                          <span className="dl-badge dl-badge--warn">未完成校验</span>
                        )}
                      </span>
                      <small className="dl-line-option__meta">
                        <span
                          className={`dl-status-dot ${getStatusColorClass(probe.status)}`}
                          aria-hidden="true"
                        />
                        <span>{getStatusText(probe, line)}</span>
                      </small>
                    </span>
                    <span className="dl-line-option__check" aria-hidden="true">
                      {isSelected && <Check size={16} />}
                    </span>
                  </button>
                )
              })}
            </div>

            <div className="dl-line-panel__foot">
              <p>第三方镜像由独立服务提供，不保证持续可用；GitHub 官方源始终可选。</p>
              <button
                type="button"
                className={`dl-line-reprobe ${isProbing ? 'is-spinning' : ''}`.trim()}
                onClick={() => void reprobe(true)}
                disabled={isProbing}
              >
                <RefreshCw size={13} aria-hidden="true" />
                <span>{isProbing ? '测速中…' : '重新测速'}</span>
              </button>
            </div>
          </div>
        </>
      )}
    </div>
  )
}
