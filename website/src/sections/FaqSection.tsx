import { Link } from 'react-router-dom'
import { ArrowRight, MessageCircleQuestion } from 'lucide-react'
import { Accordion } from '../components/Accordion'
import { faqItems } from '../data/faq'

export function FaqSection() {
  return (
    <section id="faq" className="section faq-section">
      <div className="container faq-layout">
        <div className="faq-intro">
          <div className="kicker">
            <span className="kicker__index">13</span>
            <span className="kicker__line" aria-hidden="true" />
            <span className="kicker__label">常见问题</span>
          </div>
          <h2>
            你可能想知道的
            <br />
            <span className="text-accent">一些答案</span>。
          </h2>
          <p>
            关于登录、歌单导入、音质、追番联动、Agent、权限与更新。回答尽量客观、简洁，并把第三方服务的边界写清楚。
          </p>
          <Link to="/help" className="btn btn-outline faq-intro__link">
            <MessageCircleQuestion size={16} aria-hidden="true" />
            打开完整使用帮助
            <ArrowRight size={15} aria-hidden="true" />
          </Link>
          <div className="faq-intro__note">
            <strong>第三方服务提示</strong>
            <p>第三方平台的内容、音质、直播与接口可能受账号权限、网络环境、地区限制、服务变更及 API 费用影响。MikuMiku 不会绕过付费或会员限制，也不对第三方内容的持续可用性作出保证。</p>
          </div>
        </div>

        <div className="faq-list">
          <Accordion items={faqItems} defaultOpenId="what-is" allowMultiple />
        </div>
      </div>
    </section>
  )
}
