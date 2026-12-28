import { useEffect, useMemo, useState, type CSSProperties, type Dispatch, type SetStateAction } from 'react'
import { createPortal } from 'react-dom'
import {
  ArrowLeft,
  Bookmark,
  ChevronLeft,
  ChevronRight,
  Maximize2,
  MessageCircle,
  RefreshCw,
  ThumbsUp,
  X,
} from 'lucide-react'
import {
  feedCategories,
  feedPlatforms,
  feedPosts,
  type FeedCategory,
  type FeedPlatformId,
  type FeedPost,
} from '../data/feed'
import { useHorizontalSwipe } from '../hooks/useSwipe'
import { DemoArt } from '../components/DemoArt'

function platformColor(id: FeedPost['platform']) {
  return feedPlatforms.find((p) => p.id === id)?.color ?? '#FF4D8D'
}

export function FeedDemo() {
  const [platform, setPlatform] = useState<FeedPlatformId>('all')
  const [category, setCategory] = useState<'推荐' | FeedCategory>('推荐')
  const [offset, setOffset] = useState(0)
  const [selectedId, setSelectedId] = useState('bili-01')
  const [readerTab, setReaderTab] = useState<'body' | 'comments'>('body')
  const [expanded, setExpanded] = useState(false)
  const [mobileReading, setMobileReading] = useState(false)
  const [liked, setLiked] = useState<Set<string>>(new Set())
  const [faved, setFaved] = useState<Set<string>>(new Set())
  const [likedComments, setLikedComments] = useState<Set<string>>(new Set())
  const [lightbox, setLightbox] = useState<number | null>(null)
  const [spinning, setSpinning] = useState(false)
  const [refreshNote, setRefreshNote] = useState('')

  const filtered = useMemo(() => {
    const list = feedPosts.filter(
      (p) => (platform === 'all' || p.platform === platform) && (category === '推荐' || p.category === category),
    )
    if (!list.length) return list
    const off = offset % list.length
    return [...list.slice(off), ...list.slice(0, off)]
  }, [platform, category, offset])

  const selected = useMemo(() => {
    return filtered.find((p) => p.id === selectedId) ?? filtered[0] ?? feedPosts[0]
  }, [filtered, selectedId])

  const selectedSourceColor = platformColor(selected.platform)
  const isLiked = liked.has(selected.id)
  const isFaved = faved.has(selected.id)
  const likeCount = selected.likes + (isLiked ? 1 : 0)
  const favCount = selected.favorites + (isFaved ? 1 : 0)
  const commentTotal = selected.comments.reduce((sum, c) => sum + 1 + (c.replies?.length ?? 0), 0)
  const paragraphs = expanded ? selected.body : selected.body.slice(0, 2)
  const hasMore = selected.body.length > 2

  const readerSwipe = useHorizontalSwipe(
    () => setReaderTab('comments'),
    () => setReaderTab('body'),
    { threshold: 46, ignoreSelector: 'button, a, input, select, textarea, [data-no-swipe]' },
  )

  // 灯箱：Esc 关闭并锁定页面滚动
  useEffect(() => {
    if (lightbox === null) return
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setLightbox(null)
      if (e.key === 'ArrowRight') setLightbox((i) => (i === null ? null : (i + 1) % selected.images.length))
      if (e.key === 'ArrowLeft') setLightbox((i) => (i === null ? null : (i - 1 + selected.images.length) % selected.images.length))
    }
    window.addEventListener('keydown', onKey)
    document.body.classList.add('no-scroll')
    return () => {
      window.removeEventListener('keydown', onKey)
      document.body.classList.remove('no-scroll')
    }
  }, [lightbox, selected.images.length])

  // 切换文章时重置阅读状态
  useEffect(() => {
    setReaderTab('body')
    setExpanded(false)
    setLightbox(null)
  }, [selected.id])

  // 筛选条件变化后，如果当前文章不在结果中，自动定位到第一篇
  useEffect(() => {
    if (filtered.length && !filtered.some((p) => p.id === selectedId)) {
      setSelectedId(filtered[0].id)
    }
  }, [filtered, selectedId])

  function openPost(post: FeedPost) {
    setSelectedId(post.id)
    setMobileReading(true)
  }

  function refresh() {
    setSpinning(true)
    setOffset((o) => o + 3)
    setRefreshNote('已刷新演示内容顺序')
    window.setTimeout(() => setSpinning(false), 560)
    window.setTimeout(() => setRefreshNote(''), 1800)
  }

  function toggleSet(setter: Dispatch<SetStateAction<Set<string>>>, id: string) {
    setter((prev) => {
      const next = new Set(prev)
      if (next.has(id)) next.delete(id)
      else next.add(id)
      return next
    })
  }

  function selectPlatform(next: FeedPlatformId) {
    setPlatform(next)
    setOffset(0)
  }

  function selectCategory(next: '推荐' | FeedCategory) {
    setCategory(next)
    setOffset(0)
  }

  return (
    <div className={`feed-shell ${mobileReading ? 'is-mobile-reading' : ''}`.trim()}>
      <div className="feed-stream">
        <div className="feed-stream__head">
          <div>
            <span className="demo-badge">
              <span className="status-dot" aria-hidden="true" />
              本地原创演示内容
            </span>
            <h3>信息流</h3>
          </div>
          <button type="button" className="feed-refresh" onClick={refresh}>
            <RefreshCw size={14} className={spinning ? 'is-spinning' : ''} aria-hidden="true" />
            刷新
          </button>
        </div>

        <div className="feed-filters">
          <div className="feed-filter-row" role="tablist" aria-label="内容来源筛选">
            {feedPlatforms.map((p) => (
              <button
                key={p.id}
                type="button"
                role="tab"
                aria-selected={platform === p.id}
                className={`feed-chip feed-chip--source ${platform === p.id ? 'is-active' : ''}`.trim()}
                style={{ '--src': p.color } as CSSProperties}
                onClick={() => selectPlatform(p.id)}
              >
                {p.id !== 'all' && <i aria-hidden="true" />}
                {p.label}
              </button>
            ))}
          </div>
          <div className="feed-filter-row feed-filter-row--cat" role="tablist" aria-label="内容分区筛选">
            {(['推荐', ...feedCategories.filter((c) => c !== '推荐')] as ('推荐' | FeedCategory)[]).map((c) => (
              <button
                key={c}
                type="button"
                role="tab"
                aria-selected={category === c}
                className={`feed-chip ${category === c ? 'is-active' : ''}`.trim()}
                onClick={() => selectCategory(c)}
              >
                {c}
              </button>
            ))}
          </div>
        </div>

        <div className="feed-stream__status" role="status" aria-live="polite">
          {refreshNote || `共 ${filtered.length} 篇演示内容 · 点击任意帖子阅读`}
        </div>

        <div className="feed-stream__list">
          {filtered.length === 0 ? (
            <div className="feed-stream__empty">
              <p>当前筛选条件下没有演示内容。</p>
              <button
                type="button"
                className="btn btn-outline btn-sm"
                onClick={() => {
                  selectPlatform('all')
                  selectCategory('推荐')
                }}
              >
                重置筛选
              </button>
            </div>
          ) : (
            filtered.map((post) => {
              const active = post.id === selected.id
              const color = platformColor(post.platform)
              const hasCover = post.images.length > 0
              return (
                <article key={post.id} className={`feed-card ${active ? 'is-active' : ''}`.trim()}>
                  <button type="button" className="feed-card__btn" onClick={() => openPost(post)} aria-label={`阅读：${post.title}`}>
                    {hasCover ? (
                      <DemoArt artKey={post.images[0].key} className="feed-card__thumb" />
                    ) : (
                      <span className="feed-card__noart" aria-hidden="true">
                        <i />
                        <i />
                        <i />
                      </span>
                    )}
                    <span className="feed-card__body">
                      <span className="feed-card__meta">
                        <span className="feed-source" style={{ '--src': color } as CSSProperties}>
                          <i aria-hidden="true" />
                          {post.sourceLabel}
                        </span>
                        {post.hot && <span className="feed-hot">热门</span>}
                        {post.badge && !post.hot && <span className="feed-badge">{post.badge}</span>}
                      </span>
                      <strong>{post.title}</strong>
                      <small>{post.excerpt}</small>
                      <span className="feed-card__foot">
                        {post.author} · {post.time} · {post.likes + (liked.has(post.id) ? 1 : 0)} 赞
                      </span>
                    </span>
                  </button>
                </article>
              )
            })
          )}
        </div>
      </div>

      <div className="feed-reader">
        <div className="feed-reader__topbar">
          <button type="button" className="feed-reader__back" onClick={() => setMobileReading(false)}>
            <ArrowLeft size={15} aria-hidden="true" />
            返回信息流
          </button>
          <span className="feed-reader__hint">左右滑动切换正文 / 评论</span>
        </div>

        <div className="feed-reader__scroll" {...readerSwipe}>
          <header className="feed-reader__head">
            <div className="feed-reader__meta">
              <span className="feed-source" style={{ '--src': selectedSourceColor } as CSSProperties}>
                <i aria-hidden="true" />
                {selected.sourceLabel}
              </span>
              <span className="feed-reader__cat">{selected.category}</span>
              <span className={`pill ${selected.access === 'full-demo' ? 'pill--brand' : 'pill--warn'}`}>
                {selected.access === 'full-demo' ? '完整互动演示' : '摘要节选演示'}
              </span>
            </div>
            <h3>{selected.title}</h3>
            <div className="feed-reader__byline">
              <span className="feed-avatar" style={{ background: selectedSourceColor }}>
                {selected.author.slice(0, 1)}
              </span>
              <span>{selected.author}</span>
              <i aria-hidden="true" />
              <span>{selected.time}</span>
            </div>
            <p className="feed-access-note">{selected.accessNote}</p>
          </header>

          {selected.images.length > 0 && (
            <div className={`feed-gallery feed-gallery--${Math.min(selected.images.length, 3)}`}>
              {selected.images.map((img, idx) => (
                <button
                  key={`${img.key}-${idx}`}
                  type="button"
                  className="feed-gallery__item"
                  onClick={() => setLightbox(idx)}
                  aria-label={`放大图片：${img.caption}`}
                >
                  <DemoArt artKey={img.key} label={img.caption} />
                  <span className="feed-gallery__zoom" aria-hidden="true">
                    <Maximize2 size={13} />
                  </span>
                </button>
              ))}
            </div>
          )}

          <div className="feed-reader__tabs" role="tablist" aria-label="正文与评论">
            <button
              type="button"
              role="tab"
              aria-selected={readerTab === 'body'}
              className={readerTab === 'body' ? 'is-active' : ''}
              onClick={() => setReaderTab('body')}
            >
              正文
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={readerTab === 'comments'}
              className={readerTab === 'comments' ? 'is-active' : ''}
              onClick={() => setReaderTab('comments')}
            >
              评论
              {commentTotal > 0 && <em>{commentTotal}</em>}
            </button>
          </div>

          {readerTab === 'body' ? (
            <div className="feed-article">
              {paragraphs.map((p, i) => (
                <p key={i}>{p}</p>
              ))}
              {!expanded && hasMore && <div className="feed-article__fade" aria-hidden="true" />}
              {hasMore && (
                <button type="button" className="feed-expand" onClick={() => setExpanded((v) => !v)} aria-expanded={expanded}>
                  {expanded ? '收起正文' : `展开全文（共 ${selected.body.length} 段）`}
                </button>
              )}

              <div className="feed-actions">
                <button
                  type="button"
                  className={`feed-action ${isLiked ? 'is-active' : ''}`.trim()}
                  onClick={() => toggleSet(setLiked, selected.id)}
                  aria-pressed={isLiked}
                >
                  <ThumbsUp size={16} fill={isLiked ? 'currentColor' : 'none'} aria-hidden="true" />
                  点赞 {likeCount}
                </button>
                <button
                  type="button"
                  className={`feed-action feed-action--fav ${isFaved ? 'is-active' : ''}`.trim()}
                  onClick={() => toggleSet(setFaved, selected.id)}
                  aria-pressed={isFaved}
                >
                  <Bookmark size={16} fill={isFaved ? 'currentColor' : 'none'} aria-hidden="true" />
                  收藏 {favCount}
                </button>
                <button type="button" className="feed-action" onClick={() => setReaderTab('comments')}>
                  <MessageCircle size={16} aria-hidden="true" />
                  评论 {commentTotal}
                </button>
              </div>

              <p className="feed-demo-note">本文为本站原创演示样例，不代表对应平台的真实文章或实时抓取结果。</p>
            </div>
          ) : (
            <div className="feed-comments">
              {selected.comments.length === 0 ? (
                <div className="feed-comments__empty">
                  <MessageCircle size={22} aria-hidden="true" />
                  <strong>此来源未提供原生评论能力</strong>
                  <p>第三方来源的正文、评论与互动能力各不相同，实际可用范围以来源授权与接口为准。</p>
                </div>
              ) : (
                selected.comments.map((c) => {
                  const cLiked = likedComments.has(c.id)
                  return (
                    <div className="feed-comment" key={c.id}>
                      <span className="feed-avatar" style={{ background: c.color }}>
                        {c.author.slice(0, 1)}
                      </span>
                      <div className="feed-comment__body">
                        <strong>{c.author}</strong>
                        <p>{c.text}</p>
                        <div className="feed-comment__meta">
                          <span>{c.time}</span>
                          <button
                            type="button"
                            className={cLiked ? 'is-liked' : ''}
                            onClick={() => toggleSet(setLikedComments, c.id)}
                            aria-pressed={cLiked}
                          >
                            <ThumbsUp size={12} fill={cLiked ? 'currentColor' : 'none'} aria-hidden="true" />
                            {c.likes + (cLiked ? 1 : 0)}
                          </button>
                        </div>
                        {c.replies && (
                          <div className="feed-replies">
                            {c.replies.map((r) => (
                              <div className="feed-reply" key={r.id}>
                                <strong>{r.author}</strong>
                                <p>{r.text}</p>
                                <span>
                                  {r.time} · {r.likes} 赞
                                </span>
                              </div>
                            ))}
                          </div>
                        )}
                      </div>
                    </div>
                  )
                })
              )}
            </div>
          )}
        </div>
      </div>

      {lightbox !== null &&
        createPortal(
          <div className="lightbox" role="dialog" aria-modal="true" aria-label="图片灯箱" onClick={() => setLightbox(null)}>
            <div className="lightbox__panel" onClick={(e) => e.stopPropagation()}>
              <div className="lightbox__bar">
                <span>
                  {lightbox + 1} / {selected.images.length} · {selected.sourceLabel}
                </span>
                <button type="button" autoFocus onClick={() => setLightbox(null)} aria-label="关闭图片灯箱">
                  <X size={18} />
                </button>
              </div>
              <DemoArt
                artKey={selected.images[lightbox].key}
                className="lightbox__art"
                label={selected.images[lightbox].caption}
              />
              <p className="lightbox__caption">{selected.images[lightbox].caption}</p>
              {selected.images.length > 1 && (
                <>
                  <button
                    type="button"
                    className="lightbox__nav lightbox__nav--prev"
                    onClick={() => setLightbox((lightbox - 1 + selected.images.length) % selected.images.length)}
                    aria-label="上一张图片"
                  >
                    <ChevronLeft size={20} />
                  </button>
                  <button
                    type="button"
                    className="lightbox__nav lightbox__nav--next"
                    onClick={() => setLightbox((lightbox + 1) % selected.images.length)}
                    aria-label="下一张图片"
                  >
                    <ChevronRight size={20} />
                  </button>
                </>
              )}
            </div>
          </div>,
          document.body,
        )}
    </div>
  )
}
