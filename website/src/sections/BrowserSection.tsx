import { BadgeCheck, BookOpen, Compass, ShieldCheck } from 'lucide-react'
import { Reveal } from '../components/Reveal'
import { SectionHeading } from '../components/SectionHeading'
import { BrowserDemo } from '../demos/BrowserDemo'

const capabilityGroups = [
  {
    icon: Compass,
    title: '极简与效率',
    items: ['极简起始页与自定义搜索引擎', '多标签管理、收藏夹与浏览历史', '下载管理与离线文章保存', '桌面模式与网页翻译'],
  },
  {
    icon: ShieldCheck,
    title: '隐私与净化',
    items: ['广告拦截与网页净化', '按站点独立管理权限', '无痕内存会话：关闭即销毁站点存储', '夜间模式与 HTTPS-only 选项'],
  },
  {
    icon: BookOpen,
    title: '阅读与 AI',
    items: ['阅读模式：隐藏干扰、保留正文', '离线保存阅读文章与进度记忆', 'AI 网页助手：总结当前文章', '无痕页面禁止 AI 读取'],
  },
  {
    icon: BadgeCheck,
    title: 'GeckoView 内核',
    items: ['由 Mozilla GeckoView 150 驱动', '统一承接知乎原文、电子书与第三方图文', '每标签独立 GeckoSession 与 LRU 复用', '崩溃后自动恢复渲染进程'],
  },
]

export function BrowserSection() {
  return (
    <section id="browser" className="section browser-section">
      <div className="browser-section__wash" aria-hidden="true" />
      <div className="container">
        <div className="browser-head">
          <SectionHeading
            index="07"
            kicker="内置浏览器"
            title={
              <>
                探索网页，<span className="text-accent">保持简洁</span>。
              </>
            }
            description="一个 Via 风格的轻量浏览器，由 Mozilla GeckoView 驱动。地址栏、标签页与菜单都保持克制，需要时再出现。"
            className="browser-head__title"
          />
          <div className="browser-head__badge">
            <span className="status-dot" aria-hidden="true" />
            v1.4.0 已迁移至 GeckoView
          </div>
        </div>

        <Reveal variant="scale">
          <div className="browser-stage">
            <BrowserDemo />
          </div>
        </Reveal>

        <div className="browser-caps">
          {capabilityGroups.map((group, i) => {
            const Icon = group.icon
            return (
              <Reveal key={group.title} className="browser-cap" variant="up" delay={i * 60}>
                <div className="browser-cap__head">
                  <span aria-hidden="true">
                    <Icon size={17} />
                  </span>
                  <h3>{group.title}</h3>
                </div>
                <ul>
                  {group.items.map((item) => (
                    <li key={item}>{item}</li>
                  ))}
                </ul>
              </Reveal>
            )
          })}
        </div>
        <p className="browser-disclaimer">
          以上浏览器界面与所有页面均为本地重构演示，不加载任何第三方网页。当前版本的内置浏览器由 Mozilla GeckoView 驱动，无痕会话使用独立内存 Cookie 与站点存储；GeckoView 遵循 MPL-2.0 许可证。
        </p>
      </div>
    </section>
  )
}
