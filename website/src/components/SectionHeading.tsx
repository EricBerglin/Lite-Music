import type { ReactNode } from 'react'

interface SectionHeadingProps {
  index: string
  kicker: string
  title: ReactNode
  description?: ReactNode
  align?: 'left' | 'center'
  tone?: 'default' | 'light'
  className?: string
}

export function SectionHeading({
  index,
  kicker,
  title,
  description,
  align = 'left',
  tone = 'default',
  className = '',
}: SectionHeadingProps) {
  return (
    <div className={`section-head section-head--${align} section-head--${tone} ${className}`.trim()}>
      <div className="kicker">
        <span className="kicker__index">{index}</span>
        <span className="kicker__line" aria-hidden="true" />
        <span className="kicker__label">{kicker}</span>
      </div>
      <h2 className="section-head__title">{title}</h2>
      {description && <p className="section-head__desc">{description}</p>}
    </div>
  )
}
