export type SiteTheme = 'light' | 'dark'

const STORAGE_KEY = 'mikumiku-site-theme'

export function getPreferredTheme(): SiteTheme {
  if (typeof window === 'undefined') return 'light'
  try {
    const saved = window.localStorage.getItem(STORAGE_KEY)
    if (saved === 'light' || saved === 'dark') return saved
  } catch {
    // 忽略隐私模式下的存储异常
  }
  return window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light'
}

export function applyTheme(theme: SiteTheme): void {
  const root = document.documentElement
  root.dataset.theme = theme
  root.style.colorScheme = theme
  const meta = document.querySelector('meta[name="theme-color"]')
  if (meta) {
    meta.setAttribute('content', theme === 'dark' ? '#0E0B12' : '#FFF7FA')
  }
}

export function persistTheme(theme: SiteTheme): void {
  try {
    window.localStorage.setItem(STORAGE_KEY, theme)
  } catch {
    // ignore
  }
}

export function prefersReducedMotion(): boolean {
  return typeof window !== 'undefined' && window.matchMedia('(prefers-reduced-motion: reduce)').matches
}

/**
 * 使用 View Transitions API 从点击位置做圆形扩散过渡。
 * 浏览器不支持或用户偏好减少动态效果时，直接执行状态更新。
 */
export function runCircularReveal(x: number, y: number, update: () => void): void {
  const doc = document as Document & {
    startViewTransition?: (callback: () => void | Promise<void>) => ViewTransition
  }
  if (typeof doc.startViewTransition !== 'function' || prefersReducedMotion()) {
    update()
    return
  }
  const transition = doc.startViewTransition(() => {
    update()
  })
  const radius = Math.hypot(Math.max(x, window.innerWidth - x), Math.max(y, window.innerHeight - y))
  transition.ready
    .then(() => {
      document.documentElement.animate(
        {
          clipPath: [`circle(0px at ${x}px ${y}px)`, `circle(${radius}px at ${x}px ${y}px)`],
        },
        {
          duration: 560,
          easing: 'cubic-bezier(0.22, 1, 0.36, 1)',
          pseudoElement: '::view-transition-new(root)',
        },
      )
    })
    .catch(() => {
      // 动画被跳过时不影响主题切换本身
    })
}
