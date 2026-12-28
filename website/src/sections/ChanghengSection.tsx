import { CalendarDays, CloudRain, HeartPulse, NotebookPen, Sparkles, Timer } from 'lucide-react'
import { Reveal } from '../components/Reveal'
import { SectionHeading } from '../components/SectionHeading'
import { FocusStudio } from '../demos/FocusStudio'

const features = [
  {
    icon: Timer,
    title: '专注计时与番茄钟',
    text: '专注、短休息、长休息三种模式，按系统时间计算；可自定义专注时长，切到后台或锁屏也不会走偏。',
  },
  {
    icon: CloudRain,
    title: '环境音混音',
    text: '内置雨声、水流、风与自然等分类，可叠加不同声音并单独调节音量，也支持导入「我的音频」。',
  },
  {
    icon: CalendarDays,
    title: '计划与日程',
    text: '任务清单、每日重复任务与作息安排；获得系统日历授权后，可读取并管理常恒创建的日程。',
  },
  {
    icon: NotebookPen,
    title: '笔记、手写与思维导图',
    text: '多种纸张风格、待办清单、手写草图与思维导图；笔记还可以一键转为番茄任务。',
  },
  {
    icon: HeartPulse,
    title: '生活与健康记录',
    text: '饮水、运动与专注统计，按周与近 30 天回看自己的节奏；不追求打卡压力，只记录真实发生的事。',
  },
  {
    icon: Sparkles,
    title: 'AI 辅助工具',
    text: '支持总结、润色与对话，需要你自行配置 DeepSeek 等服务商 API Key；AI 不会在未经操作时主动读取笔记。',
  },
]

export function ChanghengSection() {
  return (
    <section id="changheng" className="section changheng-section">
      <div className="changheng-section__wash" aria-hidden="true" />
      <div className="container">
        <SectionHeading
          index="08"
          kicker="常恒 · 学习与生活空间"
          align="center"
          title={
            <>
              喜欢娱乐，也<span className="text-accent">认真生活</span>。
            </>
          }
          description="常恒是 MikuMiku 内置的独立效率与生活模块。从活泼的粉白过渡到安静的奶白与浅蓝，给专注留一张不被消息打扰的书桌。"
        />

        <Reveal variant="up">
          <FocusStudio />
        </Reveal>

        <div className="ch-features">
          {features.map((f, i) => {
            const Icon = f.icon
            return (
              <Reveal key={f.title} className="ch-feature" variant="up" delay={(i % 3) * 60}>
                <span className="ch-feature__no">{String(i + 1).padStart(2, '0')}</span>
                <span className="ch-feature__icon" aria-hidden="true">
                  <Icon size={18} />
                </span>
                <h3>{f.title}</h3>
                <p>{f.text}</p>
              </Reveal>
            )
          })}
        </div>

        <p className="ch-disclaimer">
          常恒在应用内拥有独立的「此刻 / 计划 / 身心 / 我的」结构。以上计时、待办与速记演示保存在当前浏览器本地；环境音由浏览器 Web Audio 实时合成原创噪音，仅在你点击试听后播放。真实应用中的环境音来自内置离线素材与程序化声音。
        </p>
      </div>
    </section>
  )
}
