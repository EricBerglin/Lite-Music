import { prefersReducedMotion } from './theme'

export function scrollToId(id: string, behavior: ScrollBehavior = 'smooth', offset = 76): void {
  const target = document.getElementById(id)
  if (!target) return
  const top = id === 'home' ? 0 : Math.max(0, target.getBoundingClientRect().top + window.scrollY - offset)
  window.scrollTo({ top, behavior: prefersReducedMotion() ? 'auto' : behavior })
}

export function scrollToTop(): void {
  window.scrollTo({ top: 0, behavior: prefersReducedMotion() ? 'auto' : 'smooth' })
}
