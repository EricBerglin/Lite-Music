import { useEffect, useMemo, useRef, useState, type FormEvent } from 'react'
import {
  ArrowLeft,
  Bell,
  BookOpen,
  Camera,
  Check,
  Clock,
  Download,
  FileText,
  History,
  LayoutGrid,
  MapPin,
  Mic,
  Moon,
  Plus,
  Search,
  Shield,
  ShieldCheck,
  Sparkles,
  Star,
  Sun,
  Trash2,
  X,
} from 'lucide-react'
import { DemoArt } from '../components/DemoArt'

type BrowserPage =
  | { type: 'home' }
  | { type: 'article' }
  | { type: 'search'; query: string; engine: string }

interface BrowserTab {
  id: string
  title: string
  page: BrowserPage
}

interface HistoryEntry {
  id: string
  title: string
  page: BrowserPage
  time: string
}

interface BookmarkEntry {
  key: string
  title: string
  page: BrowserPage
}

type PanelId = 'menu' | 'history' | 'bookmarks' | 'downloads' | 'permissions' | 'ai' | null

const ENGINES = ['Miku 搜索', '必应', '百度', 'DuckDuckGo']
const ARTICLE_TITLE = '把喜欢的事，做成每天的小事'
const ARTICLE_PARAGRAPHS = [
  '很多工具喜欢把「更多」当成答案：更多入口、更多提醒、更多需要决定的事情。但真正让人愿意每天打开的，往往不是功能的数量，而是打开之后那种熟悉的顺手。',
  '我们做 MikuMiku 的时候，先问了自己一个问题：如果用户只想听一首歌，他需要经过几步？于是首页被收拢成一张干净的白卡，每日推荐、心动模式和红心收藏都在拇指自然抵达的地方。',
  '阅读也是如此。当一篇文章进入阅读模式，导航、广告位和无关按钮都应该退到后面，留下标题、正文与适当的留白。好的阅读体验不是把网页变漂亮，而是让注意力回到文字本身。',
  '浏览器不应该成为另一个需要学习的小系统。极简的起始页、清楚的标签页、随时可以呼出的菜单，以及一个只在你主动点击时才出现的 AI 助手，这些已经足够。',
  '最后，所有喜欢的事情都值得被认真对待：听歌时认真听，阅读时认真读，专注时认真专注。工具最好的样子，是让你几乎感觉不到它的存在。',
]

const AI_SUMMARY = [
  '文章从「更少但更顺手」的产品观出发，讨论首页如何围绕高频动作做减法。',
  '阅读模式通过隐藏导航与广告，把注意力交还给标题、正文与留白。',
  '浏览器与 AI 助手都应保持克制：菜单按需呼出，AI 只在用户主动点击后出现。',
]

const RESULT_SNIPPETS = [
  '从产品设计角度整理高频动作与界面减法，适合作为本次搜索的延伸阅读。',
  '一篇关于阅读模式、起始页与克制交互的本地演示文章，支持夜间模式与 AI 摘要。',
  '围绕音乐、阅读与专注体验的设计手记，包含离线保存与无痕浏览示例。',
]

function pageTitle(page: BrowserPage): string {
  if (page.type === 'home') return '起始页'
  if (page.type === 'article') return ARTICLE_TITLE
  return `搜索：${page.query}`
}

function pageUrl(page: BrowserPage): string {
  if (page.type === 'home') return 'mikumiku.local/start'
  if (page.type === 'article') return 'mikumiku.local/notes/a-quiet-daily-life'
  return `mikumiku.local/search?q=${encodeURIComponent(page.query)}`
}

function bookmarkKey(page: BrowserPage): string {
  if (page.type === 'home') return 'home'
  if (page.type === 'article') return 'article'
  return `search:${page.query}`
}

function nowTime(): string {
  return new Date().toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit', hour12: false })
}

export function BrowserDemo() {
  const [tabs, setTabs] = useState<BrowserTab[]>([{ id: 't1', title: '起始页', page: { type: 'home' } }])
  const [activeId, setActiveId] = useState('t1')
  const [panel, setPanel] = useState<PanelId>(null)
  const [history, setHistory] = useState<HistoryEntry[]>([])
  const [bookmarks, setBookmarks] = useState<BookmarkEntry[]>([])
  const [engine, setEngine] = useState(ENGINES[0])
  const [homeQuery, setHomeQuery] = useState('')
  const [readingMode, setReadingMode] = useState(false)
  const [nightMode, setNightMode] = useState(false)
  const [adBlock, setAdBlock] = useState(true)
  const [incognito, setIncognito] = useState(false)
  const [savedOffline, setSavedOffline] = useState(false)
  const [offlineTime, setOfflineTime] = useState('')
  const [permissions, setPermissions] = useState({ location: false, camera: false, mic: false, notify: false })
  const [aiLoading, setAiLoading] = useState(false)
  const [notice, setNotice] = useState('')
  const tabSeq = useRef(1)
  const noticeTimer = useRef<number | null>(null)
  const aiTimer = useRef<number | null>(null)

  const activeTab = tabs.find((t) => t.id === activeId) ?? tabs[0]
  const page = activeTab.page
  const isArticle = page.type === 'article'
  const currentKey = bookmarkKey(page)
  const isBookmarked = bookmarks.some((b) => b.key === currentKey)
  const contentRef = useRef<HTMLDivElement>(null)

  useEffect(() => {
    return () => {
      if (noticeTimer.current) window.clearTimeout(noticeTimer.current)
      if (aiTimer.current) window.clearTimeout(aiTimer.current)
    }
  }, [])

  useEffect(() => {
    const onKey = (e: globalThis.KeyboardEvent) => {
      if (e.key === 'Escape') setPanel(null)
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [])

  function flash(message: string) {
    setNotice(message)
    if (noticeTimer.current) window.clearTimeout(noticeTimer.current)
    noticeTimer.current = window.setTimeout(() => setNotice(''), 2200)
  }

  function navigate(next: BrowserPage, options: { newTab?: boolean } = {}) {
    const title = pageTitle(next)
    if (options.newTab) {
      tabSeq.current += 1
      const id = `t${tabSeq.current}`
      setTabs((prev) => [...prev, { id, title, page: next }])
      setActiveId(id)
    } else {
      setTabs((prev) => prev.map((t) => (t.id === activeId ? { ...t, title, page: next } : t)))
    }
    setPanel(null)
    setReadingMode(false)
    setAiLoading(false)
    if (!incognito) {
      setHistory((prev) => {
        const entry: HistoryEntry = { id: `h${Date.now()}-${prev.length}`, title, page: next, time: nowTime() }
        return [entry, ...prev.filter((h) => h.title !== title)].slice(0, 20)
      })
    }
    window.setTimeout(() => contentRef.current?.scrollTo({ top: 0 }), 0)
  }

  function submitSearch(e: FormEvent, query: string, fromHome = false) {
    e.preventDefault()
    const q = query.trim()
    if (!q) {
      flash('请输入搜索关键词')
      return
    }
    if (fromHome) setHomeQuery(q)
    navigate({ type: 'search', query: q, engine })
  }

  function newTab() {
    tabSeq.current += 1
    const id = `t${tabSeq.current}`
    setTabs((prev) => [...prev, { id, title: '起始页', page: { type: 'home' } }])
    setActiveId(id)
    setPanel(null)
    setReadingMode(false)
  }

  function closeTab(id: string) {
    if (tabs.length <= 1) {
      setTabs([{ id: 't-home', title: '起始页', page: { type: 'home' } }])
      setActiveId('t-home')
    } else {
      const idx = tabs.findIndex((t) => t.id === id)
      const next = tabs.filter((t) => t.id !== id)
      setTabs(next)
      if (id === activeId) {
        const fallback = next[Math.max(0, idx - 1)] ?? next[0]
        setActiveId(fallback.id)
      }
    }
    setReadingMode(false)
    setPanel(null)
  }

  function switchTab(id: string) {
    setActiveId(id)
    setPanel(null)
    setReadingMode(false)
    setAiLoading(false)
  }

  function toggleBookmark() {
    if (isBookmarked) {
      setBookmarks((prev) => prev.filter((b) => b.key !== currentKey))
      flash('已取消收藏当前页面')
    } else {
      setBookmarks((prev) => [...prev, { key: currentKey, title: pageTitle(page), page }])
      flash('已收藏当前页面')
    }
  }

  function toggleIncognito() {
    if (incognito) {
      setIncognito(false)
      flash('已退出无痕浏览，本次会话记录已丢弃')
    } else {
      setIncognito(true)
      flash('已开启无痕浏览：不记录历史，AI 不读取页面')
    }
  }

  function toggleReadingMode() {
    if (!isArticle) {
      flash('阅读模式仅在文章页可用')
      return
    }
    setReadingMode((v) => {
      flash(v ? '已退出阅读模式' : '已进入阅读模式，隐藏干扰元素')
      return !v
    })
    setPanel(null)
  }

  function saveOffline() {
    if (!isArticle) {
      flash('请先打开一篇文章')
      return
    }
    if (savedOffline) {
      setSavedOffline(false)
      flash('已移除离线保存的文章')
    } else {
      setSavedOffline(true)
      setOfflineTime(nowTime())
      flash('已保存到离线阅读（演示）')
    }
    setPanel(null)
  }

  function openPanel(next: PanelId) {
    setPanel(next)
    if (next === 'ai') {
      if (aiTimer.current) window.clearTimeout(aiTimer.current)
      if (isArticle) {
        setAiLoading(true)
        aiTimer.current = window.setTimeout(() => setAiLoading(false), 900)
      } else {
        setAiLoading(false)
      }
    }
  }

  function clearHistory() {
    setHistory([])
    flash(incognito ? '无痕模式下不保存历史' : '已清空浏览历史')
  }

  const results = useMemo(() => {
    if (page.type !== 'search') return []
    return [0, 1, 2].map((i) => ({
      id: i,
      title: i === 0 ? `${page.query} · 设计手记` : i === 1 ? `${page.query} 与安静的工具` : `关于「${page.query}」的三点思考`,
      url: `mikumiku.local/notes/${i + 1}`,
      snippet: RESULT_SNIPPETS[i],
    }))
  }, [page])

  const readerSnippet = ARTICLE_PARAGRAPHS.slice(0, readingMode ? ARTICLE_PARAGRAPHS.length : 3)

  return (
    <div className={`browser-window ${nightMode ? 'is-night' : ''} ${incognito ? 'is-incognito' : ''}`.trim()}>
      {/* 标签栏 */}
      <div className="browser-tabs">
        <div className="browser-dots" aria-hidden="true">
          <i />
          <i />
          <i />
        </div>
        <div className="browser-tablist" role="tablist" aria-label="浏览器标签页">
          {tabs.map((t) => (
            <div key={t.id} className={`browser-tab ${t.id === activeId ? 'is-active' : ''}`.trim()}>
              <button
                type="button"
                role="tab"
                aria-selected={t.id === activeId}
                className="browser-tab__main"
                onClick={() => switchTab(t.id)}
              >
                {t.page.type === 'home' ? <LayoutGrid size={12} aria-hidden="true" /> : t.page.type === 'search' ? <Search size={12} aria-hidden="true" /> : <FileText size={12} aria-hidden="true" />}
                <span>{t.title}</span>
              </button>
              <button type="button" className="browser-tab__close" onClick={() => closeTab(t.id)} aria-label={`关闭标签页：${t.title}`}>
                <X size={11} />
              </button>
            </div>
          ))}
        </div>
        <button type="button" className="browser-newtab" onClick={newTab} aria-label="新建标签页">
          <Plus size={15} />
        </button>
        {incognito && (
          <span className="browser-incognito-tag">
            <Shield size={12} aria-hidden="true" />
            无痕
          </span>
        )}
      </div>

      {/* 地址栏 */}
      <div className="browser-bar">
        <button
          type="button"
          className="browser-bar__btn browser-bar__menu"
          onClick={() => setPanel(panel === 'menu' ? null : 'menu')}
          aria-label="打开浏览器菜单"
          aria-expanded={panel === 'menu'}
        >
          <LayoutGrid size={17} />
        </button>
        <button
          type="button"
          className="browser-bar__btn browser-bar__back"
          onClick={() => navigate({ type: 'home' })}
          disabled={page.type === 'home'}
          aria-label="返回起始页"
        >
          <ArrowLeft size={17} />
        </button>
        <div className="browser-address" title={pageUrl(page)}>
          {incognito ? <Shield size={13} aria-hidden="true" /> : <ShieldCheck size={13} aria-hidden="true" />}
          <span className="browser-address__url">{pageUrl(page)}</span>
          {isArticle && (
            <button
              type="button"
              className={`browser-address__reader ${readingMode ? 'is-active' : ''}`.trim()}
              onClick={toggleReadingMode}
              aria-pressed={readingMode}
              aria-label={readingMode ? '退出阅读模式' : '开启阅读模式'}
              title="阅读模式"
            >
              <BookOpen size={14} />
            </button>
          )}
        </div>
        <button
          type="button"
          className={`browser-bar__btn ${isBookmarked ? 'is-active' : ''}`.trim()}
          onClick={toggleBookmark}
          aria-label={isBookmarked ? '取消收藏当前页面' : '收藏当前页面'}
          aria-pressed={isBookmarked}
          title="收藏"
        >
          <Star size={17} fill={isBookmarked ? 'currentColor' : 'none'} />
        </button>
        <button
          type="button"
          className="browser-bar__btn browser-quick--secondary"
          onClick={() => openPanel(panel === 'history' ? null : 'history')}
          aria-label="浏览历史"
          title="历史"
        >
          <History size={17} />
        </button>
        <button
          type="button"
          className="browser-bar__btn browser-quick--secondary"
          onClick={() => openPanel(panel === 'downloads' ? null : 'downloads')}
          aria-label="下载管理"
          title="下载"
        >
          <Download size={17} />
        </button>
        <button
          type="button"
          className={`browser-bar__btn ${panel === 'ai' ? 'is-active' : ''}`.trim()}
          onClick={() => openPanel(panel === 'ai' ? null : 'ai')}
          aria-label="AI 网页总结"
          aria-expanded={panel === 'ai'}
          title="AI 网页助手"
        >
          <Sparkles size={17} />
        </button>
        <button
          type="button"
          className={`browser-bar__btn ${nightMode ? 'is-active' : ''}`.trim()}
          onClick={() => {
            setNightMode((v) => !v)
            flash(nightMode ? '已关闭网页深色模式' : '已开启网页深色模式')
          }}
          aria-label={nightMode ? '关闭网页深色模式' : '开启网页深色模式'}
          aria-pressed={nightMode}
          title="网页深色模式"
        >
          {nightMode ? <Sun size={17} /> : <Moon size={17} />}
        </button>
      </div>

      {/* 内容 */}
      <div className="browser-content" ref={contentRef} data-mode={page.type}>
        {page.type === 'home' && (
          <div className="browser-home">
            {incognito && (
              <div className="browser-incognito-banner">
                <Shield size={15} aria-hidden="true" />
                <div>
                  <strong>无痕隐私浏览</strong>
                  <p>独立内存会话：不保存历史、缩略图与表单数据，关闭无痕标签后销毁站点存储；无痕模式下禁止 AI 读取页面。</p>
                </div>
              </div>
            )}
            <div className="browser-home__brand">
              <img src="/icons/app-icon.png" width={46} height={46} alt="" />
              <div>
                <strong>MikuMiku 浏览器</strong>
                <small>极简起始页 · 本地演示</small>
              </div>
            </div>
            <form className="browser-search" onSubmit={(e) => submitSearch(e, homeQuery, true)}>
              <Search size={18} aria-hidden="true" />
              <input
                type="search"
                value={homeQuery}
                onChange={(e) => setHomeQuery(e.target.value)}
                placeholder={`使用 ${engine} 搜索，或输入关键词`}
                aria-label="浏览器主页搜索框"
              />
              <button type="submit" className="browser-search__submit">
                搜索
              </button>
            </form>
            <div className="browser-engines" role="group" aria-label="切换搜索引擎">
              <span>搜索引擎</span>
              {ENGINES.map((e) => (
                <button
                  key={e}
                  type="button"
                  className={engine === e ? 'is-active' : ''}
                  onClick={() => setEngine(e)}
                  aria-pressed={engine === e}
                >
                  {e}
                </button>
              ))}
            </div>
            <div className="browser-shortcuts">
              <button type="button" className="browser-shortcut" onClick={() => navigate({ type: 'article' })}>
                <span className="browser-shortcut__icon browser-shortcut__icon--pink">
                  <FileText size={18} />
                </span>
                <strong>设计手记</strong>
                <small>阅读模式与 AI 总结</small>
              </button>
              <button type="button" className="browser-shortcut" onClick={() => navigate({ type: 'search', query: '音乐周刊', engine })}>
                <span className="browser-shortcut__icon browser-shortcut__icon--ice">
                  <Search size={18} />
                </span>
                <strong>音乐周刊</strong>
                <small>本地搜索结果</small>
              </button>
              <button type="button" className="browser-shortcut" onClick={() => navigate({ type: 'search', query: '安静的工具', engine })}>
                <span className="browser-shortcut__icon browser-shortcut__icon--lav">
                  <Sparkles size={18} />
                </span>
                <strong>安静的工具</strong>
                <small>搜索演示</small>
              </button>
              <button
                type="button"
                className="browser-shortcut"
                onClick={() => {
                  navigate({ type: 'article' })
                  window.setTimeout(() => openPanel('ai'), 60)
                }}
              >
                <span className="browser-shortcut__icon browser-shortcut__icon--mint">
                  <BookOpen size={18} />
                </span>
                <strong>直接看总结</strong>
                <small>打开文章并呼出 AI</small>
              </button>
            </div>
            <p className="browser-home__note">
              <ShieldCheck size={13} aria-hidden="true" />
              所有搜索、页面与文章均为本地演示，不加载任何第三方网页；实际应用由 Mozilla GeckoView 驱动。
            </p>
          </div>
        )}

        {page.type === 'article' && (
          <article className={`browser-article ${readingMode ? 'is-reader' : ''}`.trim()}>
            {!readingMode && (
              <div className="browser-article__hero">
                <DemoArt artKey="aurora" label="文章头图：粉与冰蓝的渐变抽象画" />
              </div>
            )}
            <div className="browser-article__meta">
              <span className="browser-article__tag">设计手记</span>
              <span>MikuMiku 设计室</span>
              <i aria-hidden="true" />
              <span>6 分钟阅读</span>
              {readingMode && (
                <span className="browser-article__reader-badge">
                  <BookOpen size={12} aria-hidden="true" />
                  阅读模式
                </span>
              )}
            </div>
            <h3>{ARTICLE_TITLE}</h3>
            <p className="browser-article__lead">关于首页、阅读与克制的交互，一些不急着给出答案的记录。</p>

            {!readingMode && (
              <div className="browser-ad-slot">
                {adBlock ? (
                  <>
                    <ShieldCheck size={14} aria-hidden="true" />
                    已拦截 1 个演示广告位 · 网页净化已开启
                  </>
                ) : (
                  <>
                    <span className="browser-ad-slot__label">演示广告位</span>
                    <span>这里原本会出现一条横幅广告，但演示不会加载任何外部内容。</span>
                    <button type="button" onClick={() => setAdBlock(true)}>
                      重新开启净化
                    </button>
                  </>
                )}
              </div>
            )}

            <div className="browser-article__body">
              {readerSnippet.map((p, i) => (
                <p key={i}>{p}</p>
              ))}
              {readingMode && <blockquote>好的阅读体验不是把网页变漂亮，而是让注意力回到文字本身。</blockquote>}
              {!readingMode && ARTICLE_PARAGRAPHS.length > 3 && (
                <button type="button" className="browser-article__more" onClick={toggleReadingMode}>
                  <BookOpen size={14} aria-hidden="true" />
                  进入阅读模式，展开全文
                </button>
              )}
            </div>
          </article>
        )}

        {page.type === 'search' && (
          <div className="browser-results">
            <div className="browser-results__head">
              <span className="browser-results__engine">{page.engine} · 本地演示</span>
              <h3>
                「{page.query}」的搜索结果
              </h3>
              <p>以下 3 条结果由本地样例生成，不请求外部搜索服务。</p>
            </div>
            <div className="browser-results__list">
              {results.map((r) => (
                <button key={r.id} type="button" className="browser-result" onClick={() => navigate({ type: 'article' })}>
                  <span className="browser-result__url">{r.url}</span>
                  <strong>{r.title}</strong>
                  <p>{r.snippet}</p>
                  <span className="browser-result__open">
                    打开本地文章
                    <ArrowLeft size={12} style={{ transform: 'rotate(180deg)' }} aria-hidden="true" />
                  </span>
                </button>
              ))}
            </div>
          </div>
        )}

        {notice && (
          <div className="browser-notice" role="status" aria-live="polite">
            <Check size={13} aria-hidden="true" />
            {notice}
          </div>
        )}
      </div>

      {/* 浮层面板 */}
      {panel && panel !== 'menu' && (
        <>
          <button type="button" className="browser-panel-backdrop" aria-label="关闭浏览器面板" onClick={() => setPanel(null)} />
          <aside className="browser-panel" aria-label="浏览器功能面板">
            <div className="browser-panel__head">
              <strong>
                {panel === 'history' && '浏览历史'}
                {panel === 'bookmarks' && '网页收藏'}
                {panel === 'downloads' && '下载管理'}
                {panel === 'permissions' && '网站权限管理'}
                {panel === 'ai' && 'AI 网页助手'}
              </strong>
              <button type="button" onClick={() => setPanel(null)} aria-label="关闭面板">
                <X size={16} />
              </button>
            </div>

            {panel === 'history' && (
              <div className="browser-panel__body">
                {incognito && (
                  <div className="browser-panel__hint">
                    <Shield size={14} aria-hidden="true" />
                    当前处于无痕模式，新的访问不会记录到历史。
                  </div>
                )}
                {history.length === 0 ? (
                  <div className="browser-panel__empty">
                    <Clock size={22} aria-hidden="true" />
                    <p>暂无浏览记录。打开文章或搜索后，历史会显示在这里。</p>
                  </div>
                ) : (
                  <>
                    <ul className="browser-panel__list">
                      {history.map((h) => (
                        <li key={h.id}>
                          <button type="button" onClick={() => navigate(h.page)}>
                            <Clock size={14} aria-hidden="true" />
                            <span>
                              <strong>{h.title}</strong>
                              <small>{pageUrl(h.page)}</small>
                            </span>
                            <em>{h.time}</em>
                          </button>
                        </li>
                      ))}
                    </ul>
                    <button type="button" className="browser-panel__clear" onClick={clearHistory}>
                      <Trash2 size={14} aria-hidden="true" />
                      清空浏览历史
                    </button>
                  </>
                )}
              </div>
            )}

            {panel === 'bookmarks' && (
              <div className="browser-panel__body">
                {bookmarks.length === 0 ? (
                  <div className="browser-panel__empty">
                    <Star size={22} aria-hidden="true" />
                    <p>还没有收藏网页。点击地址栏右侧的星标即可收藏当前页面。</p>
                  </div>
                ) : (
                  <ul className="browser-panel__list">
                    {bookmarks.map((b) => (
                      <li key={b.key} className="browser-panel__row">
                        <button type="button" onClick={() => navigate(b.page)}>
                          <Star size={14} fill="currentColor" aria-hidden="true" />
                          <span>
                            <strong>{b.title}</strong>
                            <small>{pageUrl(b.page)}</small>
                          </span>
                        </button>
                        <button
                          type="button"
                          className="browser-panel__remove"
                          onClick={() => setBookmarks((prev) => prev.filter((x) => x.key !== b.key))}
                          aria-label={`移除收藏：${b.title}`}
                        >
                          <X size={13} />
                        </button>
                      </li>
                    ))}
                  </ul>
                )}
              </div>
            )}

            {panel === 'downloads' && (
              <div className="browser-panel__body">
                {savedOffline ? (
                  <ul className="browser-panel__list">
                    <li className="browser-panel__row">
                      <div className="browser-panel__file">
                        <FileText size={16} aria-hidden="true" />
                        <span>
                          <strong>{ARTICLE_TITLE}.md</strong>
                          <small>离线文章 · 保存于 {offlineTime || '刚刚'} · 演示文件</small>
                        </span>
                      </div>
                      <button
                        type="button"
                        className="browser-panel__remove"
                        onClick={() => {
                          setSavedOffline(false)
                          flash('已移除离线文章')
                        }}
                        aria-label="移除离线保存的文章"
                      >
                        <Trash2 size={13} />
                      </button>
                    </li>
                  </ul>
                ) : (
                  <div className="browser-panel__empty">
                    <Download size={22} aria-hidden="true" />
                    <p>暂无下载。在文章页通过菜单选择「离线保存」，即可把当前文章加入离线阅读。</p>
                  </div>
                )}
                <div className="browser-panel__hint">
                  <ShieldCheck size={14} aria-hidden="true" />
                  实际应用支持下载管理、网页离线阅读与站点存储清理；本演示不产生真实文件。
                </div>
              </div>
            )}

            {panel === 'permissions' && (
              <div className="browser-panel__body">
                <p className="browser-panel__desc">按站点独立管理权限，以下开关仅影响本地演示状态。</p>
                <ul className="browser-permissions">
                  {(
                    [
                      ['location', '位置信息', '允许网站获取大致位置', MapPin],
                      ['camera', '摄像头', '允许网站使用摄像头', Camera],
                      ['mic', '麦克风', '允许网站使用麦克风', Mic],
                      ['notify', '通知', '允许网站发送通知', Bell],
                    ] as const
                  ).map(([key, label, desc, Icon]) => {
                    const on = permissions[key]
                    return (
                      <li key={key}>
                        <span className="browser-permissions__icon" aria-hidden="true">
                          <Icon size={15} />
                        </span>
                        <div>
                          <strong>{label}</strong>
                          <small>{desc}</small>
                        </div>
                        <button
                          type="button"
                          role="switch"
                          aria-checked={on}
                          aria-label={`${label}权限`}
                          className={`browser-switch ${on ? 'is-on' : ''}`.trim()}
                          onClick={() => setPermissions((p) => ({ ...p, [key]: !p[key] }))}
                        >
                          <i />
                        </button>
                      </li>
                    )
                  })}
                </ul>
              </div>
            )}

            {panel === 'ai' && (
              <div className="browser-panel__body">
                {isArticle ? (
                  incognito ? (
                    <div className="browser-panel__empty">
                      <Shield size={22} aria-hidden="true" />
                      <p>无痕模式下禁止 AI 读取页面。关闭无痕浏览后，再使用 AI 网页总结。</p>
                    </div>
                  ) : aiLoading ? (
                    <div className="browser-ai-loading" role="status">
                      <Sparkles size={16} className="is-spinning" aria-hidden="true" />
                      正在阅读当前页面并整理摘要…
                      <span />
                      <span />
                      <span />
                    </div>
                  ) : (
                    <>
                      <div className="browser-panel__hint browser-panel__hint--ai">
                        <Sparkles size={14} aria-hidden="true" />
                        已总结当前文章 · 本地模拟结果
                      </div>
                      <ul className="browser-ai-points">
                        {AI_SUMMARY.map((p, i) => (
                          <li key={i}>
                            <span>{i + 1}</span>
                            {p}
                          </li>
                        ))}
                      </ul>
                      <div className="browser-ai-tags">
                        <span>产品设计</span>
                        <span>阅读模式</span>
                        <span>克制交互</span>
                      </div>
                    </>
                  )
                ) : (
                  <div className="browser-panel__empty">
                    <Sparkles size={22} aria-hidden="true" />
                    <p>AI 网页助手用于总结当前文章、提取要点。请先打开一篇本地文章。</p>
                    <button
                      type="button"
                      className="btn btn-primary btn-sm"
                      onClick={() => {
                        navigate({ type: 'article' })
                        window.setTimeout(() => openPanel('ai'), 60)
                      }}
                    >
                      打开示例文章
                    </button>
                  </div>
                )}
                <p className="browser-panel__note">
                  演示为本地模拟摘要，不请求任何外部模型；真实应用中需由你自行配置 AI 服务，且不会读取无痕页面。
                </p>
              </div>
            )}
          </aside>
        </>
      )}

      {panel === 'menu' && (
        <>
          <button type="button" className="browser-panel-backdrop" aria-label="关闭浏览器菜单" onClick={() => setPanel(null)} />
          <div className="browser-menu" role="dialog" aria-label="浏览器菜单">
            <div className="browser-menu__head">
              <strong>浏览器菜单</strong>
              <button type="button" onClick={() => setPanel(null)} aria-label="关闭菜单">
                <X size={16} />
              </button>
            </div>
            <div className="browser-menu__grid">
              <button
                type="button"
                className={readingMode ? 'is-on' : ''}
                disabled={!isArticle}
                onClick={toggleReadingMode}
                title={!isArticle ? '仅在文章页可用' : undefined}
              >
                <BookOpen size={17} />
                阅读模式
              </button>
              <button type="button" className={nightMode ? 'is-on' : ''} onClick={() => setNightMode((v) => !v)}>
                {nightMode ? <Sun size={17} /> : <Moon size={17} />}
                夜间模式
              </button>
              <button type="button" className={incognito ? 'is-on' : ''} onClick={toggleIncognito}>
                <Shield size={17} />
                无痕模式
              </button>
              <button type="button" className={adBlock ? 'is-on' : ''} onClick={() => setAdBlock((v) => !v)}>
                <ShieldCheck size={17} />
                广告拦截
              </button>
              <button type="button" onClick={() => openPanel('ai')}>
                <Sparkles size={17} />
                AI 总结
              </button>
              <button type="button" className={savedOffline ? 'is-on' : ''} disabled={!isArticle} onClick={saveOffline}>
                <Download size={17} />
                {savedOffline ? '已离线保存' : '离线保存'}
              </button>
              <button type="button" onClick={() => openPanel('bookmarks')}>
                <Star size={17} />
                收藏夹
              </button>
              <button type="button" onClick={() => openPanel('history')}>
                <History size={17} />
                历史记录
              </button>
              <button type="button" onClick={() => openPanel('downloads')}>
                <Download size={17} />
                下载管理
              </button>
              <button type="button" onClick={() => openPanel('permissions')}>
                <ShieldCheck size={17} />
                网站权限
              </button>
            </div>
            <p className="browser-menu__note">
              当前：{pageTitle(page)} · 广告拦截{adBlock ? '已开启' : '已关闭'} · 夜间模式{nightMode ? '已开启' : '已关闭'}
            </p>
          </div>
        </>
      )}
    </div>
  )
}
