export interface DemoVideo {
  id: string
  title: string
  author: string
  views: string
  duration: string
  category: '主页' | '二次元' | '学习' | '初音未来'
  art: { from: string; to: string; ink: string; motif: 'stage' | 'stars' | 'book' | 'wave' }
  desc: string
  danmaku: string[]
}

export const videoCategories: DemoVideo['category'][] = ['主页', '二次元', '学习', '初音未来']

export const demoVideos: DemoVideo[] = [
  {
    id: 'v1',
    title: '把春天写成一首歌｜原创轻音乐 MV',
    author: '演示音乐社',
    views: '12.8 万',
    duration: '03:24',
    category: '主页',
    art: { from: '#FFB6D1', to: '#B9DFFF', ink: '#B82B63', motif: 'stage' },
    desc: '一段关于春日、电车与来信的原创音乐影像。',
    danmaku: ['前奏一响就心动了', '这个转场好丝滑', '耳机党集合', '画面配色太舒服了', '求歌名！', '循环第三遍'],
  },
  {
    id: 'v2',
    title: '新番导视：这一季值得留意的 8 部作品',
    author: '演示动画研究所',
    views: '8.6 万',
    duration: '08:12',
    category: '二次元',
    art: { from: '#D7C8FF', to: '#FFC7DD', ink: '#5B4BC4', motif: 'stars' },
    desc: '从作画、音乐与叙事节奏三个角度整理本季新番看点。',
    danmaku: ['作画回预定', '这个分镜好棒', '已加入追番列表', '音乐也太燃了', '希望不要高开低走'],
  },
  {
    id: 'v3',
    title: '番茄工作法真的有用吗？我连续记录了 30 天',
    author: '演示效率实验室',
    views: '5.2 万',
    duration: '06:45',
    category: '学习',
    art: { from: '#DDF3FF', to: '#FFE9C9', ink: '#2A7FAF', motif: 'book' },
    desc: '一份关于专注时长、环境音与任务拆分的实测记录。',
    danmaku: ['25 分钟刚刚好', '环境音真的有用', '已收藏，明天开始', '拖延症来学习了', '笔记做得好清楚'],
  },
  {
    id: 'v4',
    title: '电子歌姬的舞台：从调声到现场感的制作拆解',
    author: '演示虚拟舞台',
    views: '9.4 万',
    duration: '05:38',
    category: '初音未来',
    art: { from: '#B9F1EC', to: '#C8D7FF', ink: '#0E8C88', motif: 'wave' },
    desc: '用可视化波形与分轨演示，聊聊虚拟歌声里的「呼吸感」。',
    danmaku: ['调声太细了', '这个混音好通透', '双厨狂喜', '学到了，回去试试', '高音部分起鸡皮疙瘩'],
  },
]

export interface DemoLiveRoom {
  id: string
  platform: 'bilibili' | 'twitch'
  title: string
  streamer: string
  category: string
  viewers: string
  tag: string
  art: { from: string; to: string; ink: string }
  chat: { user: string; text: string; color: string }[]
}

export const liveRooms: DemoLiveRoom[] = [
  {
    id: 'b1',
    platform: 'bilibili',
    title: '深夜点歌台｜把喜欢的歌慢慢唱给你听',
    streamer: '星野眠眠',
    category: '虚拟主播 · 音乐',
    viewers: '2.4 万',
    tag: '音乐',
    art: { from: '#FFB7D2', to: '#B9DFFF', ink: '#B82B63' },
    chat: [
      { user: '橘子汽水', text: '点一首慢歌，晚安曲！', color: '#FF8FB3' },
      { user: '夜航星', text: '今天的声线好温柔', color: '#7CA8E8' },
      { user: '薄荷加冰', text: '来了来了，前排坐下', color: '#58B6B0' },
      { user: '纸飞机', text: '这个和声绝了', color: '#D29B4A' },
      { user: '小电视迷', text: '求歌单～', color: '#A78BFA' },
    ],
  },
  {
    id: 'b2',
    platform: 'bilibili',
    title: '新番同步看！第一集 reaction',
    streamer: '二次元放映室',
    category: '动画 · 一起看',
    viewers: '1.1 万',
    tag: '二次元',
    art: { from: '#D7C8FF', to: '#FFC5DC', ink: '#5B4BC4' },
    chat: [
      { user: '团子', text: '这个 OP 好听！', color: '#FF8FB3' },
      { user: '阿宅日常', text: '作画好稳', color: '#7CA8E8' },
      { user: '星屑', text: '名场面要来了', color: '#A78BFA' },
      { user: '茶茶', text: '笑死，弹幕比正片好看', color: '#58B6B0' },
    ],
  },
  {
    id: 'b3',
    platform: 'bilibili',
    title: '代码与咖啡｜一起安静写两小时',
    streamer: '今天不摸鱼',
    category: '学习 · 陪伴',
    viewers: '6,820',
    tag: '学习',
    art: { from: '#B9DFFF', to: '#DDF3FF', ink: '#1E6FA8' },
    chat: [
      { user: '柠檬水', text: '开始计时 50 分钟', color: '#E6A23C' },
      { user: '小满', text: '今天目标：写完报告', color: '#7CA8E8' },
      { user: '慢慢来', text: '一起加油', color: '#58B6B0' },
    ],
  },
  {
    id: 'b4',
    platform: 'bilibili',
    title: '手作时间：给站娘做一枚星形胸针',
    streamer: '手作小工坊',
    category: '生活 · 手工',
    viewers: '3,516',
    tag: '生活',
    art: { from: '#FFE2B8', to: '#FFC7DD', ink: '#A65B22' },
    chat: [
      { user: '棉花糖', text: '这个配色好可爱', color: '#FF8FB3' },
      { user: '阿纸', text: '材料链接有吗', color: '#D29B4A' },
      { user: '小铃铛', text: '手好巧！', color: '#A78BFA' },
    ],
  },
  {
    id: 't1',
    platform: 'twitch',
    title: 'Cozy rhythm game night · 一起打歌',
    streamer: 'MikaPlays',
    category: '音乐 · 节奏游戏',
    viewers: '8,420',
    tag: '音乐',
    art: { from: '#C7B8FF', to: '#FFC1DA', ink: '#5B3FC4' },
    chat: [
      { user: 'pixel_cat', text: 'that transition was so clean!', color: '#A78BFA' },
      { user: 'luna_byte', text: 'full combo incoming?', color: '#FF8FB3' },
      { user: 'mochi_dev', text: 'the chart looks fun', color: '#7CA8E8' },
      { user: 'night_owl', text: 'music selection is great tonight', color: '#58B6B0' },
    ],
  },
  {
    id: 't2',
    platform: 'twitch',
    title: 'Just Chatting · 聊聊独立游戏与音乐',
    streamer: 'KumoRadio',
    category: '聊天 · 电台',
    viewers: '3,180',
    tag: '聊天',
    art: { from: '#B9DFFF', to: '#E3DCFF', ink: '#3454B4' },
    chat: [
      { user: 'softwave', text: 'what headphones are you using?', color: '#7CA8E8' },
      { user: 'red_panda', text: 'first time here, love the vibe', color: '#FF8FB3' },
      { user: 'byte_bird', text: 'indie games soundtrack hits different', color: '#58B6B0' },
    ],
  },
  {
    id: 't3',
    platform: 'twitch',
    title: 'Indie dev diary · 给像素小屋加一扇窗',
    streamer: 'DevMochi',
    category: '游戏开发 · 创意',
    viewers: '1,960',
    tag: '游戏开发',
    art: { from: '#C9F0E4', to: '#B9DFFF', ink: '#167C72' },
    chat: [
      { user: 'tiny_forge', text: 'the lighting looks so cozy', color: '#58B6B0' },
      { user: 'pixel_cat', text: 'ship it!', color: '#A78BFA' },
      { user: 'luna_byte', text: 'can you add rain sfx?', color: '#FF8FB3' },
    ],
  },
  {
    id: 't4',
    platform: 'twitch',
    title: 'Late night lo-fi DJ set',
    streamer: 'DJ Komorebi',
    category: '音乐 · 虚拟主播',
    viewers: '5,740',
    tag: '音乐',
    art: { from: '#FFD2DF', to: '#B7CCFF', ink: '#7B3FB8' },
    chat: [
      { user: 'night_owl', text: 'this bassline is so smooth', color: '#A78BFA' },
      { user: 'mochi_dev', text: 'perfect study background', color: '#7CA8E8' },
      { user: 'softwave', text: 'track id please!', color: '#FF8FB3' },
    ],
  },
]

export const kazumiFacts = {
  name: 'Kazumi',
  author: 'Predidit 与 Kazumi 贡献者',
  license: 'GPL-3.0',
  version: '2.5.0',
  repo: 'https://github.com/Predidit/Kazumi',
  releases: 'https://github.com/Predidit/Kazumi/releases/latest',
  note: 'Kazumi 是独立开源项目，不是 MikuMiku 自主开发的功能。完整版随包附带未经修改的官方原版 APK；轻量版需单独安装。',
}

export interface AgentTask {
  id: string
  label: string
  prompt: string
  thinking: string
  plan: string[]
  tools: { name: string; args: string; result: string }[]
  final: string
  tag: string
}

export const agentTasks: AgentTask[] = [
  {
    id: 'search-music',
    label: '帮我搜索一首音乐',
    tag: '音乐',
    prompt: '帮我找一首适合傍晚散步时听的轻快歌曲，并加入试听队列。',
    thinking: '理解目标：寻找适合傍晚散步、节奏轻快的音乐，并加入播放队列。',
    plan: ['拆解心情关键词：傍晚、轻快、散步', '调用音乐搜索工具并筛选合适版本', '将选中的曲目加入待播队列'],
    tools: [
      { name: 'music.search', args: '关键词="傍晚 轻快 散步" · 优先 192K', result: '找到 6 首候选，已按节奏与音质排序' },
      { name: 'playlist.queue', args: '加入《晚风收信人》等 3 首', result: '已加入待播队列，等待你确认播放' },
    ],
    final: '我挑选了 3 首节奏舒缓、适合傍晚散步的曲目，并加入待播队列。你可以先试听第一首，如果不喜欢，我可以再换一批。',
  },
  {
    id: 'summarize-article',
    label: '总结当前文章',
    tag: '阅读',
    prompt: '帮我用三句话总结正在阅读的这篇文章。',
    thinking: '理解目标：读取当前已授权页面的正文，并生成三句话摘要。',
    plan: ['读取当前阅读页面的已加载正文', '提取主题、论据与结论', '输出三句话摘要并标注来源'],
    tools: [
      { name: 'page.read', args: '范围="当前已加载正文" · 不读取登录态数据', result: '读取 1,842 字，识别 4 个小节' },
      { name: 'text.summarize', args: '长度=3 句 · 语言=中文', result: '摘要草稿已生成' },
    ],
    final: '摘要：文章从「本地优先」出发，讨论个人数据为何应默认留在设备上；作者认为本地优先不是拒绝云端，而是把是否上传、何时上传的选择交还给用户；最后指出备份、迁移与安全更新是这种设计必须承担的责任。',
  },
  {
    id: 'study-plan',
    label: '帮我整理学习计划',
    tag: '计划',
    prompt: '把今天的待办整理成一份可执行的学习计划，并安排两个专注时段。',
    thinking: '理解目标：整理今日待办，按优先级拆分任务，并创建两个专注时段。',
    plan: ['读取已授权工作区中的待办清单', '按重要与紧急程度拆分任务', '创建两个专注时段并写入计划'],
    tools: [
      { name: 'workspace.read', args: '文件="今日待办.md" · 仅限已授权目录', result: '读取 5 条待办，其中 2 条标记为高优先级' },
      { name: 'plan.create', args: '时段=19:30–20:15 / 20:30–21:15', result: '已生成 2 个专注时段草稿，等待确认' },
    ],
    final: '我把今天的任务整理成了两个 45 分钟的专注时段：第一段先完成高优先级的报告大纲，第二段处理错题整理与复习。剩余的低优先级任务已移到明天，避免一次排得太满。',
  },
  {
    id: 'focus-task',
    label: '创建一个专注任务',
    tag: '常恒',
    prompt: '帮我创建一个 45 分钟的专注任务，主题是「整理读书笔记」。',
    thinking: '理解目标：在常恒中创建 45 分钟专注任务，并关联任务名称。',
    plan: ['确认时长与任务名称', '调用常恒专注计时接口', '等待你确认后开始计时'],
    tools: [
      { name: 'changheng.focus.create', args: '时长=45 分钟 · 名称="整理读书笔记"', result: '专注任务草稿已创建，尚未开始计时' },
    ],
    final: '已在常恒中准备好一个 45 分钟的专注任务「整理读书笔记」。按照安全策略，计时不会自动开始——你可以点击确认，或者直接到常恒中手动开始。',
  },
]
