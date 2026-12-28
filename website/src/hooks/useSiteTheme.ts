import { useCallback, useEffect, useState } from 'react'
import { applyTheme, getPreferredTheme, persistTheme, type SiteTheme } from '../utils/theme'

export function useSiteTheme() {
  const [theme, setThemeState] = useState<SiteTheme>(() => getPreferredTheme())

  useEffect(() => {
    applyTheme(theme)
  }, [theme])

  const setTheme = useCallback((next: SiteTheme, persist = true) => {
    setThemeState(next)
    applyTheme(next)
    if (persist) persistTheme(next)
  }, [])

  return { theme, setTheme }
}
