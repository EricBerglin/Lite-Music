import { useState, type CSSProperties, type MouseEvent } from 'react'
import { flushSync } from 'react-dom'
import { ArrowLeftRight, Check, Palette } from 'lucide-react'
import { Reveal } from '../components/Reveal'
import { SectionHeading } from '../components/SectionHeading'
import { ThemePreview, type ThemePreviewPage } from '../demos/ThemePreview'
import { appThemes, defaultThemeId, getAppTheme, paletteToCssVars } from '../data/themes'
import { runCircularReveal } from '../utils/theme'

const PAGES: { id: ThemePreviewPage; label: string }[] = [
  { id: 'home', label: '首页' },
  { id: 'player', label: '播放页' },
  { id: 'mine', label: '我的' },
  { id: 'landscape', label: '横屏播放器' },
]

export function ThemesSection() {
  const [selectedId, setSelectedId] = useState(defaultThemeId)
  const [page, setPage] = useState<ThemePreviewPage>('home')
  const [compare, setCompare] = useState(100)

  const selected = getAppTheme(selectedId)
  const base = getAppTheme(defaultThemeId)

  function chooseTheme(id: string, e: MouseEvent<HTMLButtonElement>) {
    if (id === selectedId) return
    const rect = e.currentTarget.getBoundingClientRect()
    runCircularReveal(rect.left + rect.width / 2, rect.top + rect.height / 2, () => {
      flushSync(() => setSelectedId(id))
    })
  }

  return (
    <section id="themes" className="section themes-section">
      <div className="container">
        <SectionHeading
          index="10"
          kicker="个性化与主题"
          title={
            <>
              每一种喜欢，都<span className="text-accent">有自己的颜色</span>。
            </>
          }
          description="五套主题家族，每套都有浅色与深色两种样子。点击任意色卡，手机界面、播放器、底部导航与整个展示区的环境光都会一起变化。"
        />

        <div className="themes-layout">
          <Reveal variant="left" className="themes-side">
            <div className="themes-side__head">
              <span>
                <Palette size={15} aria-hidden="true" />
                全部主题 · {appThemes.length}
              </span>
              <small>点击色卡立即换肤</small>
            </div>
            <div className="theme-picker" role="group" aria-label="选择应用主题">
              {appThemes.map((t) => {
                const active = t.id === selectedId
                return (
                  <button
                    key={t.id}
                    type="button"
                    className={`theme-swatch-btn ${active ? 'is-active' : ''}`.trim()}
                    onClick={(e) => chooseTheme(t.id, e)}
                    aria-pressed={active}
                    style={paletteToCssVars(t) as CSSProperties}
                  >
                    <span className={`theme-swatch ${t.comic ? 'is-comic' : ''}`.trim()} aria-hidden="true">
                      <i className="theme-swatch__canvas" />
                      <i className="theme-swatch__accent" />
                      <i className="theme-swatch__soft" />
                    </span>
                    <span className="theme-swatch__text">
                      <strong>{t.name}</strong>
                      <small>
                        {t.familyName} · {t.isDark ? '深色' : '浅色'}
                      </small>
                    </span>
                    {active && (
                      <span className="theme-swatch__check" aria-hidden="true">
                        <Check size={11} />
                      </span>
                    )}
                  </button>
                )
              })}
            </div>
            <p className="themes-side__note">
              主题列表与源码 <code>BiliPureTheme.kt</code> 保持一致：纯白卡片、薄荷青绿、晴空蓝、白红、卡片风五套家族，每套包含浅色与深色，共 10 个主题。已移除的黑绿主题与旧版流光封面播放器不再展示；播放样式保留纯白卡片、经典黑胶、纯白黑胶三套。
            </p>
          </Reveal>

          <Reveal variant="right" className="themes-main">
            <div className="themes-controls">
              <div className="theme-pages" role="tablist" aria-label="主题预览页面">
                {PAGES.map((p) => (
                  <button
                    key={p.id}
                    type="button"
                    role="tab"
                    aria-selected={page === p.id}
                    className={page === p.id ? 'is-active' : ''}
                    onClick={() => setPage(p.id)}
                  >
                    {p.label}
                  </button>
                ))}
              </div>
              <div className="theme-current" style={paletteToCssVars(selected) as CSSProperties}>
                <span className="theme-current__dot" aria-hidden="true" />
                <div>
                  <strong>{selected.name}</strong>
                  <small>{selected.subtitle}</small>
                </div>
              </div>
            </div>

            <div
              className={`theme-stage ${page === 'landscape' ? 'is-landscape' : ''}`.trim()}
              style={paletteToCssVars(selected) as CSSProperties}
            >
              <div className="theme-stage__glow theme-stage__glow--a" aria-hidden="true" />
              <div className="theme-stage__glow theme-stage__glow--b" aria-hidden="true" />
              <span className="theme-stage__tag">
                <span className="status-dot" aria-hidden="true" />
                实时换肤 · 环境光同步
              </span>

              <div className="theme-preview-stack">
                <div className="theme-preview-stack__base">
                  <ThemePreview palette={base} page={page} />
                </div>
                <div
                  className="theme-preview-stack__overlay"
                  style={{ clipPath: `inset(0 ${100 - compare}% 0 0)` }}
                  aria-hidden="true"
                >
                  <ThemePreview palette={selected} page={page} />
                </div>
                {compare > 0 && compare < 100 && (
                  <div className="theme-compare-handle" style={{ left: `${compare}%` }} aria-hidden="true">
                    <span>
                      <ArrowLeftRight size={13} />
                    </span>
                  </div>
                )}
              </div>
            </div>

            <div className="theme-compare">
              <div className="theme-compare__labels">
                <span>默认 · 纯白卡片</span>
                <span>当前 · {selected.name}</span>
              </div>
              <div className="theme-compare__row">
                <span>拖动对比</span>
                <input
                  type="range"
                  min={0}
                  max={100}
                  step={1}
                  value={compare}
                  onChange={(e) => setCompare(Number(e.target.value))}
                  aria-label="拖动对比默认主题与当前主题"
                  style={{ '--fill': `${compare}%` } as CSSProperties}
                />
                <em>{compare}%</em>
              </div>
              <p className="theme-compare__hint">
                向左拖动滑块，右侧会露出默认的「纯白卡片」主题，方便对比两种主题在背景、按钮、卡片、图标与播放器上的差别。
              </p>
            </div>
          </Reveal>
        </div>
      </div>
    </section>
  )
}
