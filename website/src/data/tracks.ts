export interface LyricLine {
  time: number
  zh: string
  en: string
}

export interface DemoTrack {
  id: string
  title: string
  artist: string
  album: string
  duration: number
  art: {
    from: string
    via: string
    to: string
    ink: string
    shape: 'orbit' | 'wave' | 'petal' | 'prism'
  }
  lyrics: LyricLine[]
}

/**
 * 播放器演示曲目与歌词均为本站原创样例，仅用于界面与交互演示，不代表真实发行歌曲。
 */
export const demoTracks: DemoTrack[] = [
  {
    id: 'spring-letter',
    title: '春岚来信',
    artist: 'MikuMiku 演示音轨',
    album: 'Sample Sessions · 01',
    duration: 64,
    art: { from: '#FFD1E3', via: '#FFE9F2', to: '#C7E6FF', ink: '#D92D6E', shape: 'petal' },
    lyrics: [
      { time: 0, zh: '风把三月的来信，放在窗边', en: 'The March wind leaves a letter by the window' },
      { time: 6, zh: '浅粉色的音符，轻轻越过屋檐', en: 'Pastel notes drift softly over the eaves' },
      { time: 12, zh: '你说听见了吗，那是春天的前奏', en: 'Can you hear it? The prelude of spring' },
      { time: 18, zh: '把今天的心情，调成喜欢的频率', en: 'Tune today’s mood to a frequency you love' },
      { time: 24, zh: '在人群的缝隙里，收藏一小片晴空', en: 'Between the crowd, keep a little patch of blue' },
      { time: 31, zh: '每一次心动，都值得被认真听见', en: 'Every heartbeat deserves to be heard' },
      { time: 38, zh: '让旋律慢慢走，让故事继续发生', en: 'Let the melody walk on, let the story unfold' },
      { time: 45, zh: '如果世界太吵，就戴上耳机出发', en: 'When the world is loud, put on your headphones' },
      { time: 52, zh: '下一首歌里，也许藏着新的答案', en: 'The next song may hold a brand-new answer' },
      { time: 58, zh: '听见喜欢，也发现更多', en: 'Hear what you love, and discover more' },
    ],
  },
  {
    id: 'stardust-walk',
    title: '星屑慢行',
    artist: 'MikuMiku 演示音轨',
    album: 'Sample Sessions · 02',
    duration: 72,
    art: { from: '#D9D2FF', via: '#E9E5FF', to: '#BFE3FF', ink: '#5B4BC4', shape: 'orbit' },
    lyrics: [
      { time: 0, zh: '沿着星屑铺成的小路，慢慢走', en: 'Take the slow road paved with stardust' },
      { time: 7, zh: '晚风把城市的灯，吹成一条银河', en: 'The night wind turns city lights into a river of stars' },
      { time: 14, zh: '不需要赶路，也不用急着抵达', en: 'No need to hurry, no need to arrive too soon' },
      { time: 21, zh: '每一步都有微光，替你记住方向', en: 'Every step has a glimmer to remember the way' },
      { time: 28, zh: '把没说完的话，交给副歌吧', en: 'Leave the unsaid words to the chorus' },
      { time: 35, zh: '让心跳和节拍，在夜色里重叠', en: 'Let heartbeat and rhythm overlap in the night' },
      { time: 43, zh: '远方的你是否，也听见同一段旋律', en: 'Are you out there hearing the same melody?' },
      { time: 51, zh: '我们隔着星光，轻轻地说晚安', en: 'Across the starlight, we softly say goodnight' },
      { time: 59, zh: '明天醒来，又是崭新的一页', en: 'Tomorrow wakes into a brand-new page' },
      { time: 66, zh: '慢慢走，也会抵达想去的地方', en: 'Walk slowly — you will still reach where you want to be' },
    ],
  },
  {
    id: 'afternoon-330',
    title: '午后三点半',
    artist: 'MikuMiku 演示音轨',
    album: 'Sample Sessions · 03',
    duration: 60,
    art: { from: '#FFE7C7', via: '#FFF3E2', to: '#FFD4DE', ink: '#B85A2B', shape: 'wave' },
    lyrics: [
      { time: 0, zh: '阳光在桌面，画出一半的圆', en: 'Sunlight draws a half circle on the desk' },
      { time: 6, zh: '冰咖啡慢慢融进，三点半的时间', en: 'Iced coffee melts slowly into half past three' },
      { time: 12, zh: '窗外的云，像没写完的明信片', en: 'Clouds outside look like unfinished postcards' },
      { time: 18, zh: '留一行空白，给偶然的遇见', en: 'Leave a blank line for a serendipitous hello' },
      { time: 25, zh: '把忙碌按下暂停，听一会儿风', en: 'Pause the busy hours and listen to the breeze' },
      { time: 32, zh: '生活不必每道题，都有标准答案', en: 'Life need not give a standard answer to everything' },
      { time: 39, zh: '一首歌的时间，也足够重新出发', en: 'One song is enough time to start again' },
      { time: 46, zh: '等到晚霞落下，再把窗户推开', en: 'When sunset falls, open the window wide' },
      { time: 53, zh: '你会发现，平凡也有回声', en: 'You will find the ordinary has its echo too' },
    ],
  },
  {
    id: 'blue-frequency',
    title: '蓝色频率',
    artist: 'MikuMiku 演示音轨',
    album: 'Sample Sessions · 04',
    duration: 66,
    art: { from: '#B9DFFF', via: '#DDF3FF', to: '#C8C4FF', ink: '#1E6FA8', shape: 'prism' },
    lyrics: [
      { time: 0, zh: '调到那片冰蓝色的频率', en: 'Tune into that ice-blue frequency' },
      { time: 7, zh: '海浪在耳机里，安静地呼吸', en: 'The tide breathes quietly inside your headphones' },
      { time: 14, zh: '把烦恼折成纸船，放它远行', en: 'Fold your worries into a boat and let them sail' },
      { time: 21, zh: '此刻只有旋律，和真实的自己', en: 'Only the melody and your true self remain' },
      { time: 29, zh: '如果偶尔迷路，就跟着节拍走', en: 'If you lose your way, follow the beat' },
      { time: 37, zh: '每一次呼吸，都是新的坐标', en: 'Every breath becomes a new coordinate' },
      { time: 45, zh: '在声音的缝隙里，遇见同频的人', en: 'Between the sounds, meet someone on your wavelength' },
      { time: 53, zh: '愿这首歌，陪你度过漫长的夜', en: 'May this song stay with you through the long night' },
      { time: 60, zh: '直到天光，再次落在肩上', en: 'Until daylight rests upon your shoulders again' },
    ],
  },
]

export const playerStyles = [
  { id: 'pure_white', label: '纯白卡片', hint: '纯白画框封面 · 樱粉极简控键' },
  { id: 'vinyl', label: '经典黑胶', hint: '深色黑胶 · 银白唱针' },
  { id: 'white_vinyl', label: '纯白黑胶', hint: '极简纯白皮带唱机' },
] as const

export type PlayerStyleId = (typeof playerStyles)[number]['id']
