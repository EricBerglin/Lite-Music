import { useRef, type CSSProperties, type ReactNode } from 'react'
import { useInView, usePrefersReducedMotion } from '../hooks/useInView'

interface RevealProps {
  children: ReactNode
  className?: string
  variant?: 'up' | 'left' | 'right' | 'scale' | 'fade'
  delay?: number
  threshold?: number
  as?: 'div' | 'section' | 'article' | 'li' | 'header' | 'figure'
}

/** 进入视口时触发的分层入场动画，支持 prefers-reduced-motion。 */
export function Reveal({ children, className = '', variant = 'up', delay = 0, threshold = 0.1, as = 'div' }: RevealProps) {
  const ref = useRef<HTMLElement | null>(null)
  const reduced = usePrefersReducedMotion()
  const inView = useInView(ref, { once: true, threshold, rootMargin: '0px 0px -7% 0px' })
  const Tag = as
  return (
    <Tag
      ref={ref as never}
      className={`reveal reveal--${variant} ${inView || reduced ? 'is-visible' : ''} ${className}`.trim()}
      style={{ '--reveal-delay': `${delay}ms` } as CSSProperties}
    >
      {children}
    </Tag>
  )
}
