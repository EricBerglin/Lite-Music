import { usePageMeta } from '../hooks/usePageMeta'
import { Hero } from '../sections/Hero'
import { FeatureOverview } from '../sections/FeatureOverview'
import { MusicSection } from '../sections/MusicSection'
import { PlayerSection } from '../sections/PlayerSection'
import { VideoSection } from '../sections/VideoSection'
import { FeedSection } from '../sections/FeedSection'
import { ReadingSection } from '../sections/ReadingSection'
import { BrowserSection } from '../sections/BrowserSection'
import { ChanghengSection } from '../sections/ChanghengSection'
import { AiSection } from '../sections/AiSection'
import { ThemesSection } from '../sections/ThemesSection'
import { OpenSourceSection } from '../sections/OpenSourceSection'
import { DownloadSection } from '../sections/DownloadSection'
import { FaqSection } from '../sections/FaqSection'
import { site } from '../config'

export default function HomePage() {
  usePageMeta({
    title: site.title,
    description: site.description,
    path: '/',
  })

  return (
    <>
      <Hero />
      <FeatureOverview />
      <MusicSection />
      <PlayerSection />
      <VideoSection />
      <FeedSection />
      <ReadingSection />
      <BrowserSection />
      <ChanghengSection />
      <AiSection />
      <ThemesSection />
      <OpenSourceSection />
      <DownloadSection />
      <FaqSection />
    </>
  )
}
