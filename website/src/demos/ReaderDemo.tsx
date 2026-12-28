import { useMemo, useState, type CSSProperties, type KeyboardEvent, type MouseEvent } from 'react'
import {
  BookOpen,
  Bookmark,
  Check,
  ChevronLeft,
  ChevronRight,
  List,
  Minus,
  Plus,
  Type,
  X,
} from 'lucide-react'
import { clamp } from '../utils/format'

type ReaderBg = 'white' | 'eye' | 'parchment' | 'dark'

interface ReaderPage {
  chapterId: number
  chapterTitle: string
  paragraphs: string[]
}

const READER_BGS: { id: ReaderBg; label: string }[] = [
  { id: 'white', label: '纯白' },
  { id: 'eye', label: '护眼' },
  { id: 'parchment', label: '羊皮纸' },
  { id: 'dark', label: '深色' },
]

const LINE_HEIGHTS = [
  { value: 1.7, label: '紧凑' },
  { value: 2.0, label: '标准' },
  { value: 2.3, label: '宽松' },
]

const CHAPTERS = [
  { id: 1, title: '第一章 旧书店的午后', pages: [0, 1] },
  { id: 2, title: '第二章 窗边的长笛', pages: [2, 3] },
  { id: 3, title: '第三章 把春天夹进书里', pages: [4, 5] },
]

/** 原创演示短文，仅用于展示阅读器排版、翻页与设置交互。 */
const READER_PAGES: ReaderPage[] = [
  {
    chapterId: 1,
    chapterTitle: '第一章 旧书店的午后',
    paragraphs: [
      '午后的光从旧书店的天窗落下来，照着空气里缓慢浮动的尘埃。林夏把伞收在门边，听见木地板在脚下轻轻响了一声。',
      '店里没有别的客人。柜台后的老人正用软布擦一本旧书的封面，见她进来，只抬了抬眼镜，指了指靠窗的那排书架。',
    ],
  },
  {
    chapterId: 1,
    chapterTitle: '第一章 旧书店的午后',
    paragraphs: [
      '书架最底层放着一只浅蓝色的铁盒，盒盖上画着一台会眨眼的小电视。她蹲下来，把盒子捧到窗边，听见里面传来细碎的沙沙声。',
      '打开盒子，里面没有电视，也没有唱片，只有一叠用棉线装订的稿纸，第一页写着：给偶然推开这扇门的人。',
    ],
  },
  {
    chapterId: 2,
    chapterTitle: '第二章 窗边的长笛',
    paragraphs: [
      '稿纸的最后一页夹着一支银色长笛的简笔画。林夏照着图上的孔位，试着吹出一个很轻的音，窗外的麻雀忽然一齐飞了起来。',
      '老人笑着说，这支曲子原来没有名字，后来有人把它叫作《春岚来信》，因为每次吹响，风里都会多一点花开的味道。',
    ],
  },
  {
    chapterId: 2,
    chapterTitle: '第二章 窗边的长笛',
    paragraphs: [
      '她坐在窗边，把简谱看了一遍又一遍。音符像一群刚学会走路的小鸟，歪歪扭扭地落在五线谱上，却意外地认真。',
      '吹到第三遍的时候，街角的邮差停下车，抬头望了望书店的招牌。他说，好像有人在等一封信，而信已经在路上了。',
    ],
  },
  {
    chapterId: 3,
    chapterTitle: '第三章 把春天夹进书里',
    paragraphs: [
      '傍晚时，雨停了。林夏把稿纸重新叠好，却没有放回铁盒，而是从书架上抽出一本空白的笔记本，把今天的事写在了第一页。',
      '她写：如果有一天你也会经过这条街，请记得推门进来。靠窗的位置留给喜欢音乐的人，热茶和故事都还在。',
    ],
  },
  {
    chapterId: 3,
    chapterTitle: '第三章 把春天夹进书里',
    paragraphs: [
      '临走前，她在笔记本里夹了一片刚捡到的花瓣。老人把铁盒递给她，说盒子本来就没有主人，它只是替下一个故事保管钥匙。',
      '门上的风铃响了一声。林夏回头看见夕阳落在书脊上，像一排安静的音符。她忽然明白，有些故事不是用来读完的，而是用来带走的。',
    ],
  },
]

export function ReaderDemo() {
  const [pageIndex, setPageIndex] = useState(0)
  const [showMenu, setShowMenu] = useState(true)
  const [fontSize, setFontSize] = useState(17)
  const [lineHeight, setLineHeight] = useState(2.0)
  const [bg, setBg] = useState<ReaderBg>('parchment')
  const [bookmarks, setBookmarks] = useState<Set<number>>(() => new Set([0]))
  const [tocOpen, setTocOpen] = useState(false)
  const [settingsOpen, setSettingsOpen] = useState(false)
  const [direction, setDirection] = useState<'next' | 'prev'>('next')
  const [animKey, setAnimKey] = useState(0)

  const page = READER_PAGES[pageIndex]
  const total = READER_PAGES.length
  const progressPct = (pageIndex / (total - 1)) * 100
  const isBookmarked = bookmarks.has(pageIndex)
  const currentChapter = useMemo(() => CHAPTERS.find((c) => c.id === page.chapterId) ?? CHAPTERS[0], [page])

  function goTo(target: number, dir?: 'next' | 'prev') {
    const next = clamp(target, 0, total - 1)
    if (next === pageIndex) return
    setDirection(dir ?? (next > pageIndex ? 'next' : 'prev'))
    setAnimKey((k) => k + 1)
    setPageIndex(next)
    setTocOpen(false)
  }

  function turn(step: 1 | -1) {
    goTo(pageIndex + step, step === 1 ? 'next' : 'prev')
  }

  function handleSheetClick(e: MouseEvent<HTMLDivElement>) {
    const target = e.target as HTMLElement
    if (target.closest('button, a, input, select, textarea')) return
    setShowMenu((v) => !v)
    setSettingsOpen(false)
  }

  function handleKeyDown(e: KeyboardEvent<HTMLDivElement>) {
    const target = e.target as HTMLElement
    if (target.tagName === 'INPUT' || target.tagName === 'TEXTAREA') return
    if (e.key === 'ArrowRight') {
      e.preventDefault()
      turn(1)
    } else if (e.key === 'ArrowLeft') {
      e.preventDefault()
      turn(-1)
    } else if (e.key === 'Escape') {
      setTocOpen(false)
      setSettingsOpen(false)
    } else if (e.key.toLowerCase() === 'm') {
      setShowMenu((v) => !v)
    }
  }

  function toggleBookmark() {
    setBookmarks((prev) => {
      const next = new Set(prev)
      if (next.has(pageIndex)) next.delete(pageIndex)
      else next.add(pageIndex)
      return next
    })
  }

  return (
    <div
      className="reader-demo"
      tabIndex={0}
      onKeyDown={handleKeyDown}
      role="group"
      aria-label="可交互阅读器演示：点击页面中央显示或隐藏菜单，方向键翻页，M 键切换菜单"
    >
      <div
        className="reader-frame"
        data-bg={bg}
        style={{ '--reader-font': `${fontSize}px`, '--reader-lh': lineHeight } as CSSProperties}
      >
        {isBookmarked && (
          <span className="reader-ribbon" aria-label="当前页已添加书签">
            <Bookmark size={13} fill="currentColor" aria-hidden="true" />
          </span>
        )}

        <div className="reader-sheet" onClick={handleSheetClick}>
          <div className="reader-page" key={`${pageIndex}-${animKey}`} data-dir={direction}>
            <span className="reader-page__chapter">{page.chapterTitle}</span>
            <h4>{pageIndex % 2 === 0 ? page.chapterTitle.split(' ')[1] : '风从旧书页里来'}</h4>
            {page.paragraphs.map((p, i) => (
              <p key={i}>{p}</p>
            ))}
            <div className="reader-page__foot">
              <span>风从旧书页里来</span>
              <span>
                {pageIndex + 1} / {total}
              </span>
            </div>
          </div>
        </div>

        {/* 顶部菜单 */}
        <div className={`reader-topbar ${showMenu ? 'is-visible' : ''}`.trim()} aria-hidden={!showMenu}>
          <button type="button" onClick={() => setTocOpen(true)} aria-label="打开章节目录" tabIndex={showMenu ? 0 : -1}>
            <List size={18} />
          </button>
          <span className="reader-topbar__title">{currentChapter.title}</span>
          <button
            type="button"
            className={isBookmarked ? 'is-active' : ''}
            onClick={toggleBookmark}
            aria-pressed={isBookmarked}
            aria-label={isBookmarked ? '移除当前页书签' : '为当前页添加书签'}
            tabIndex={showMenu ? 0 : -1}
          >
            <Bookmark size={18} fill={isBookmarked ? 'currentColor' : 'none'} />
          </button>
        </div>

        {/* 底部菜单 */}
        <div className={`reader-bottombar ${showMenu ? 'is-visible' : ''}`.trim()} aria-hidden={!showMenu}>
          <div className="reader-progress-row">
            <span>{pageIndex + 1}</span>
            <input
              type="range"
              min={0}
              max={total - 1}
              step={1}
              value={pageIndex}
              onChange={(e) => goTo(Number(e.target.value))}
              aria-label="阅读进度，拖动切换页面"
              style={{ '--fill': `${progressPct}%` } as CSSProperties}
              tabIndex={showMenu ? 0 : -1}
            />
            <span>{total}</span>
          </div>
          <div className="reader-controls">
            <button
              type="button"
              onClick={() => turn(-1)}
              disabled={pageIndex === 0}
              aria-label="上一页"
              tabIndex={showMenu ? 0 : -1}
            >
              <ChevronLeft size={19} />
              上一页
            </button>
            <button
              type="button"
              className="reader-controls__settings"
              onClick={() => setSettingsOpen((v) => !v)}
              aria-expanded={settingsOpen}
              tabIndex={showMenu ? 0 : -1}
            >
              <Type size={17} />
              排版
            </button>
            <button
              type="button"
              onClick={() => turn(1)}
              disabled={pageIndex === total - 1}
              aria-label="下一页"
              tabIndex={showMenu ? 0 : -1}
            >
              下一页
              <ChevronRight size={19} />
            </button>
          </div>
        </div>

        {!showMenu && (
          <button
            type="button"
            className="reader-reveal-hint"
            onClick={() => setShowMenu(true)}
            aria-label="显示阅读器菜单"
          >
            点击页面中央显示菜单
          </button>
        )}

        {/* 排版设置面板 */}
        {settingsOpen && showMenu && (
          <div className="reader-settings" role="group" aria-label="排版设置">
            <div className="reader-settings__head">
              <strong>阅读排版</strong>
              <button type="button" onClick={() => setSettingsOpen(false)} aria-label="关闭排版设置">
                <X size={15} />
              </button>
            </div>
            <div className="reader-setting-row">
              <span>字号</span>
              <div className="reader-stepper">
                <button type="button" onClick={() => setFontSize((v) => clamp(v - 1, 14, 22))} disabled={fontSize <= 14} aria-label="减小字号">
                  <Minus size={14} />
                </button>
                <em>{fontSize} px</em>
                <button type="button" onClick={() => setFontSize((v) => clamp(v + 1, 14, 22))} disabled={fontSize >= 22} aria-label="增大字号">
                  <Plus size={14} />
                </button>
              </div>
            </div>
            <div className="reader-setting-row">
              <span>行距</span>
              <div className="reader-options">
                {LINE_HEIGHTS.map((lh) => (
                  <button
                    key={lh.label}
                    type="button"
                    className={lineHeight === lh.value ? 'is-active' : ''}
                    onClick={() => setLineHeight(lh.value)}
                    aria-pressed={lineHeight === lh.value}
                  >
                    {lh.label}
                  </button>
                ))}
              </div>
            </div>
            <div className="reader-setting-row">
              <span>背景</span>
              <div className="reader-bgs">
                {READER_BGS.map((b) => (
                  <button
                    key={b.id}
                    type="button"
                    className={`reader-bg-option reader-bg-option--${b.id} ${bg === b.id ? 'is-active' : ''}`.trim()}
                    onClick={() => setBg(b.id)}
                    aria-pressed={bg === b.id}
                  >
                    <i aria-hidden="true" />
                    {b.label}
                  </button>
                ))}
              </div>
            </div>
            <small className="reader-settings__note">字号 14–22 px · 行距实时生效 · 设置仅作用于本次演示</small>
          </div>
        )}

        {/* 目录抽屉 */}
        {tocOpen && (
          <>
            <button
              type="button"
              className="reader-toc-backdrop"
              aria-label="关闭章节目录"
              onClick={() => setTocOpen(false)}
            />
            <aside className="reader-toc" aria-label="章节目录">
              <div className="reader-toc__head">
                <div>
                  <span>目录</span>
                  <strong>风从旧书页里来</strong>
                </div>
                <button type="button" onClick={() => setTocOpen(false)} aria-label="关闭目录">
                  <X size={17} />
                </button>
              </div>
              <ul>
                {CHAPTERS.map((ch) => {
                  const active = ch.id === page.chapterId
                  return (
                    <li key={ch.id}>
                      <button
                        type="button"
                        className={active ? 'is-active' : ''}
                        onClick={() => goTo(ch.pages[0], ch.pages[0] > pageIndex ? 'next' : 'prev')}
                      >
                        <span>{ch.title}</span>
                        <small>
                          第 {ch.pages[0] + 1}–{ch.pages[ch.pages.length - 1] + 1} 页
                          {bookmarks.has(ch.pages[0]) && ' · 有书签'}
                        </small>
                        {active && (
                          <em>
                            <Check size={12} aria-hidden="true" />
                            正在阅读
                          </em>
                        )}
                      </button>
                    </li>
                  )
                })}
              </ul>
              <p className="reader-toc__note">演示文本为原创短文，共 3 章 6 页。</p>
            </aside>
          </>
        )}
      </div>
      <p className="reader-hint">
        <BookOpen size={13} aria-hidden="true" />
        点击页面中央呼出 / 隐藏菜单 · 左右方向键翻页 · 支持书签、目录、字号、行距与 4 种背景
      </p>
    </div>
  )
}
