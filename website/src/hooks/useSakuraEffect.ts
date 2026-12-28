import { useCallback, useEffect, useState } from 'react'

const STORAGE_KEY = 'mikumiku-sakura'
const SYNC_EVENT = 'mikumiku:sakura-change'

function readInitialEnabled(): boolean {
  if (typeof window === 'undefined') return true
  try {
    const saved = window.localStorage.getItem(STORAGE_KEY)
    if (saved === 'off') return false
    if (saved === 'on') return true
  } catch {
    // Ignore storage access restrictions
  }
  return true
}

export function useSakuraEffect() {
  const [enabled, setEnabledState] = useState<boolean>(() => readInitialEnabled())

  useEffect(() => {
    const onSync = (e: Event) => {
      const custom = e as CustomEvent<boolean>
      if (typeof custom.detail === 'boolean') {
        setEnabledState(custom.detail)
      }
    }
    window.addEventListener(SYNC_EVENT, onSync)
    return () => window.removeEventListener(SYNC_EVENT, onSync)
  }, [])

  const setEnabled = useCallback((next: boolean) => {
    setEnabledState(next)
    try {
      window.localStorage.setItem(STORAGE_KEY, next ? 'on' : 'off')
    } catch {
      // Ignore storage access restrictions
    }
    window.dispatchEvent(new CustomEvent(SYNC_EVENT, { detail: next }))
  }, [])

  const toggle = useCallback(() => {
    setEnabled(!enabled)
  }, [enabled, setEnabled])

  return { enabled, setEnabled, toggle }
}
