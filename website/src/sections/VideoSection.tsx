import { Reveal } from '../components/Reveal'
import { SectionHeading } from '../components/SectionHeading'
import { VideoLiveDemo } from '../demos/VideoLiveDemo'

export function VideoSection() {
  return (
    <section id="video" className="section video-section">
      <div className="video-section__wash" aria-hidden="true" />
      <div className="container">
        <SectionHeading
          index="04"
          kicker="小电视 · 直播 · 追番"
          title={
            <>
              从喜欢的旋律，<br className="desktop-break" />
              走进<span className="text-accent">更精彩的世界</span>。
            </>
          }
          description="视频、直播与追番不是三个孤立的入口，而是从音乐自然延伸出去的三条小路。点击、滑动或使用顶部标签，直接体验三种内容空间。"
        />
        <Reveal variant="up">
          <VideoLiveDemo />
        </Reveal>
      </div>
    </section>
  )
}
