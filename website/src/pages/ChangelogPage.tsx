import { useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import {
  ArrowDownToLine,
  ArrowUpRight,
  ChevronDown,
  Clock,
  ExternalLink,
  FlaskConical,
  Github,
  History,
  Tag,
} from 'lucide-react'
import { usePageMeta } from '../hooks/usePageMeta'
import { changelogConfig, latestChangelog, release, hasValidRelease, site } from '../config'
import { EXTERNAL_LINK_PROPS } from '../utils/url'

type FilterId = 'all' | 'new' | 'improve' | 'fix' | 'perf' | 'experimental'

const FILTERS: { id: FilterId; label: string }[] = [
  { id: 'all', label: '全部更新' },
  { id: 'new', label: '新增功能' },
  { id: 'improve', label: '功能优化' },
  { id: 'fix', label: '问题修复' },
  { id: 'perf', label: '性能提升' },
  { id: 'experimental', label: '实验性' },
]

function displayDate(date: string): string {
  return /^\d{4}-\d{2}-\d{2}$/.test(date) ? date.replace(/-/g, '.') : date
}

export default function ChangelogPage() {
  usePageMeta({
    title: '更新日志 - MikuMiku',
    description: 'MikuMiku 正式版本更新记录：新增功能、功能优化、性能提升与实验性进展。所有正式条目均依据真实 GitHub Releases 与项目更新说明整理。',
    path: '/changelog',
  })

  const [filter, setFilter] = useState<FilterId>('all')
  const [expanded, setExpanded] = useState<Set<string>>(() => new Set([latestChangelog?.version ?? 'v1.4.0']))

  const releases = changelogConfig.releases
  const experimental = changelogConfig.experimental

  const counts = useMemo(() => {
    const map: Record<FilterId, number> = { all: releases.length + experimental.length, new: 0, improve: 0, fix: 0, perf: 0, experimental: experimental.length }
    for (const r of releases) {
      for (const g of r.groups) {
        if (g.type === 'new' || g.type === 'improve' || g.type === 'fix' || g.type === 'perf') {
          map[g.type] += g.items.length
        }
      }
    }
    return map
  }, [releases, experimental])

  const visibleReleases = useMemo(() => {
    if (filter === 'all') return releases
    if (filter === 'experimental') return []
    return releases
      .map((r) => ({ ...r, groups: r.groups.filter((g) => g.type === filter) }))
      .filter((r) => r.groups.length > 0)
  }, [releases, filter])

  function toggle(version: string) {
    setExpanded((prev) => {
      const next = new Set(prev)
      if (next.has(version)) next.delete(version)
      else next.add(version)
      return next
    })
  }

  const showExperimental = filter === 'all' || filter === 'experimental'
  const isEmpty = visibleReleases.length === 0 && !showExperimental

  return (
    <div className="cl-page">
      <header className="page-hero">
        <div className="page-hero__glow" aria-hidden="true" />
        <div className="container page-hero__inner">
          <div className="kicker">
            <span className="kicker__index">LOG</span>
            <span className="kicker__line" aria-hidden="true" />
            <span className="kicker__label">更新日志</span>
          </div>
          <h1>
            每一次更新，<span className="text-accent">都算数</span>。
          </h1>
          <p>
            从 v1.0.0 首次开源到 v1.4.0 的 Twitch 直播与 GeckoView 浏览器，这里记录 MikuMiku 的每一个正式版本。所有内容均来自真实发布记录，未发布内容单独标注。
          </p>
          <div className="page-hero__actions">
            {hasValidRelease && (
              <Link to="/#download" className="btn btn-primary">
                <ArrowDownToLine size={17} aria-hidden="true" />
                下载最新正式版 v{release.versionName}
              </Link>
            )}
            <a className="btn btn-outline" href={site.repo.releasesUrl} {...EXTERNAL_LINK_PROPS}>
              <Github size={16} aria-hidden="true" />
              GitHub Releases
              <ExternalLink size={13} aria-hidden="true" />
            </a>
          </div>
          <div className="page-hero__meta">
            <span>
              <History size={14} aria-hidden="true" />
              共 {releases.length} 个正式版本
            </span>
            <span>
              <Clock size={14} aria-hidden="true" />
              最近更新 {displayDate(latestChangelog?.date ?? '')}
            </span>
            <span>
              <Tag size={14} aria-hidden="true" />
              MIT 开源协议
            </span>
          </div>
        </div>
      </header>

      <div className="container cl-layout">
        <aside className="cl-side">
          <div className="cl-side__box">
            <span className="cl-side__title">按更新类型筛选</span>
            <div className="cl-filters" role="tablist" aria-label="更新类型筛选">
              {FILTERS.map((f) => (
                <button
                  key={f.id}
                  type="button"
                  role="tab"
                  aria-selected={filter === f.id}
                  className={`cl-filter ${filter === f.id ? 'is-active' : ''}`.trim()}
                  onClick={() => setFilter(f.id)}
                >
                  <span className={`cl-filter__dot cl-filter__dot--${f.id}`} aria-hidden="true" />
                  {f.label}
                  <em>{counts[f.id]}</em>
                </button>
              ))}
            </div>
            <p className="cl-side__note">{changelogConfig.sourceNote}</p>
          </div>

          <div className="cl-side__versions">
            <span className="cl-side__title">版本时间轴</span>
            <ul>
              {releases.map((r) => (
                <li key={r.version}>
                  <a href={`#${r.version}`}>
                    <strong>{r.version}</strong>
                    <span>{displayDate(r.date)}</span>
                  </a>
                </li>
              ))}
              {experimental.map((e) => (
                <li key={e.version}>
                  <a href="#experimental">
                    <strong>实验性进展</strong>
                    <span>开发中</span>
                  </a>
                </li>
              ))}
            </ul>
          </div>
        </aside>

        <div className="cl-main">
          {isEmpty && (
            <div className="cl-empty">
              <FlaskConical size={24} aria-hidden="true" />
              <h2>该分类暂无正式记录</h2>
              <p>「问题修复」分类目前没有来自真实 Release 的条目，因此这里保持为空，不编造更新内容。可以切换到其他分类查看已发布的改动。</p>
              <button type="button" className="btn btn-outline btn-sm" onClick={() => setFilter('all')}>
                查看全部更新
              </button>
            </div>
          )}

          {visibleReleases.length > 0 && (
            <ol className="cl-timeline">
              {visibleReleases.map((r) => {
                const isOpen = filter !== 'all' || expanded.has(r.version) || r.latest
                return (
                  <li key={r.version} id={r.version} className={`cl-item ${r.latest ? 'is-latest' : ''}`.trim()}>
                    <span className="cl-item__dot" aria-hidden="true" />
                    <article className="cl-card">
                      <div className="cl-card__head">
                        <div className="cl-card__version">
                          <span className="cl-version">{r.version}</span>
                          {r.latest && <span className="cl-latest">最新正式版</span>}
                          <span className="cl-card__date">{displayDate(r.date)}</span>
                        </div>
                        {r.releaseUrl && (
                          <a className="cl-release-link" href={r.releaseUrl} {...EXTERNAL_LINK_PROPS}>
                            在 GitHub 查看 Release
                            <ArrowUpRight size={14} aria-hidden="true" />
                          </a>
                        )}
                      </div>
                      <h2>{r.title}</h2>
                      <p className="cl-card__summary">{r.summary}</p>

                      {isOpen ? (
                        <div className="cl-groups">
                          {r.groups.map((g) => {
                            const meta = changelogConfig.tagTypes[g.type]
                            return (
                              <div className="cl-group" key={g.type}>
                                <span className={`cl-tag cl-tag--${meta?.color ?? 'pink'}`}>{meta?.label ?? g.type}</span>
                                <ul>
                                  {g.items.map((item) => (
                                    <li key={item}>{item}</li>
                                  ))}
                                </ul>
                              </div>
                            )
                          })}
                        </div>
                      ) : (
                        <div className="cl-card__collapsed">
                          <span>
                            {r.groups.reduce((sum, g) => sum + g.items.length, 0)} 条更新 ·{' '}
                            {r.groups.map((g) => changelogConfig.tagTypes[g.type]?.label).join(' / ')}
                          </span>
                        </div>
                      )}

                      {!r.latest && filter === 'all' && (
                        <button type="button" className="cl-toggle" onClick={() => toggle(r.version)} aria-expanded={isOpen}>
                          {isOpen ? '收起该版本' : `展开 ${r.version} 更新内容`}
                          <ChevronDown size={15} className={isOpen ? 'is-open' : ''} aria-hidden="true" />
                        </button>
                      )}
                    </article>
                  </li>
                )
              })}
            </ol>
          )}

          {showExperimental && (
            <div className="cl-experimental" id="experimental">
              <div className="cl-experimental__banner">
                <FlaskConical size={18} aria-hidden="true" />
                <div>
                  <strong>实验性进展 · 尚未公开发布</strong>
                  <p>以下内容来自项目源码与开发文档，不属于正式版本记录，官网不提供下载入口。</p>
                </div>
              </div>
              {experimental.map((e) => (
                <article className="cl-card cl-card--exp" key={e.version}>
                  <div className="cl-card__head">
                    <div className="cl-card__version">
                      <span className="cl-version">{e.version}</span>
                      <span className="cl-exp-badge">开发中 · 未发布</span>
                      <span className="cl-card__date">{e.date}</span>
                    </div>
                  </div>
                  <h2>{e.title}</h2>
                  <p className="cl-card__summary">{e.summary}</p>
                  <div className="cl-groups">
                    {e.groups.map((g) => (
                      <div className="cl-group" key={g.type}>
                        <span className="cl-tag cl-tag--amber">实验性</span>
                        <ul>
                          {g.items.map((item) => (
                            <li key={item}>{item}</li>
                          ))}
                        </ul>
                      </div>
                    ))}
                  </div>
                  <p className="cl-exp-note">
                    独立 Runtime 安装包正式发布后，才会在下载区与更新日志中作为正式条目出现。当前可在 <Link to="/#ai">AI Agent 功能预览</Link> 中体验本地模拟对话。
                  </p>
                </article>
              ))}
            </div>
          )}

          <div className="cl-footer-note">
            <p>
              更新日志最后同步于 {changelogConfig.updatedAt}。正式版本条目依据 GitHub Releases 与 Android 项目内更新说明整理；历史版本安装包请前往对应 Release 页面查看。
            </p>
            <Link to="/#download" className="text-link">
              返回下载区
              <ArrowDownToLine size={14} aria-hidden="true" />
            </Link>
          </div>
        </div>
      </div>
    </div>
  )
}
