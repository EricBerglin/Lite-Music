import { AlertCircle, Check, Cpu, FileText, Fingerprint, ShieldCheck, Smartphone, Wrench } from 'lucide-react'
import { Reveal } from '../components/Reveal'
import { SectionHeading } from '../components/SectionHeading'
import { AgentDemo } from '../demos/AgentDemo'

const capabilities = [
  {
    icon: Cpu,
    title: 'DeepSeek Harness 本地运行环境',
    text: '规划将 Ubuntu Base 24.04、Node.js、DeepSeek Harness 与 PRoot 打包进独立的 arm64 Runtime APK，在隔离进程中运行。',
  },
  {
    icon: FileText,
    title: '任务规划与多轮对话',
    text: '用自然语言描述目标，由 Agent 拆解步骤、连续对话并汇报进度；模型推理依赖你自行配置的云端 API。',
  },
  {
    icon: Wrench,
    title: '工具调用与本地文件',
    text: '在用户通过系统文件选择器授权的目录内读取、整理与创建文件，并通过 MCP 工具调用连接应用能力。',
  },
  {
    icon: Smartphone,
    title: '屏幕识别与授权辅助操作',
    text: '结合无障碍控件树、本地 OCR 与用户显式授权，理解当前界面并辅助点击、输入或滚动；每一步都受原生安全围栏约束。',
  },
  {
    icon: Fingerprint,
    title: '独立 Agent Runtime',
    text: '与主应用同签名、独立 UID、通过 AIDL 通信，无桌面图标，可选下载安装，并支持独立更新与卸载。',
  },
]

const statusRows = [
  { label: '主应用内的 Agent 界面与任务面板', value: '源码已包含', tone: 'ok' },
  { label: '独立 Runtime 运行环境 APK', value: '开发中 · 未公开发布', tone: 'warn' },
  { label: '官网 Runtime 下载入口', value: '未启用', tone: 'muted' },
]

export function AiSection() {
  return (
    <section id="ai" className="ai-section">
      <div className="ai-section__bg" aria-hidden="true">
        <span className="ai-section__orb ai-section__orb--pink" />
        <span className="ai-section__orb ai-section__orb--violet" />
        <span className="ai-section__grid" />
      </div>

      <div className="container ai-section__inner">
        <div className="ai-head">
          <SectionHeading
            index="09"
            kicker="AI Agent 智能助手"
            tone="light"
            title={
              <>
                让 AI，<span className="text-accent">真正帮你动手</span>。
              </>
            }
            description="这是 MikuMiku 未来的重要扩展方向：一个运行在手机本地、听得懂目标、也能在授权范围内调用工具与操作界面的 Agent。"
            className="ai-head__title"
          />
          <div className="ai-head__status">
            <span className="ai-head__pulse" aria-hidden="true" />
            功能预览 · 开发中
          </div>
        </div>

        <div className="ai-layout">
          <div className="ai-copy">
            <Reveal variant="left" className="ai-status-card">
              <div className="ai-status-card__head">
                <AlertCircle size={17} aria-hidden="true" />
                <strong>当前开发状态</strong>
                <span>截至 2026.12.22</span>
              </div>
              <ul className="ai-status-list">
                {statusRows.map((row) => (
                  <li key={row.label}>
                    <span>{row.label}</span>
                    <em className={`is-${row.tone}`}>{row.value}</em>
                  </li>
                ))}
              </ul>
              <p>
                公开 GitHub Releases 尚未上架 MikuMiku Agent Runtime 安装包，因此官网不提供 Runtime 下载，也不会要求你在网页中填写 API Key 或授予手机控制权限。下方的 Agent 对话为纯前端本地模拟。
              </p>
            </Reveal>

            <div className="ai-caps">
              {capabilities.map((cap, i) => {
                const Icon = cap.icon
                return (
                  <Reveal key={cap.title} className="ai-cap" variant="left" delay={i * 50}>
                    <span className="ai-cap__icon" aria-hidden="true">
                      <Icon size={17} />
                    </span>
                    <div>
                      <h3>
                        <span>{String(i + 1).padStart(2, '0')}</span>
                        {cap.title}
                      </h3>
                      <p>{cap.text}</p>
                    </div>
                  </Reveal>
                )
              })}
            </div>

            <div className="ai-safety">
              <ShieldCheck size={16} aria-hidden="true" />
              <p>
                <strong>安全边界：</strong>
                支付、银行、密码、验证码与生物识别等敏感界面会强制暂停并交还用户；高风险写操作需要原生二次确认；任务运行依赖前台服务通知，系统强制停止后不会静默自启。
              </p>
            </div>
          </div>

          <Reveal variant="right" delay={80} className="ai-demo-col">
            <div className="ai-demo-label">
              <span>
                <Check size={13} aria-hidden="true" />
                交互演示
              </span>
              <small>本地模拟，不会连接你的手机或执行真实任务</small>
            </div>
            <AgentDemo />
          </Reveal>
        </div>
      </div>
    </section>
  )
}
