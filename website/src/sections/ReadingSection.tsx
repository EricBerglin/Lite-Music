import { BookMarked, BookOpen, FileText, Headphones, Library, Search, Sparkles } from 'lucide-react'
import { Reveal } from '../components/Reveal'
import { SectionHeading } from '../components/SectionHeading'
import { ReaderDemo } from '../demos/ReaderDemo'

const novelFeatures = [
  { icon: Search, title: '搜索与自定义书源', text: '支持小说搜索与自定义书源管理，可同时从多个来源聚合搜索同一本书。' },
  { icon: Library, title: '书架、目录与更新检查', text: '阅读书架、章节目录与阅读进度记忆；可检查关注作品的更新情况。' },
  { icon: BookMarked, title: '字号、行距与背景', text: '阅读器内实时调节字号、行距与背景，支持多种阅读主题。' },
  { icon: Headphones, title: 'TTS 朗读', text: '调用系统语音引擎朗读当前章节，适合通勤或睡前“听”一段故事。' },
  { icon: Sparkles, title: 'AI 辅助阅读', text: '前情回顾、人物关系与选词问答；严格防剧透，只在你同意后发送已读章节片段，需要自行配置 AI 服务。' },
]

const ebookFeatures = [
  { icon: FileText, title: '本地导入', text: '支持导入本地 TXT、EPUB 与 PDF 电子书，自动识别编码、切分章节。' },
  { icon: BookOpen, title: '统一书库与 PDF 阅读', text: '电子书书库、电子书详情与阅读记录；PDF 使用原生阅读页打开。' },
  { icon: Library, title: 'OPDS 目录', text: '支持 OPDS 目录与公版电子书库检索，可用性取决于目录服务本身。' },
]

export function ReadingSection() {
  return (
    <section id="reading" className="section reading-section">
      <div className="container">
        <SectionHeading
          index="06"
          kicker="小说与电子书"
          title={
            <>
              留一点时间，<span className="text-accent">沉浸在故事里</span>。
            </>
          }
          description="从网络小说到本地电子书，再到 OPDS 目录。把字号、行距、背景与进度都调成舒服的样子，剩下的交给故事。"
        />

        <div className="reading-layout">
          <Reveal className="reading-stage" variant="left">
            <div className="reading-stage__label">
              <span className="demo-badge">
                <span className="status-dot" aria-hidden="true" />
                阅读器演示 · 原创公版风格短文
              </span>
              <span className="reading-stage__tip">可真实翻页、调字号、换背景</span>
            </div>
            <ReaderDemo />
          </Reveal>

          <div className="reading-features">
            <Reveal variant="right" className="reading-group">
              <div className="reading-group__head">
                <span className="reading-group__no">01</span>
                <div>
                  <h3>小说阅读</h3>
                  <p>把连载、书架与书源管理放进同一个安静的阅读空间。</p>
                </div>
              </div>
              <ul className="reading-list">
                {novelFeatures.map((f) => {
                  const Icon = f.icon
                  return (
                    <li key={f.title}>
                      <span className="reading-list__icon" aria-hidden="true">
                        <Icon size={16} />
                      </span>
                      <div>
                        <strong>{f.title}</strong>
                        <p>{f.text}</p>
                      </div>
                    </li>
                  )
                })}
              </ul>
            </Reveal>

            <Reveal variant="right" delay={100} className="reading-group">
              <div className="reading-group__head">
                <span className="reading-group__no">02</span>
                <div>
                  <h3>电子书与 PDF</h3>
                  <p>自己的文件，也可以拥有一个整齐的书架。</p>
                </div>
              </div>
              <ul className="reading-list">
                {ebookFeatures.map((f) => {
                  const Icon = f.icon
                  return (
                    <li key={f.title}>
                      <span className="reading-list__icon" aria-hidden="true">
                        <Icon size={16} />
                      </span>
                      <div>
                        <strong>{f.title}</strong>
                        <p>{f.text}</p>
                      </div>
                    </li>
                  )
                })}
              </ul>
            </Reveal>
          </div>
        </div>

        <p className="reading-disclaimer">
          演示文本《风从旧书页里来》为本站原创短文，仅用于展示排版与交互，不包含任何未经授权的付费小说内容。在线书源与 OPDS 目录由用户自行配置或选择，实际可用性与内容授权取决于来源。
        </p>
      </div>
    </section>
  )
}
