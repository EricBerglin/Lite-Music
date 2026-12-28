import { lazy, Suspense, useEffect } from 'react'
import { Route, Routes, useLocation } from 'react-router-dom'
import { Header } from './components/Header'
import { Footer } from './components/Footer'
import { BackToTop, MobileDownloadBar } from './components/FloatingUI'
import { SakuraEffect } from './components/SakuraEffect'
import { DownloadProvider } from './services/download/DownloadContext'
import HomePage from './pages/HomePage'
import { scrollToId } from './utils/scroll'

const ChangelogPage = lazy(() => import('./pages/ChangelogPage'))
const HelpPage = lazy(() => import('./pages/HelpPage'))
const PrivacyPage = lazy(() => import('./pages/PrivacyPage'))
const OpenSourcePage = lazy(() => import('./pages/OpenSourcePage'))
const NotFoundPage = lazy(() => import('./pages/NotFoundPage'))

function ScrollManager() {
  const { pathname, hash } = useLocation()
  useEffect(() => {
    if (!hash) {
      window.scrollTo({ top: 0, left: 0, behavior: 'auto' })
      return
    }
    const id = decodeURIComponent(hash.slice(1))
    let tries = 0
    let timer: number | undefined
    const attempt = () => {
      if (document.getElementById(id)) {
        scrollToId(id, 'auto', 76)
      } else if (tries < 30) {
        tries += 1
        timer = window.setTimeout(attempt, 80)
      }
    }
    timer = window.setTimeout(attempt, 0)
    return () => {
      if (timer) window.clearTimeout(timer)
    }
  }, [pathname, hash])
  return null
}

function PageLoading() {
  return (
    <div className="page-loading" role="status" aria-live="polite">
      <span className="status-dot" aria-hidden="true" />
      正在加载页面…
    </div>
  )
}

export default function App() {
  return (
    <DownloadProvider>
      <a className="skip-link" href="#main">
        跳到主要内容
      </a>
      <ScrollManager />
      <SakuraEffect />
      <Header />
      <main id="main">
        <Suspense fallback={<PageLoading />}>
          <Routes>
            <Route path="/" element={<HomePage />} />
            <Route path="/changelog" element={<ChangelogPage />} />
            <Route path="/help" element={<HelpPage />} />
            <Route path="/privacy" element={<PrivacyPage />} />
            <Route path="/opensource" element={<OpenSourcePage />} />
            <Route path="*" element={<NotFoundPage />} />
          </Routes>
        </Suspense>
      </main>
      <Footer />
      <MobileDownloadBar />
      <BackToTop />
    </DownloadProvider>
  )
}
