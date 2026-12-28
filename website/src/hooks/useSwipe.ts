import { useCallback, useRef, type PointerEvent as ReactPointerEvent } from 'react'

interface SwipeOptions {
  threshold?: number
  /** 在这些元素上开始的拖动不触发翻页，避免与按钮、滑块冲突 */
  ignoreSelector?: string
}

/**
 * 水平滑动手势：同时支持触摸、鼠标拖动与触控笔。
 * 按钮、输入框、链接等交互元素上的手势会被忽略，所有滑动操作都提供按钮替代。
 */
export function useHorizontalSwipe(
  onSwipeLeft: () => void,
  onSwipeRight: () => void,
  options: SwipeOptions = {},
) {
  const { threshold = 44, ignoreSelector = 'button, a, input, select, textarea, [data-no-swipe]' } = options
  const start = useRef<{ x: number; y: number; ignore: boolean } | null>(null)

  const onPointerDown = useCallback(
    (e: ReactPointerEvent<HTMLElement>) => {
      if (e.pointerType === 'mouse' && e.button !== 0) return
      const target = e.target as HTMLElement | null
      const ignore = Boolean(target?.closest(ignoreSelector))
      start.current = { x: e.clientX, y: e.clientY, ignore }
    },
    [ignoreSelector],
  )

  const onPointerUp = useCallback(
    (e: ReactPointerEvent<HTMLElement>) => {
      const s = start.current
      start.current = null
      if (!s || s.ignore) return
      const dx = e.clientX - s.x
      const dy = e.clientY - s.y
      if (Math.abs(dx) < threshold || Math.abs(dx) < Math.abs(dy) * 1.4) return
      if (dx < 0) onSwipeLeft()
      else onSwipeRight()
    },
    [onSwipeLeft, onSwipeRight, threshold],
  )

  const onPointerCancel = useCallback(() => {
    start.current = null
  }, [])

  return { onPointerDown, onPointerUp, onPointerCancel }
}
