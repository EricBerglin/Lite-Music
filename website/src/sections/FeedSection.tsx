import { Layers, PanelsTopLeft, ShieldCheck } from 'lucide-react'
import { Reveal } from '../components/Reveal'
import { SectionHeading } from '../components/SectionHeading'
import { FeedDemo } from '../demos/FeedDemo'

const facts = [
  {
    icon: Layers,
    title: '纯 B 站 9 大分区',
    text: '回归纯粹的 B 站专栏与图文内容，涵盖精选推荐、用户日常、动画、游戏、科技、生活、影视、音乐与知识 9 个核心分区。',
  },
  {
    icon: PanelsTopLeft,
    title: '丝滑阅读与手势交互',
    text: '下滑时顶部搜索栏平滑收起、分区标签栏常驻吸顶；支持高清图片灯箱、正文与评论左右滑动切换、楼中楼回复与点赞收藏。',
  },
  {
    icon: ShieldCheck,
    title: '智能推荐与本地缓存',
    text: '内置兴趣推荐算法与离线预取，保留干净的纯白卡片排版，阅读体验接近独立杂志应用。',
  },
]

export function FeedSection() {
  return (
    <section id="feed" className="section feed-section">
      <div className="container">
        <SectionHeading
          index="05"
          kicker="图文与资讯"
          title={
            <>
              把感兴趣的内容，<span className="text-accent">放在一起</span>。
            </>
          }
          description="从 B 站专栏与动态，到科技、游戏、动画与生活社区。保留每个平台的来源标识，也保留舒服的阅读排版。"
        />

        <Reveal variant="up">
          <FeedDemo />
        </Reveal>

        <div className="feed-facts">
          {facts.map((f, i) => {
            const Icon = f.icon
            return (
              <Reveal key={f.title} className="feed-fact" variant="up" delay={i * 70}>
                <span className="feed-fact__icon" aria-hidden="true">
                  <Icon size={18} />
                </span>
                <h3>{f.title}</h3>
                <p>{f.text}</p>
              </Reveal>
            )
          })}
        </div>
      </div>
    </section>
  )
}
