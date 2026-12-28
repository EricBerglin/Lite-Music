export type FeedPlatformId =
  | 'all'
  | 'bilibili'
  | 'zhihu'
  | 'gcores'
  | 'chuapp'
  | 'ithome'
  | 'ifanr'
  | 'v2ex'
  | 'bangumi'

export type FeedCategory = '推荐' | '二次元' | '科技' | '生活'

export interface FeedComment {
  id: string
  author: string
  color: string
  text: string
  time: string
  likes: number
  replies?: { id: string; author: string; text: string; time: string; likes: number }[]
}

export interface FeedPost {
  id: string
  platform: Exclude<FeedPlatformId, 'all'>
  sourceLabel: string
  category: FeedCategory
  title: string
  excerpt: string
  author: string
  time: string
  likes: number
  favorites: number
  images: { key: string; caption: string }[]
  body: string[]
  access: 'full-demo' | 'excerpt-demo'
  accessNote: string
  comments: FeedComment[]
  hot?: boolean
  badge?: string
}

export const feedPlatforms: { id: FeedPlatformId; label: string; color: string }[] = [
  { id: 'all', label: '全部来源', color: '#FF4D8D' },
  { id: 'bilibili', label: 'B站', color: '#FB7299' },
  { id: 'zhihu', label: '知乎', color: '#1772F6' },
  { id: 'gcores', label: '机核', color: '#F5A623' },
  { id: 'chuapp', label: '触乐', color: '#E5484D' },
  { id: 'ithome', label: 'IT之家', color: '#D92D20' },
  { id: 'ifanr', label: '爱范儿', color: '#7C4DFF' },
  { id: 'v2ex', label: 'V2EX', color: '#4A5568' },
  { id: 'bangumi', label: 'Bangumi', color: '#F091B6' },
]

export const feedCategories: FeedCategory[] = ['推荐', '二次元', '科技', '生活']

/**
 * 图文信息流演示数据：全部正文、评论、图片均为本站原创样例，用于演示排版与交互；
 * 不代表对应平台的真实内容或实时抓取结果。
 */
export const feedPosts: FeedPost[] = [
  {
    id: 'bili-01',
    platform: 'bilibili',
    sourceLabel: 'B站 · 专栏',
    category: '二次元',
    title: '把春天装进播放器：一份关于「心动歌单」的设计手记',
    excerpt: '我们试着把「喜欢一首歌」的瞬间拆开来看：它可能来自前奏的第一秒，也可能来自某句刚好被听见的歌词。',
    author: 'MikuMiku 设计室',
    time: '2 小时前',
    likes: 1286,
    favorites: 432,
    images: [
      { key: 'aurora', caption: '图 1 · 用粉与冰蓝描绘「心动」的色谱' },
      { key: 'vinyl', caption: '图 2 · 唱片、封面与歌词的层次关系' },
      { key: 'desk', caption: '图 3 · 播放页草图与配色推演' },
    ],
    body: [
      '我们试着把「喜欢一首歌」的瞬间拆开来看：它可能来自前奏的第一秒，也可能来自某句刚好被听见的歌词。于是，一个歌单不再只是歌曲的集合，而更像一本会随着心情翻页的私人杂志。',
      '在 MikuMiku 的纯白卡片首页里，Daily 24 与 AI Mix 被放在最顺手的位置。前者从红心画像、热歌、相似歌手与新歌中挑选 24 首；后者尝试在熟悉的品味之外留出探索空间。两者都尽量减少重复，让「发现」保持新鲜。',
      '封面、标题、歌词与进度条之间的关系，比堆叠更多按钮更重要。我们把最常用的播放、收藏与切歌留在拇指自然抵达的地方，把均衡器、睡眠定时与音质切换收进二级面板，让界面在需要时出现，不需要时退后。',
      '这份手记不是功能清单，而是关于「陪伴感」的一次整理：好的工具不应该打断你正在听的歌，而应该让你更自在地回到音乐里。',
    ],
    access: 'full-demo',
    accessNote: 'B 站图文演示：支持正文、多图与评论区互动展示。',
    comments: [
      {
        id: 'c1',
        author: '橘子汽水',
        color: '#FF8FB3',
        text: '「歌单像一本会翻页的私人杂志」这句好喜欢，界面留白确实很舒服。',
        time: '1 小时前',
        likes: 86,
        replies: [
          { id: 'c1r1', author: 'MikuMiku 设计室', text: '谢谢喜欢，后面会继续打磨歌词页的滚动节奏。', time: '52 分钟前', likes: 23 },
          { id: 'c1r2', author: '夜航星', text: '同感，纯白卡片配樱粉真的很耐看。', time: '40 分钟前', likes: 12 },
        ],
      },
      {
        id: 'c2',
        author: '薄荷加冰',
        color: '#68B8EE',
        text: '希望以后能分享自己的主题配色，卡片风也很有趣。',
        time: '38 分钟前',
        likes: 41,
      },
    ],
    hot: true,
    badge: '编辑精选',
  },
  {
    id: 'bili-02',
    platform: 'bilibili',
    sourceLabel: 'B站 · 动态',
    category: '二次元',
    title: '小电视二楼更新记录：弹幕、画面比例与「仅听音频」',
    excerpt: '当视频只剩声音，它也可以自然地回到音乐播放器。我们记录了这次小电视空间里几个容易被忽略的细节。',
    author: '小电视观察员',
    time: '昨天',
    likes: 864,
    favorites: 219,
    images: [
      { key: 'skyline', caption: '图 1 · 视频播放页与弹幕层示意' },
      { key: 'night', caption: '图 2 · 夜间模式下的播放器控制区' },
    ],
    body: [
      '小电视空间藏在首页下拉的「二楼」。它支持主页、二次元、学习、初音未来四个分区，点开视频后进入原生 Media3 DASH 播放页，清晰度、倍速、画面比例都可以按需调整。',
      '弹幕不是装饰。我们为它准备了开关、显示区域、字体大小、不透明度与滚动速度等调节项，让弹幕既能成为陪伴，也不会遮挡真正想看的内容。',
      '「仅听音频」是这次更新里最受欢迎的小功能：当你想把一段访谈、一场歌回或一首现场当作背景声，视频画面会收起，播放状态则交还给音乐胶囊。',
    ],
    access: 'full-demo',
    accessNote: 'B 站动态演示：支持正文、多图与评论展示。',
    comments: [
      {
        id: 'c3',
        author: '一只团子',
        color: '#C7A6FF',
        text: '仅听音频太实用了，通勤路上经常用。',
        time: '20 小时前',
        likes: 57,
        replies: [{ id: 'c3r1', author: '小电视观察员', text: '感谢反馈，弹幕速度也可以调慢一点试试。', time: '18 小时前', likes: 9 }],
      },
    ],
  },
  {
    id: 'zhihu-01',
    platform: 'zhihu',
    sourceLabel: '知乎',
    category: '科技',
    title: '为什么我们仍然需要一款「本地优先」的内容工具？',
    excerpt: '当所有服务都要求登录、同步和订阅时，把数据留在设备上反而成了一种难得的自由。',
    author: '演示答主 · 离线主义',
    time: '3 小时前',
    likes: 532,
    favorites: 168,
    images: [{ key: 'paper', caption: '图 1 · 本地数据与云端服务的边界示意' }],
    body: [
      '本地优先并不意味着拒绝云端，而是把选择权交还给使用者：哪些数据只留在设备上，哪些请求需要主动发起，哪些服务值得配置自己的密钥。',
      '在这个思路下，阅读进度、播放历史、书签与缓存文件都应该首先属于你的手机，而不是某个需要登录的账号。只有当用户主动触发 AI 或同步功能时，必要的数据才离开设备。',
      '当然，本地优先也意味着更多责任：备份、迁移与安全更新都需要被认真设计。它不是一句口号，而是一连串具体的产品取舍。',
    ],
    access: 'excerpt-demo',
    accessNote: '第三方来源演示仅展示摘要与节选，完整正文的可用范围取决于来源授权与访问规则。',
    comments: [],
    badge: '摘要演示',
  },
  {
    id: 'gcores-01',
    platform: 'gcores',
    sourceLabel: '机核 GCORES',
    category: '生活',
    title: '声音的形状：从环境音到专注空间的五个练习',
    excerpt: '雨声、海浪与风声并没有旋律，却能在很多时候替我们挡住世界的噪音。',
    author: '演示作者 · 声场',
    time: '5 小时前',
    likes: 318,
    favorites: 97,
    images: [{ key: 'mountain', caption: '图 1 · 用颜色记录不同环境音的质感' }],
    body: [
      '把注意力放回声音本身，是很多专注练习的起点。有人需要绝对安静，也有人需要一层稳定的背景声来隔绝突发噪音。',
      '环境音的关键不在「多」，而在「稳定」：音量不要压过思考，变化不要过于突兀。混音时可以先只开一层，再逐步加入另一层，找到适合自己的比例。',
      '如果你正在准备一段需要深度投入的工作，不妨先选一个十五分钟的计时，把手机翻面放好，再从一段熟悉的声音开始。',
    ],
    access: 'excerpt-demo',
    accessNote: '第三方来源演示仅展示摘要与节选，完整正文的可用范围取决于来源授权与访问规则。',
    comments: [],
    badge: '摘要演示',
  },
  {
    id: 'chuapp-01',
    platform: 'chuapp',
    sourceLabel: '触乐',
    category: '二次元',
    title: '当虚拟角色开始「陪伴」：二次元产品的下一站',
    excerpt: '从立绘到语音，再到能够记住你偏好的助手，虚拟角色的边界正在变得更柔软。',
    author: '演示作者 · 像素花园',
    time: '6 小时前',
    likes: 276,
    favorites: 64,
    images: [{ key: 'tea', caption: '图 1 · 角色、界面与陪伴感的关系' }],
    body: [
      '虚拟角色的魅力从来不只来自外观。真正让人愿意停留的，是她在恰当时刻给出的回应：一句问候、一段熟悉的旋律，或者一次不打扰的安静陪伴。',
      '当工具型应用开始引入角色形象，设计者需要格外克制：角色不应该遮挡信息，也不应该打断操作，而更像一个出现在角落、随时可以互动的朋友。',
      '这或许就是「陪伴感」最难的部分——它需要被感受到，而不是被反复强调。',
    ],
    access: 'excerpt-demo',
    accessNote: '第三方来源演示仅展示摘要与节选，完整正文的可用范围取决于来源授权与访问规则。',
    comments: [],
  },
  {
    id: 'ithome-01',
    platform: 'ithome',
    sourceLabel: 'IT之家',
    category: '科技',
    title: 'Android 应用为什么重新开始重视「原生体验」？',
    excerpt: '更轻的体积、更稳的后台播放、更细致的动效，原生开发正在找回自己的节奏。',
    author: '演示作者 · 终端观察',
    time: '8 小时前',
    likes: 405,
    favorites: 88,
    images: [{ key: 'skyline', caption: '图 1 · 原生界面与系统能力的协作' }],
    body: [
      '当跨平台方案越来越成熟，原生开发的价值反而变得更具体：它体现在系统媒体会话的无缝衔接，体现在复杂手势的跟手程度，也体现在长时间后台播放时的稳定性。',
      'Kotlin 与 Jetpack Compose 让界面代码更简洁，Media3 则把播放、字幕与音轨切换统一到一套架构里。对于音乐、视频这类对体验敏感的应用，这些底层能力很难被简单替代。',
      '当然，原生并不等于更好，真正决定体验的仍然是产品对细节的取舍。',
    ],
    access: 'excerpt-demo',
    accessNote: '第三方来源演示仅展示摘要与节选，完整正文的可用范围取决于来源授权与访问规则。',
    comments: [],
  },
  {
    id: 'ifanr-01',
    platform: 'ifanr',
    sourceLabel: '爱范儿',
    category: '生活',
    title: '把手机调成「专注模式」之前，先整理你的数字桌面',
    excerpt: '真正有效的效率工具，往往不是增加更多功能，而是帮你少做几个决定。',
    author: '演示作者 · 慢速科技',
    time: '10 小时前',
    likes: 229,
    favorites: 73,
    images: [{ key: 'desk', caption: '图 1 · 一个更安静的数字工作台' }],
    body: [
      '很多人的手机里同时住着娱乐、工作与生活：一边是歌单和视频，一边是待办、日历与笔记。问题不在于它们放在一起，而在于切换时是否足够顺滑。',
      '把专注计时、环境音与待办放在同一个空间里，可以减少「打开哪个应用」的犹豫；而把通知收起来、只保留必要的提醒，则能让注意力更完整地留在当下。',
      '工具不会替你专注，但它可以让开始专注这件事，变得容易一点。',
    ],
    access: 'excerpt-demo',
    accessNote: '第三方来源演示仅展示摘要与节选，完整正文的可用范围取决于来源授权与访问规则。',
    comments: [],
  },
  {
    id: 'v2ex-01',
    platform: 'v2ex',
    sourceLabel: 'V2EX',
    category: '科技',
    title: '做了一个把歌单从三个平台搬到一起的小工具，聊聊匹配里的坑',
    excerpt: '同名歌曲不一定是同一首，不同平台的分轨、时长与版本信息会让匹配变得比想象中麻烦。',
    author: 'demo_node',
    time: '12 小时前',
    likes: 187,
    favorites: 52,
    images: [],
    body: [
      '最开始以为匹配只是字符串比对，真正做起来才发现，同名歌曲可能是翻唱、伴奏、现场版，甚至只是标题里多了几个符号。',
      '后来我们给匹配加上了歌手、时长与版本关键词的权重，并允许对高置信度的同名结果进行「精确锁源」。批量处理时按小批次推进，失败的那几首可以单独重试。',
      '另一个容易被忽略的点是权限：外部歌单是否公开、是否需要登录，都会直接影响导入成功率。把限制提前告诉用户，比失败后给一个模糊报错要好得多。',
    ],
    access: 'excerpt-demo',
    accessNote: '第三方来源演示仅展示摘要与节选，完整正文的可用范围取决于来源授权与访问规则。',
    comments: [],
  },
  {
    id: 'bangumi-01',
    platform: 'bangumi',
    sourceLabel: 'Bangumi',
    category: '二次元',
    title: '新番开播前，如何用一张表安排自己的追番节奏？',
    excerpt: '把想看、在追和已看完分开，比单纯收藏更容易坚持。',
    author: '演示作者 · 放送日历',
    time: '昨天',
    likes: 302,
    favorites: 121,
    images: [{ key: 'night', caption: '图 1 · 一周追番时间轴示意' }],
    body: [
      '每个季度新番开播时，最容易被忽略的不是「看什么」，而是「什么时候看」。把放送时间填进日历，往往比堆一长串待看列表更有效。',
      '可以按星期把作品分成几组，每天只安排一到两部；对于长篇或需要连贯剧情的作品，留出整块时间比碎片化观看体验更好。',
      '追番工具只是辅助，真正的节奏仍然由你决定。',
    ],
    access: 'excerpt-demo',
    accessNote: '第三方来源演示仅展示摘要与节选，完整正文的可用范围取决于来源授权与访问规则。',
    comments: [],
    badge: '新番讨论',
  },
  {
    id: 'bili-03',
    platform: 'bilibili',
    sourceLabel: 'B站 · 专栏',
    category: '生活',
    title: '常恒手记：一个不打扰你的专注空间应该长什么样',
    excerpt: '它不应该像后台管理系统。计时、环境音、待办与笔记，只需要在正确的时间出现。',
    author: '常恒设计组',
    time: '2 天前',
    likes: 643,
    favorites: 204,
    images: [{ key: 'paper', caption: '图 1 · 奶白与浅蓝构成的安静工作台' }],
    body: [
      '常恒最初只是一个小小的问题：能不能把「开始专注」这件事变得简单一点？于是有了圆形计时器、可叠加的环境音和一张随手可写的便签。',
      '我们没有把所有功能都塞进首屏，而是把它们分进「此刻 / 计划 / 身心 / 我的」四个空间。此刻用来开始，计划用来安排，身心用来记录，我的用来看见自己的节奏。',
      '在视觉上，常恒从活泼的粉白过渡到奶白与浅蓝。它仍然是 MikuMiku 的一部分，但更像房间里那张安静的书桌。',
    ],
    access: 'full-demo',
    accessNote: 'B 站图文演示：支持正文、多图与评论区互动展示。',
    comments: [
      {
        id: 'c4',
        author: '慢慢来',
        color: '#7BC6A4',
        text: '奶白配浅蓝好舒服，专注的时候看着不累。',
        time: '1 天前',
        likes: 34,
      },
    ],
  },
  {
    id: 'zhihu-02',
    platform: 'zhihu',
    sourceLabel: '知乎',
    category: '生活',
    title: '电子书、小说与资讯放在同一个书架，会带来什么问题？',
    excerpt: '聚合并不等于堆叠。来源、进度与权限需要被清楚地分开，用户才知道自己在读什么。',
    author: '演示答主 · 纸页',
    time: '2 天前',
    likes: 264,
    favorites: 80,
    images: [{ key: 'library', caption: '图 1 · 统一书架中的来源标识' }],
    body: [
      '把不同来源的内容放在一起，最大的挑战不是技术，而是预期管理：哪些内容可以离线保存，哪些只有摘要，哪些需要跳转原文。',
      '清晰地区分「本地导入」「在线书源」与「OPDS 目录」，并在界面上保留来源标签，可以让用户随时知道内容的来处。',
      '阅读器本身则应尽量安静：字号、行距、背景与进度记忆，比花哨的翻页动画更重要。',
    ],
    access: 'excerpt-demo',
    accessNote: '第三方来源演示仅展示摘要与节选，完整正文的可用范围取决于来源授权与访问规则。',
    comments: [],
  },
]
