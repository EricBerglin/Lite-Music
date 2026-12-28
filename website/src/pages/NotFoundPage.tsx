import { useState } from 'react'
import { Link } from 'react-router-dom'
import { ArrowLeft, Compass, Home } from 'lucide-react'
import { usePageMeta } from '../hooks/usePageMeta'
import { TvMascot, tvExpressionLabel, type TvExpression } from '../components/TvMascot'

const MESSAGES: Record<TvExpression, string> = {
  happy: '别担心，我带你回去！',
  wink: '咦，这里好像没有这首歌。',
  love: '要不要先听首歌再走？',
  wow: '发现了一个不存在的页面！',
  sleepy: '404 号频道正在休息…',
}

export default function NotFoundPage() {
  usePageMeta({
    title: '页面不存在 - MikuMiku',
    description: '你访问的页面不存在或已被移动。返回 MikuMiku 首页，继续探索音乐、视频、阅读与专注工具。',
    path: '/404',
    noindex: true,
  })

  const [expr, setExpr] = useState<TvExpression>('wink')

  return (
    <div className="nf-page">
      <div className="nf-page__bg" aria-hidden="true">
        <span className="nf-page__blob nf-page__blob--pink" />
        <span className="nf-page__blob nf-page__blob--ice" />
      </div>
      <div className="container nf-layout">
        <div className="nf-copy">
          <div className="kicker">
            <span className="kicker__index">404</span>
            <span className="kicker__line" aria-hidden="true" />
            <span className="kicker__label">页面不存在</span>
          </div>
          <p className="nf-code" aria-hidden="true">
            4<span>0</span>4
          </p>
          <h1>
            这条音轨，<span className="text-accent">走丢了</span>。
          </h1>
          <p className="nf-desc">
            你访问的页面可能已被移动、删除，或者链接里藏了一个小小的错别字。不如回到首页，从一首喜欢的歌重新开始。
          </p>
          <div className="nf-actions">
            <Link to="/" className="btn btn-primary btn-lg">
              <Home size={17} aria-hidden="true" />
              返回首页
            </Link>
            <Link to="/#features" className="btn btn-outline btn-lg">
              <Compass size={17} aria-hidden="true" />
              探索功能
            </Link>
          </div>
          <div className="nf-links">
            <Link to="/changelog">更新日志</Link>
            <Link to="/help">使用帮助</Link>
            <Link to="/opensource">开源项目</Link>
            <Link to="/#download">下载应用</Link>
          </div>
          <button type="button" className="nf-back" onClick={() => window.history.back()}>
            <ArrowLeft size={14} aria-hidden="true" />
            返回上一页
          </button>
        </div>

        <div className="nf-visual">
          <div className="nf-visual__ring" aria-hidden="true" />
          <img
            className="nf-mascot"
            src="/mascot/miku-chibi.webp"
            width={576}
            height={1024}
            alt="MikuMiku 站娘，银白高马尾与冰蓝色服装，微笑着挥手"
            loading="eager"
            decoding="async"
          />
          <div className="nf-tv">
            <div className="nf-tv__bubble" role="status" aria-live="polite">
              {MESSAGES[expr]}
              <small>当前表情：{tvExpressionLabel(expr)} · 点小电视切换</small>
            </div>
            <TvMascot size={96} expression={expr} interactive onCycle={(next) => setExpr(next)} />
          </div>
        </div>
      </div>
    </div>
  )
}
