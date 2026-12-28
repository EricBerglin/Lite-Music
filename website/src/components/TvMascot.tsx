import { useState } from 'react'

export type TvExpression = 'happy' | 'wink' | 'love' | 'sleepy' | 'wow'

const EXPRESSION_LABELS: Record<TvExpression, string> = {
  happy: '开心',
  wink: '眨眼',
  love: '心动',
  sleepy: '困困',
  wow: '惊喜',
}

const CYCLE: TvExpression[] = ['happy', 'wink', 'love', 'wow', 'sleepy']

interface TvMascotProps {
  size?: number
  expression?: TvExpression
  interactive?: boolean
  className?: string
  /** 由外部控制时，点击后回调下一个表情；不传则内部自行循环 */
  onCycle?: (next: TvExpression, current: TvExpression) => void
}

/**
 * MikuMiku 小电视吉祥物：浅蓝、白色与深色描边，表情由 SVG 实时绘制。
 * 鼠标经过时眨眼，点击可循环切换表情。
 */
export function TvMascot({ size = 120, expression, interactive = false, className = '', onCycle }: TvMascotProps) {
  const [inner, setInner] = useState<TvExpression>('wink')
  const current = expression ?? inner
  const label = `MikuMiku 小电视吉祥物，当前表情：${EXPRESSION_LABELS[current]}`

  function cycle() {
    const next = CYCLE[(CYCLE.indexOf(current) + 1) % CYCLE.length]
    if (expression === undefined) setInner(next)
    onCycle?.(next, current)
  }

  const svg = (
    <svg
      className={`tv-svg ${className}`.trim()}
      width={size}
      height={size * 0.9}
      viewBox="0 0 160 144"
      role={interactive ? undefined : 'img'}
      aria-label={interactive ? undefined : label}
      aria-hidden={interactive ? true : undefined}
    >
      <defs>
        <linearGradient id="tv-body" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0%" stopColor="#DDF3FF" />
          <stop offset="52%" stopColor="#B9DFFF" />
          <stop offset="100%" stopColor="#9CCBFA" />
        </linearGradient>
        <linearGradient id="tv-screen" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor="#FFFFFF" />
          <stop offset="100%" stopColor="#F3F9FF" />
        </linearGradient>
        <radialGradient id="tv-blush" cx="50%" cy="50%" r="50%">
          <stop offset="0%" stopColor="#FF7FAE" stopOpacity="0.65" />
          <stop offset="100%" stopColor="#FF7FAE" stopOpacity="0" />
        </radialGradient>
      </defs>

      {/* 天线 */}
      <g stroke="#1D2B3A" strokeWidth="4.5" strokeLinecap="round" fill="none">
        <path d="M68 44 L52 23" />
        <path d="M92 44 L108 23" />
      </g>
      <circle cx="51" cy="21" r="5.5" fill="#1D2B3A" />
      <circle cx="109" cy="21" r="5.5" fill="#1D2B3A" />

      {/* 脚 */}
      <rect x="49" y="112" width="15" height="15" rx="7" fill="#1D2B3A" />
      <rect x="96" y="112" width="15" height="15" rx="7" fill="#1D2B3A" />
      <rect x="52" y="115" width="9" height="8" rx="4" fill="#FFFFFF" />
      <rect x="99" y="115" width="9" height="8" rx="4" fill="#FFFFFF" />

      {/* 机身 */}
      <rect x="21" y="40" width="118" height="80" rx="22" fill="url(#tv-body)" stroke="#1D2B3A" strokeWidth="5" />
      <rect x="31" y="50" width="98" height="60" rx="14" fill="url(#tv-screen)" stroke="#1D2B3A" strokeWidth="4.5" />

      {/* 腮红 */}
      <ellipse cx="50" cy="94" rx="10" ry="6" fill="url(#tv-blush)" />
      <ellipse cx="110" cy="94" rx="10" ry="6" fill="url(#tv-blush)" />

      {/* 表情组：hover 时整体眨眼 */}
      <g className="tv-eyes" fill="#1D2B3A" stroke="#1D2B3A" strokeLinecap="round" strokeLinejoin="round">
        {current === 'happy' && (
          <>
            <path d="M50 79 Q57 70 64 79" fill="none" strokeWidth="4.5" />
            <path d="M96 79 Q103 70 110 79" fill="none" strokeWidth="4.5" />
            <path d="M72 91 Q80 99 88 91" fill="none" strokeWidth="4" />
          </>
        )}
        {current === 'wink' && (
          <>
            <ellipse cx="57" cy="79" rx="5.2" ry="8.4" stroke="none" />
            <path d="M95 79 L108 72 M95 79 L108 86" fill="none" strokeWidth="5" />
            <path d="M74 91 Q80 98 86 91" fill="none" strokeWidth="4" />
          </>
        )}
        {current === 'love' && (
          <>
            <path d="M57 84 C50 78 48 72 53 68 C57 65 60 68 61 71 C62 68 65 65 69 68 C74 72 64 84 57 84 Z" stroke="none" fill="#FF4D8D" />
            <path d="M103 84 C96 78 94 72 99 68 C103 65 106 68 107 71 C108 68 111 65 115 68 C120 72 110 84 103 84 Z" stroke="none" fill="#FF4D8D" />
            <path d="M74 92 Q80 101 86 92" fill="none" strokeWidth="4" />
          </>
        )}
        {current === 'wow' && (
          <>
            <circle cx="57" cy="78" r="6.5" fill="#FFFFFF" strokeWidth="3.5" />
            <circle cx="103" cy="78" r="6.5" fill="#FFFFFF" strokeWidth="3.5" />
            <circle cx="58" cy="79" r="2.8" stroke="none" />
            <circle cx="102" cy="79" r="2.8" stroke="none" />
            <ellipse cx="80" cy="93" rx="5" ry="6" fill="#FF4D8D" stroke="none" />
          </>
        )}
        {current === 'sleepy' && (
          <>
            <path d="M50 79 Q57 84 64 79" fill="none" strokeWidth="4.5" />
            <path d="M96 79 Q103 84 110 79" fill="none" strokeWidth="4.5" />
            <path d="M76 93 Q80 90 84 93" fill="none" strokeWidth="3.5" />
          </>
        )}
      </g>

      {/* 小装饰 */}
      {current === 'love' && (
        <g fill="#FF4D8D">
          <path d="M22 32 C17 27 18 22 22 22 C25 22 26 25 26 25 C26 25 27 22 30 22 C34 22 35 27 30 32 L26 36 Z" opacity="0.9" />
        </g>
      )}
      {current === 'sleepy' && (
        <g fill="#6C8FB8" fontFamily="Arial, sans-serif" fontWeight="700" fontSize="10">
          <text x="124" y="34">z</text>
          <text x="133" y="24" fontSize="8">z</text>
        </g>
      )}
      {current === 'wow' && (
        <g stroke="#FFC94D" strokeWidth="3" strokeLinecap="round">
          <path d="M132 44 L132 54 M127 49 L137 49" />
        </g>
      )}
    </svg>
  )

  if (!interactive) {
    return <span className={`tv-mascot tv-mascot--static ${className}`.trim()}>{svg}</span>
  }

  return (
    <button
      type="button"
      className={`tv-mascot tv-mascot--interactive ${className}`.trim()}
      onClick={cycle}
      aria-label={`${label}，点击切换表情`}
      title="点我切换表情"
    >
      {svg}
    </button>
  )
}

export function nextTvExpression(current: TvExpression): TvExpression {
  return CYCLE[(CYCLE.indexOf(current) + 1) % CYCLE.length]
}

export function tvExpressionLabel(expr: TvExpression): string {
  return EXPRESSION_LABELS[expr]
}
