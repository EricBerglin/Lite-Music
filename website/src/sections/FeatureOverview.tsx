import type { MouseEvent } from 'react'
import { ArrowUpRight, BookOpen, Globe2, Heart, Play, Radio, Sparkles, Tv } from 'lucide-react'
import { Reveal } from '../components/Reveal'
import { SectionHeading } from '../components/SectionHeading'
import { TvMascot } from '../components/TvMascot'
import { scrollToId } from '../utils/scroll'

const tiles = [
  {
    id: 'music',
    no: '01',
    title: '音乐与智能推荐',
    desc: '游客听歌、三大平台歌单导入、心动模式与 Daily 24。',
    meta: '核心入口',
    className: 'fo-tile--music',
  },
  {
    id: 'video',
    no: '02',
    title: '小电视视频',
    desc: '原生播放、实时弹幕、倍速与仅听音频。',
    meta: '视频空间',
    className: 'fo-tile--video',
  },
  {
    id: 'video',
    no: '03',
    title: '直播聚合',
    desc: '哔哩哔哩直播与 Twitch，本地关注与实时聊天。',
    meta: '双平台',
    className: 'fo-tile--live',
  },
  {
    id: 'feed',
    no: '04',
    title: '图文与资讯',
    desc: 'B 站专栏动态，以及 7 个第三方内容来源。',
    meta: '8 个来源',
    className: 'fo-tile--feed',
  },
  {
    id: 'reading',
    no: '05',
    title: '小说与电子书',
    desc: '多书源、本地 TXT / EPUB / PDF 与 OPDS。',
    meta: '统一书架',
    className: 'fo-tile--reading',
  },
  {
    id: 'browser',
    no: '06',
    title: '内置浏览器',
    desc: 'Mozilla GeckoView 驱动，多标签、无痕会话、广告拦截与 AI 网页助手。',
    meta: 'GeckoView',
    className: 'fo-tile--browser',
  },
  {
    id: 'changheng',
    no: '07',
    title: '常恒',
    desc: '专注计时、环境音混音、计划日程、笔记与思维导图。',
    meta: '认真生活',
    className: 'fo-tile--changheng',
  },
  {
    id: 'ai',
    no: '08',
    title: 'AI Agent 智能助手',
    desc: '本地 DeepSeek Harness 运行环境、任务规划与授权辅助操作。',
    meta: '功能预览 · 开发中',
    className: 'fo-tile--ai',
  },
] as const

export function FeatureOverview() {
  function go(e: MouseEvent<HTMLAnchorElement>, id: string) {
    e.preventDefault()
    scrollToId(id)
    window.history.replaceState(null, '', `/#${id}`)
  }

  return (
    <section id="features" className="section features-overview">
      <div className="container">
        <SectionHeading
          index="01"
          kicker="功能全景"
          align="center"
          title={
            <>
              一个应用，装下你的<span className="text-accent">数字日常</span>。
            </>
          }
          description="以音乐为起点，向外延伸到视频、直播、阅读、浏览与专注。每个模块都可以独立使用，也可以自然地连在一起。"
        />

        <div className="fo-grid">
          {tiles.map((tile, i) => (
            <Reveal
              key={tile.no}
              className={`fo-cell ${tile.className}`}
              variant={i % 3 === 0 ? 'up' : i % 3 === 1 ? 'scale' : 'up'}
              delay={(i % 4) * 70}
            >
              <a className="fo-tile" href={`#${tile.id}`} onClick={(e) => go(e, tile.id)} aria-label={`${tile.title}：${tile.desc}`}>
                <div className="fo-tile__head">
                  <span className="fo-tile__no">{tile.no}</span>
                  <span className="fo-tile__meta">{tile.meta}</span>
                </div>

                <div className="fo-tile__art" aria-hidden="true">
                  {tile.id === 'music' && (
                    <div className="fo-art-music">
                      <div className="fo-art-music__disc">
                        <span />
                      </div>
                      <div className="fo-art-music__bars">
                        {Array.from({ length: 16 }).map((_, idx) => (
                          <i key={idx} style={{ height: `${18 + ((idx * 13) % 34)}px` }} />
                        ))}
                      </div>
                      <div className="fo-art-music__chips">
                        <span>
                          <Heart size={11} fill="currentColor" /> 心动模式
                        </span>
                        <span>Daily 24</span>
                      </div>
                    </div>
                  )}
                  {tile.no === '02' && (
                    <div className="fo-art-video">
                      <div className="fo-art-video__screen">
                        <Play size={18} fill="currentColor" />
                        <span className="fo-art-video__danmaku">弹幕 · 1.5x</span>
                      </div>
                      <div className="fo-art-video__bar">
                        <span />
                      </div>
                    </div>
                  )}
                  {tile.no === '03' && (
                    <div className="fo-art-live">
                      <div className="fo-art-live__pulse">
                        <Radio size={15} />
                        LIVE
                      </div>
                      <div className="fo-art-live__avatars">
                        <span />
                        <span />
                        <span />
                      </div>
                      <small>哔哩哔哩 · Twitch</small>
                    </div>
                  )}
                  {tile.id === 'feed' && (
                    <div className="fo-art-feed">
                      <div className="fo-art-feed__paper">
                        <span />
                        <span />
                        <span />
                      </div>
                      <div className="fo-art-feed__sources">
                        <span>B站</span>
                        <span>知乎</span>
                        <span>机核</span>
                        <span>+5</span>
                      </div>
                    </div>
                  )}
                  {tile.id === 'reading' && (
                    <div className="fo-art-reading">
                      <BookOpen size={22} />
                      <div>
                        <span />
                        <span />
                        <span />
                        <span />
                      </div>
                    </div>
                  )}
                  {tile.id === 'browser' && (
                    <div className="fo-art-browser">
                      <div className="fo-art-browser__bar">
                        <Globe2 size={13} />
                        <span>mikumiku.local / 阅读模式</span>
                        <i />
                      </div>
                      <div className="fo-art-browser__tabs">
                        <span className="is-on" />
                        <span />
                        <span />
                      </div>
                    </div>
                  )}
                  {tile.id === 'changheng' && (
                    <div className="fo-art-changheng">
                      <div className="fo-art-changheng__ring">
                        <svg viewBox="0 0 64 64">
                          <circle cx="32" cy="32" r="26" fill="none" stroke="currentColor" strokeOpacity="0.14" strokeWidth="5" />
                          <circle
                            cx="32"
                            cy="32"
                            r="26"
                            fill="none"
                            stroke="currentColor"
                            strokeWidth="5"
                            strokeLinecap="round"
                            strokeDasharray="163.4"
                            strokeDashoffset="52"
                            transform="rotate(-90 32 32)"
                          />
                        </svg>
                        <strong>25:00</strong>
                      </div>
                      <div className="fo-art-changheng__lines">
                        <span>雨声 · 专注</span>
                        <span>今日待办 2 / 4</span>
                      </div>
                    </div>
                  )}
                  {tile.id === 'ai' && (
                    <div className="fo-art-ai">
                      <TvMascot size={74} expression="wink" />
                      <div className="fo-art-ai__bubble">
                        <Sparkles size={12} />
                        <span>正在规划任务</span>
                        <i />
                        <i />
                      </div>
                    </div>
                  )}
                </div>

                <div className="fo-tile__body">
                  <h3>{tile.title}</h3>
                  <p>{tile.desc}</p>
                </div>

                <span className="fo-tile__arrow" aria-hidden="true">
                  <ArrowUpRight size={18} />
                </span>
              </a>
            </Reveal>
          ))}
        </div>

        <p className="fo-note">
          <Tv size={14} aria-hidden="true" />
          点击任意模块，直接跳到对应的可操作演示。
        </p>
      </div>
    </section>
  )
}
