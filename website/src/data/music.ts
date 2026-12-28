export type MusicCategory = 'all' | 'chinese' | 'japanese' | 'instrumental' | 'live'

export interface DemoMusicTrack {
  id: string
  title: string
  artist: string
  category: Exclude<MusicCategory, 'all'>
  duration: number
  bpm: number
  mood: string
  art: { from: string; to: string; shape: 'wave' | 'orbit' | 'petal' | 'grid' }
  heartbeat?: boolean
}

export const musicCategories: { id: MusicCategory; label: string }[] = [
  { id: 'all', label: '全部' },
  { id: 'chinese', label: '华语' },
  { id: 'japanese', label: '日系' },
  { id: 'instrumental', label: '纯音' },
  { id: 'live', label: '现场' },
]

/**
 * 本地样例数据：全部曲名、歌手与封面均为演示而虚构，不来自任何在线推荐接口。
 */
export const demoMusicTracks: DemoMusicTrack[] = [
  { id: 'm01', title: '晴空以北', artist: '纸飞机乐队', category: 'chinese', duration: 238, bpm: 108, mood: '清亮', art: { from: '#FFB7D2', to: '#B9DFFF', shape: 'wave' } },
  { id: 'm02', title: '晚风收信人', artist: '林间邮差', category: 'chinese', duration: 214, bpm: 92, mood: '松弛', art: { from: '#FFD7A8', to: '#FF9EBE', shape: 'petal' } },
  { id: 'm03', title: '城市慢拍', artist: '七号公路', category: 'chinese', duration: 246, bpm: 116, mood: '律动', art: { from: '#C7C3FF', to: '#FFB4CF', shape: 'grid' } },
  { id: 'm04', title: '雨停之后', artist: '苏打汽水', category: 'chinese', duration: 201, bpm: 84, mood: '治愈', art: { from: '#B9DFFF', to: '#DDF3FF', shape: 'wave' } },
  { id: 'j01', title: '星屑电车', artist: '夜行学生会', category: 'japanese', duration: 227, bpm: 126, mood: '闪耀', art: { from: '#FFC0DA', to: '#D7C8FF', shape: 'orbit' } },
  { id: 'j02', title: '樱色信号', artist: '四月频道', category: 'japanese', duration: 219, bpm: 132, mood: '轻快', art: { from: '#FFD3E2', to: '#FFEAF2', shape: 'petal' } },
  { id: 'j03', title: '青空回响', artist: '薄荷汽水', category: 'japanese', duration: 233, bpm: 120, mood: '透明', art: { from: '#B9DFFF', to: '#E3DCFF', shape: 'grid' } },
  { id: 'i01', title: '风穿过琴房', artist: '白噪音研究所', category: 'instrumental', duration: 264, bpm: 72, mood: '安静', art: { from: '#DDF3FF', to: '#FFFFFF', shape: 'wave' } },
  { id: 'i02', title: '无人海岸', artist: '潮汐档案', category: 'instrumental', duration: 281, bpm: 66, mood: '放空', art: { from: '#B9DFFF', to: '#8CC8F5', shape: 'orbit' } },
  { id: 'i03', title: '冬日呼吸', artist: '窗边钢琴', category: 'instrumental', duration: 252, bpm: 70, mood: '温暖', art: { from: '#FFE4EF', to: '#E3DCFF', shape: 'petal' } },
  { id: 'l01', title: '夜航·现场版', artist: '纸飞机乐队', category: 'live', duration: 298, bpm: 104, mood: '沉浸', art: { from: '#FF9DBF', to: '#9BC9FF', shape: 'grid' } },
  { id: 'l02', title: '不插电午后', artist: '林间邮差', category: 'live', duration: 243, bpm: 88, mood: '真实', art: { from: '#FFD7A8', to: '#FFB4CF', shape: 'wave' } },
  { id: 'l03', title: '星夜合唱', artist: '夜行学生会', category: 'live', duration: 276, bpm: 112, mood: '热烈', art: { from: '#C8C0FF', to: '#FFA9C8', shape: 'orbit' } },
  { id: 'h01', title: '心动的频率', artist: '同频电台', category: 'chinese', duration: 208, bpm: 118, mood: '心动', art: { from: '#FF9FC1', to: '#FFD5E5', shape: 'petal' }, heartbeat: true },
  { id: 'h02', title: '未寄出的明信片', artist: '纸飞机乐队', category: 'chinese', duration: 231, bpm: 98, mood: '温柔', art: { from: '#FFC5DA', to: '#B9DFFF', shape: 'wave' }, heartbeat: true },
  { id: 'h03', title: '云层之上', artist: '薄荷汽水', category: 'japanese', duration: 222, bpm: 124, mood: '明亮', art: { from: '#B9DFFF', to: '#E3DCFF', shape: 'orbit' }, heartbeat: true },
  { id: 'h04', title: '蓝色星期天', artist: '七号公路', category: 'chinese', duration: 216, bpm: 106, mood: '惬意', art: { from: '#A9D6FF', to: '#DDF3FF', shape: 'grid' }, heartbeat: true },
  { id: 'h05', title: '偷偷收藏的夏天', artist: '四月频道', category: 'japanese', duration: 229, bpm: 128, mood: '元气', art: { from: '#FFD0E1', to: '#FFE9C9', shape: 'petal' }, heartbeat: true },
  { id: 'h06', title: '远方的和声', artist: '潮汐档案', category: 'instrumental', duration: 270, bpm: 74, mood: '辽阔', art: { from: '#D6E9FF', to: '#E8E1FF', shape: 'wave' }, heartbeat: true },
]

export interface ImportSample {
  id: string
  title: string
  artist: string
  platform: 'netease' | 'qq' | 'kugou'
  match: string
  confidence: number
  locked?: boolean
}

export const importPlatforms = [
  { id: 'netease', name: '网易云音乐', short: '网易云', color: '#E5484D', count: 42 },
  { id: 'qq', name: 'QQ 音乐', short: 'QQ 音乐', color: '#1DBB84', count: 36 },
  { id: 'kugou', name: '酷狗音乐', short: '酷狗', color: '#2B8CFF', count: 28 },
] as const

export const importSamples: ImportSample[] = [
  { id: 's1', title: '晴空以北', artist: '纸飞机乐队', platform: 'netease', match: '晴空以北 · 高品 192K', confidence: 98, locked: true },
  { id: 's2', title: '晚风收信人', artist: '林间邮差', platform: 'netease', match: '晚风收信人（官方音频）', confidence: 96, locked: true },
  { id: 's3', title: '星屑电车', artist: '夜行学生会', platform: 'qq', match: '星屑电车 · 完整版', confidence: 94 },
  { id: 's4', title: '风穿过琴房', artist: '白噪音研究所', platform: 'qq', match: '风穿过琴房 · 纯音乐', confidence: 92 },
  { id: 's5', title: '不插电午后', artist: '林间邮差', platform: 'kugou', match: '不插电午后 · Live', confidence: 91 },
  { id: 's6', title: '青空回响', artist: '薄荷汽水', platform: 'kugou', match: '青空回响 · 高品 192K', confidence: 95 },
]
