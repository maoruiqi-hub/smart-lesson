# 学习向导 · Web 学生端三人并行开发计划

T6-2 个性化学习导航与自适应学习引擎　｜　2026-12-18　｜　smart-lesson / main / c90a0d7

> **共同目标**　学生进来能回答三个问题。今天该学什么？为什么推荐我走这条路？学完后，我能在下一场战斗里做出什么不同的选择？
>
> 只做 Web 学生端及其需要的 Spring Boot 接口。教师管理页面维持现状，保留既有课程、任务、题库及批改入口。鸿蒙端不在本次分工内。文中标为“拟增”的接口、数值和排期是本轮设计，外组协议待联调确认。

| 负责人 | 完整交付线 | 今天先开哪几个文件 | 第一次独立演示 |
|---|---|---|---|
| **A　爬塔与战斗** | 登录选课、共用导航、真实路线、诊断、回合抉择、奖励和续局 | `router/index.js`、`TowerMap.vue`、`TowerRunServiceImpl.java` | 同一节点选备战或直攻，刷新后选择保留，通关只结算一次 |
| **B　知识与学习** | 对接子项目一、知识地图、任务、资源、视频行为、错题和专项练习 | `KnowledgeGraph.vue`、`TaskList.vue`、`CourseResourcePreview.vue` | 从薄弱点跳到指定视频片段，练三题，回到原节点。作业有独立提交记录 |
| **C　首页与推荐** | 对接子项目三、首页驾驶舱、成绩反馈、能力雷达、规则与 LLM、效果验证 | `DataCenter.vue`、`StudentAbilityMapPanel.vue`、`RecommendationServiceImpl.java` | 同课两名学生看到不同路线。点开理由有依据，完成后建议会变 |

**直接定位**　[A 塔图与战斗](#a)　｜　[B 知识与学习](#b)　｜　[C 首页与推荐](#c)　｜　[约定和样例](#fixtures)　｜　[联合验收](#acceptance)

### 三个人现在各自怎么开工

**三人先拉取包含本计划的 `main`，再从同一版本各自建分支，直接完成各自的前端、后端、数据、测试和演示。** 开发期无需拉取另两人的分支。每个人都使用仓库现有入口和下文样例。各分支以可以独立构建为验收标准，分支间只约定页面地址、输入和输出。下文的 A、B、C 是三名成员，子项目一、三是另外两组。

| 人员 | 自己打开的现有入口 | 自己完成的全过程 | 其他功能尚未合入时怎么测 |
|---|---|---|---|
| **A** | `/tower-map?courseId=1` | 读档、生成路径、备战或直攻、作答、结算、奖励、恢复 | 用样例 `study` 建图，注入 `receipt` 及不合格变体。自己验证带盾、无盾、过期与重放。首页只验登录后的目标地址 |
| **B** | `/course/1/knowledge-graph?kpId=102` | 取图、状态、资源定位、采集、三题练习、任务提交与错题 | 用一组样例和本地题目，直接给页面传 `R7/N4`。自己核验数据库记录与返回网址，不依赖真实塔局、首页或模型 |
| **C** | `/data-center?courseId=1` | 成绩接入、学习指标、雷达、推荐、反馈、刷新和降级 | 自备 `study`、`assessment` 和 `latestRun` 响应，改变任务、成绩和回看内容重算。验证行动目标，不依赖塔图或播放器实现 |

**判断能否并行的标准**　把另外两个分支都拿掉，自己的构建、接口测试、页面主要流程和异常演示仍能完成。每人写一份本模块的验收记录即可独立交付。最终把三份成果放在一起时，只核验真实数据在三者之间流动是否正确。

### 并行排期与最后一次集成

按三人各自负责一条完整功能线、每天一个工作日估算，有效开发 8 天，另留 2 天联调与提交。没有串行的准备期。若某条线提前完成，直接按自己的清单补异常测试和录制片段。

| 时间 | A　塔局 | B　学习 | C　向导 |
|---|---|---|---|
| D1 | 用样例载入 R7/N4，验证带盾、无盾两种状态，查现有守卫 | 直接打开知识点详情，跑三点图、两种资源、任务列表，确认一组字段 | 直接打开数据中心，用样例算出 57.5、1/3、2/3，确认三组字段 |
| D2 | 完成登录选课分流、读档、恢复旧局 | 完成地图状态、前置和任务状态合并 | 完成成绩适配、首屏指标、趋势及空数据 |
| D3–D4 | 做服务端路线、诊断、回合判题，验证地图和可走边一致 | 做视频定位、有效区间采集、正式作业和专项提交 | 做候选排序、行动选择、能力雷达下钻 |
| D5 独立演示 | 注入训练记录，做一次真实备战、战斗和领奖 | 真实播放、真实练习、查询训练结果，验证回塔参数 | 同课两人、同人前后各跑一次，验证推荐变化与目标地址 |
| D6–D7 | 打法组合、幂等、旧局兼容、断网恢复 | 双播放器去重、错题、退回、附件，联调一组 | 模型、反馈、异常降级，联调三组 |
| D8 分支验收 | 只用 A 分支做完整回归，留塔局接口与战斗演示 | 只用 B 分支做完整回归，留课程接口与学习演示 | 只用 C 分支做完整回归，留算法案例、成绩接口与首页演示 |
| D9 合并验证 | 在集成分支合并三个已自测分支，查存档和奖励 | 验证真实资源、专项记录和正式任务 | 验证真实数据、推荐与反馈变化 |
| D10 交付 | 源码打包、重建和启动说明 | 录制并压缩完整演示 | 汇编 API 文档，核对验收证据 |

### 先看一局怎么发生

以仓库已有的 Python 课程方向举例。以下知识点、成绩、视频时间和编号是**联调样例**，用来统一三人的测试预期。

1. **出发前选目标**。小林打开“远征营地”，看见本课已掌握 1/3 个知识点，最近两次正式得分率 80% 和 40%，已交 2/3 项。右侧向导写着“列表切片测验得分率 40%，你又看了两次右边界的例子。先看 02:00–02:30，再做三道切片题。”同时保留“继续上次战斗”和“明天到期的作业”。
2. **读图选路**。点“为什么先学这个”，地图亮起“索引 → 切片 → 列表推导式”。索引已掌握，切片薄弱，推导式尚无证据。本局切片精英战已开放。怪物意图显示“下一题为多选，失误损失 12 HP”。小林只剩 11 HP，可以走两条路。
3. **绕去备战**。点“拆解例题”，播放器直接跳到 02:00，展示另一组输入，让学生预测 `a[1:4]` 取到哪些下标。三道新题答对两道，拿到本场一张“演算护盾”。无需刷完整视频，已经会做的同学可直接练。回到原关，选择在高风险多选题前用盾，失误抵消 12 HP，错题依然如实记录。
4. **或者直接进攻**。熟练的小安可以保留额外金币的机会，直接挑战同一精英。首战全对才多得 10 枚金币，能在下一家商店多买一件补给。小安若已掌握切片，向导优先引导他挑战推导式，两人的必交任务仍然全都可见。
5. **战后决定下一步**。战报先给出真实题数、失分点和能力变化。若本次仍错在负步长，向导换成“反向切片”的例题，若掌握度达标，就点亮下一知识点。学生可以回看错题，也能拿着新选的战术继续爬塔。已交作业、正式分数和塔内胜负分开显示。

这一局里，推荐改变去哪儿，资源改变怎么打，判题改变下一次推荐。课程学习入口始终可用，临近截止时学生能从任一非战斗页直接交作业。

### 老师的要求如何落在屏幕和操作上

| 任务书验收项 | 游戏内位置与操作 | 数据依据和验收证据 | 主责 |
|---|---|---|---|
| 首页学习进度、成绩趋势、任务完成 | 营地首屏有掌握进度、成绩折线、委托进度。点任一项进入明细 | 换课程后分母、趋势、待办一起更新。展示无成绩、真实零分和重交三种情况 | C，A 接入口 |
| 调子项目一获取知识图谱 | “知识地图”看全课关系，“本局路线”看本次能走的房间。知识点可双向定位 | 改一条前置关系后，全课图刷新，新局路线随之改变。已开局保存原进度 | B 供图，A 生成路线 |
| 已掌握、学习中、薄弱点 | 节点外圈显示状态，中心图标表示房间类型，锁单独表示准入 | 色彩、图标、文字共同编码。能查看锁定知识点的前置与资源 | B，A 复用 |
| 课程任务列表 | 委托板按未交、退回、已交、已批改分组，独立标注截止情况 | 从任意路线直达正式测验、文本或附件作业。提交后首页同步 | B |
| 资源中心 | 补给站按当前知识点筛选，视频可定位片段，文档能预览或下载 | 两种播放器都能采集重看，跳进度、切后台、重复上报不算额外观看 | B |
| 使用子项目三的成绩与反馈 | 战绩页查看发布的正式成绩、评语、知识点表现，跳转对应补弱行动 | 演示真实接口请求、课程过滤、同一任务重批改和待批改状态 | C |
| 成绩、任务、行为联合分析，LLM 动态推荐 | 向导给一个首选行动和一个备选，展示依据，直达资源、专项练习或委托 | 同课两人结果不同，同人学习前后结果变化，保留模型成功和降级两条记录 | C 算法，B 采集，A 落地 |
| 能力点关联知识点并可视化 | 营地和战报共用雷达。点能力维度看支撑知识点，再定位可练关卡 | 同一维度能追溯到知识点和答题证据。装备、等级不提高课程能力 | C |
| 接口文档、源码和演示 | 每人维护自己的一节接口和测试记录，最后汇编 | 源码.rar、明确的 API 接口文档、演示.mp4，时长严格小于 5 分钟且大小严格小于 50 MB | A 打包，B 录制，C 汇编 |

### 开工前统一的数据与接口

路径简写 `F = frontend/src`，`J = backend/src/main/java/com/neu/CoursePlatform`，`R = backend/src/main/resources`。沿用 Vue 3、Vue Router、Element Plus、Axios 和 `F/utils/echarts.js` 已注册的折线图、关系图和雷达图。后端沿用 Java 17、Spring Boot、MyBatis-Plus、现有 HttpSession 和数据库。开发先跑隔离测试，集成时使用独立的 PostgreSQL 或校方兼容库，保留现有数据。

<a id="a"></a>

## A · 塔图、战斗与奖励

### A 的独立开工卡

- 拉取 `main` 后，从该分支新建 `feat/web-tower`。第一项测试把 `study`、`latestRun` 输入 A 自己的读档与建图函数。浏览器从 `/tower-map?courseId=1` 进入，选择 R7/N4。
- 测试中让 `t62DrillV1` 的本地替身依次返回 D9、1/3、其他学生、其他节点、空值。A 自己保存装备、出牌和奖励状态。只在自己模块校验返回地址，测试中直接把查询串传给塔图。
- 单独演示“选打法 → 进入关卡 → 用盾 → 暂停恢复 → 战斗结算 → 领取奖励”。即使拿掉 B、C 两份代码，也能用本地题包跑完。最终联合验收才把 D9 换成真实专项结果。

**交付目标**　学生能读懂路线、选打法、带着复习成果进入战斗，断网重进后接着上次选择继续。主线通关、课程掌握、正式成绩三者可以分别查询。

### A1　接通首页和老入口　D1–D2

- 独占 `F/router/index.js`、`F/router/__tests__/`、`F/utils/authContext.js`、`F/utils/visualMode.js`、`F/views/{Login,Register,CourseList,MainLayout,TowerMap,FloorView}.vue`、`F/components/{GameHud,BattleRoom,BossRoom,DiagnosisRoom,RewardDraft}.vue`。新增组件放 `F/student/tower/`。导航工具放本模块 `F/student/tower/`，B、C 不依赖它。各个页面的教师分支保持原样。
- 后端独占 `J/profile/controller/ProfileApiController.java` 的塔局方法、`J/service/impl/{TowerRunServiceImpl,TowerQuestionPackServiceImpl,TowerGrowthServiceImpl,TowerDiagnosisAsyncService}.java`、对应接口和塔局测试。新增类放 `J/student/tower/`。A 独立维护会话退出和塔局权限。A、B 写入答题证据时均调用基线的 `LearningEvidenceService`，保留其原有签名。C 只读证据。
- 在 `MainLayout` 的学生分支加一行固定入口“营地、塔图、知识地图、委托、资源、错题”。战斗时收成“暂停并离开”，待保存完成后允许跳出。HUD 显示课程、血量、金币，点头像进入成长档案。读题区域和资源正文保留清晰底色，游戏图标旁保留中文功能名。
- 本模块 `destination(action, context)` 根据行动类型生成 Vue Router 的命名路由。`masteryState(score)` 统一状态。`returnToOrigin(context)` 校验当前账号和课程。只改 `router/index.js` 中学生分流，不让学生跳转规则覆盖教师首页。

| 点击或旧入口 | 唯一目标 | 维护人与细节 |
|---|---|---|
| 登录完成、选择课程、`/dashboard`、旧 `room=start` | `/data-center?courseId=1` | C 的营地。没有可用课程先去 `/courses`。有授权的明确深链优先恢复 |
| `/profile`、旧 `room=rest` | `/data-center?tab=ability&courseId=1` | C 整合画像、成就、雷达。真实休息房用 `nodeId`，不借用画像地址 |
| `/stats`、`/learning-analysis`、旧 `room=event` | `/data-center?tab=grades&courseId=1` | C 只展示本人数据。带 `taskNo` 时展开对应已发布反馈 |
| `/progress`、旧 `room=progress` | `/data-center?tab=progress&courseId=1` | C 展示学习进度和任务分母，保留跳转 |
| `/wrong-book`、旧 `room=shop` | `/task/1?tab=mistakes&courseId=1` | B 真实错题页。将旧链接直接重定向到任务页的错题标签，商店用具体房间 |
| `graph / map` | `/course/1/knowledge-graph?kpId=102` 或 `/tower-map?courseId=1&kpId=102` | B 和 A 分别响应 `kpId`。同课程同一个点可能有多个房间，优先当前可进入的战斗，其次展示最近前置 |
| `resource / task / drill` | `/course-resource/701/preview` 或 `/lesson/8`、`/task/detail/503`、`/knowledge-point/102?courseId=1&mode=drill` | B 接管详情与下一步。统一携带合法上下文，不能把 `lesson-8` 当上传资源编号 |
| 战斗继续、未领奖励 | `/tower-map` 定位对应节点，再经服务端恢复到 `/floor/:kpId` 或奖励面板 | A 从服务端读取 `runId/nodeId/evaluationId`，直接拼地址不能开锁或新发奖励 |

更换账号时清理旧 `courseStudentNo`、课程、缓存和未提交动作。退出同时清理服务端会话。覆盖注册失败、登录超时、会话过期、选课、切课、失效深链。路由测试直接调用真实守卫或真实 Router，替换测试文件内复制一套守卫的做法。

### A2　让地图上画出的线都能走　D2–D4

1. **先读档**。新增只读 `latest` 查询，按学生和课程取活跃局，若无则取最近完结局。营地访问不调用旧 `getOrCreateActiveRun`。仅在学生主动开始新局时生成。重开活跃局须展示将归档的局次并确认。旧存档可继续到结算，已发金币、道具、正式提交和掌握记录原值保留。
2. **选择目标**。从本模块的 `TowerStudyReader` 取 `study.nodes/edges`。URL 的 `kpId` 或学生手动点选的目标放在首位。缺省按已知薄弱点、尚未评估的入门点、能继续的学习中节点排序，同级按重要度降序、ID 升序。生成时记录 `graphVersion` 及规则版本。换建议只移动推荐标识，不重新生成当前局。
3. **按依赖构造一局**。只用 `prerequisite` 边做拓扑排序，`from` 是先修，`to` 是后继。先取目标的未掌握前置闭包，再取目标和可学后继。每局最多 8 个知识点，超过时切成连续小段，显示本段终点与后续目标。多个互无依赖的点可同时开放，先后顺序由玩家决定。环内节点合并为可任选顺序的复习组，保留异常记录。去掉自环、未知端点和重复边。
4. **知识点变成房间**。未评估或薄弱点放三题诊断与指定精英，学习中进入普通战，掌握点可从全图复习。每段终点放综合 Boss。普通战或精英通关后，可插入一座休息点或商店。两条独立支线汇合时，节点列出所有必需前置节点，逐个满足才开放。地图上的补给支路永远不作为必需前置。
5. **渲染**。服务端 `nodes[]` 增加 `requires[]`、`optional`、`boundEliteId`、`reason`，`edges[]` 给 `fromNodeId,toNodeId,kind`。`kind` 为 `requires` 或 `optional`。拓扑层决定纵坐标，同层分列，SVG 路径只连接返回的边。旧局优先读 `unlockAfterNodeId`，辅助房可用 `parentNodeId` 补一条边。诊断的 `parentNodeId` 是被绑定战斗，不能用来反向解锁诊断。新版替换 `unlockChildren` 的任一父节点命中逻辑。
6. **处理例外**。缺题时在点上标“暂缺练习”，提供资源和反馈入口。生成前筛掉不可打的房间，标明其未测状态，不能把缺题算已掌握。已开局题目被撤时回到该节点，允许只重排未完成部分，无法生成则保留存档和营地入口。无图时允许查任务、资源、战绩。打完本段所有必经战与 Boss 即显示段落结算，未逛商店不阻塞。

**分叉样例**　`索引` 通关后同时开放 `切片` 和 `字典查询`，两点都在本局目标集合内且没有相互依赖时，玩家先打擅长的字典攒钱或先学切片都成立。综合 Boss 依赖两者。切片旁另挂休息房。只打字典，Boss 仍锁定。打完切片，Boss 开放。跳过休息，仍可结算。只含一条前置链的课程，照样能在每场战斗前选择备战或直攻。

### A3　把学习变成战术选择　D4–D7

战前先看怪物意图、影响的知识点、当前生命、奖励和预计练习题量。玩家点击地图先选中再确认进入，避免误点开战。以下是首轮调试参数，统一由服务端配置。

| 选择 | 触发及代价 | 本局真实效果 | 约束 |
|---|---|---|---|
| 备战 | 可看推荐片段、读例题或直接做 三题专项。至少答对 2 题，点“装备护盾” | 本节点下一次挑战可用一张演算护盾，答题前选用，抵消本题最多 12 HP 损失。答对也消耗 | 选择装备后放弃直攻奖金。本节点每次尝试限一张，重试须用上次战斗结束后取得的新回执。看视频本身不发牌 |
| 直攻 | 放弃本关护盾，马上开战 | 首次尝试全对且通关额外得 10 金币。普通通关仍可领奖 | 失败可练后再战，首战奖金不再开放。预览资源不锁选择 |
| 普通挑战 | 无专项、无配套资源或只想快速学习时可直接挑战 | 采用原始伤害与通关奖励 | 学习与作业入口无需游戏货币或生命值 |
| 战后选一 | 战胜后从现有 `RewardDraft` 选金币、补给或一个本局战术 | 金币用于后续商店，补给可恢复生命，战术影响接下来的答题回合 | 旧局仍按已生成的选项快照兑现。新局战术替换原第三项，仅对后续有效战斗开放 |
| 休息、商店 | 休息选恢复或复盘，商店用 20 金币买恢复补给或免费离开 | 恢复按上限结算，复盘可跳 B 的错题，回来仍在原房间 | 资料、提示和答案解析均可免费查看。补给不能换正式分或跳必交任务 |

**做出可组合的打法**　每次战后按 `runId + nodeId` 固定抽出一个尚可升级的战术作为第三项，最多装备两种。槽满时确认替换。重复选择升级一次。战前能看到当前组合与下一场意图。结算后本局战术清空，历史战报仍可看。

- **连击**。连续独立答对两题获得 6 点格挡，升级后 8 点。错题清空连击，格挡留到下一次受击，本场结束清零。连对四题可触发两次，格挡上限 16。
- **反思**。本场首次误答会标记该题知识点，后续首个同知识点独立答对时回 6 HP，升级后回 9 HP。题包没有同点后续题时不投放此战术。
- **蓄力**。前两题未受伤，第三题前获得 5 点格挡，升级后 8 点。可配合护盾保护开局。首轮先把连击和蓄力做通，再接反思。

结算顺序统一为“回合开始触发 → 出牌 → 提交 → 服务端判题 → 护盾吸收 → 格挡吸收 → 扣血或触发连击与反思 → 下一回合”。怪物意图沿用题型显示。敌方血条随正确题数变化，达到门槛显示“已破防”，剩余题继续答完。生命耗尽可结束本次挑战，未作答位置保留为未答，战报提示原因。再战给最低可玩的起始血量，避免无补给死循环。任何战术都不能替换学生答案、修改正确率、直接加掌握度或减少分母。

### A4　把判题、存档、报告分开　D3–D7

复用 `ProfileApiController` 的塔局路径。下表 `T` 表示 `/api/students/{studentNo}/tower-run`，`N` 表示 `T/{runId}/nodes/{nodeId}`。前端调用方只从 A 的 `tower/api.js` 进入，既有 API 包装可直接复用。

| 接口和性质 | 请求和返回约定 | 实现要点 |
|---|---|---|
| 拟增 `GET T/latest?course_id=1` | 有档返回 `runId,status,currentNodeId,nodes,edges,pendingRewards,graphVersion`，无档 `data=null` | 无写入。已完结局保留战报与未领取奖励，首页和图谱均可调用 |
| 扩展 `POST T/generate?course_id=1&force=false` | 可选 `focusKpId`、`actionId`，返回完整局 | 锁定学生与课程，重复点击只拿到同一局。保留已有活跃局唯一约束 |
| 扩展 `POST N/enter` 和 `GET N` | 进入时交 `actionId,approach,attemptId?`，`approach=study/rush/normal`。回 `evaluationId,packId,turnIndex,hp,block,tactics` 和当前题 | 关联题包与评价。一节点只能有一次进行中的尝试。进入刷新优先恢复。已通关返回战报，复习跳专项 |
| 复用 `GET N/question-pack?mode=elite` | 诊断、普通、精英、Boss 目标题量分别 3、5、6、8。只发题干、选项、类型、题号及必要字段 | 只选可自动判定的题。优先目标点，其次同能力相关题，标明实际知识点。至少 3 道，题包固定到本次结算。禁止把标准答案放进浏览器 |
| 拟增 `POST N/turns` | 交 `evaluationId,packId,turnIndex,questionId,studentAnswer,cardCode?,actionId`。回 `correct,damage,hp,block,nextIntent,finished` | `QuestionAnswerEvaluator` 判定，保存回合和效果。每个序号只能回答一次，此处不写掌握度。重复请求返回原结果 |
| 复用 `POST N/diagnose`、`POST N/complete` | 由服务端按评价取整份已保存答案。回 `cleared,correctCount,gradedCount,correctRate,answerResults,abilityRadar,aiReportStatus`，诊断另回 `eliteBypassed,nextNodeId` | 校验会话、局、节点、题包及评价一致。在事务内一次调用 `recordVerifiedAnswers`、写结算、更新解锁、发布事件。客户端的分数、正确与否、剩余血量不能作为权威数据 |
| 复用 `GET N/options`、`POST N/options/{optionId}/choose`、库存 use | 选择携带 `actionId`，回结算和库存。新战术选项包含 `tacticCode,level,effect` | 使用 `TowerGrowthServiceImpl` 的行锁和动作回放机制。待领奖励能在营地继续处理，不再入场答题 |
| 复用 `GET T/attempts/{evaluationId}/report` | 立即显示判题和能力变化，报告状态单列“生成中、已完成、暂不可用” | 离开页面停止轮询，超时可稍后查。领奖失败只重试领奖，报告失败只重查报告 |

**战斗里再次遇见错题**　题库充足时，精英与 Boss 各保留一个位置给最近出错知识点的同类新题。例如刚才错在切片结束位置，下一战把原列表换成字符串或负步长。出题前只标“曾失误的知识点”，答完给出两题的区别。独立答对点亮一枚复盘标记，答错则保留在错题本。这个标记只用于复盘，不改变课程分数。选题复用 `TowerQuestionPackServiceImpl` 的近期错误、去重和同能力候选逻辑。

**判定细节**　诊断三题全对才跳过绑定的同知识点精英，不跳 Boss，不生成第二份答题证据。非满分开放该精英，并显式给出“复习后再战”和“继续挑战”。普通、精英正确率至少 70%，Boss 至少 75%，均要求存活。以未四舍五入的分数判断，普通 4/5、精英 5/6、Boss 6/8 可过。题量不足目标值时明示实际分母。回合未完成时退出记暂停，主动放弃二次确认。若剩余 HP 为 0，再战初始 HP 恢复到上限的一半向上取整，不能领取失败奖励。

**存储**　沿用 `student_tower_run`、`student_tower_node.payload_json`、`student_tower_attempt`、`tower_action_log`、`tower_node_option` 和库存。拟新增 `t62_encounter`，键为 `evaluation_id`，保存学生、课程、局、节点、题包、路线选择、所用专项凭证、当前回合、HP、格挡、状态、版本和回合快照。每次作答锁对应行并检查 `turnIndex`。`attemptId` 只能兑换一次，由 A 的 `DrillReceiptReader` 按 `t62DrillV1` 约定读取结果，核对本人、课程、知识点、局、节点、实际正确题数和提交时间。仅接受本次开局后、开战前完成的同节点三题专项，至少答对两题。对凭证与发放记录加唯一约束，防止重复兑换。新局物品及战术限定在 `runId` 内，旧档无新字段时填空集合。新增规则只对新局生效，判题与重复结算修复同时覆盖旧局。活动中的旧题包在安全校验后恢复，无法还原则从该关重新开题，保留之前已结算记录。

**验收清单 A**

- [ ] A01　学生带课程登录进营地，无课先选课。旧画像与错题书签各到对应内容。教师登录仍到教师首页。
- [ ] A02　一个知识点可对应多间房。两个先修缺一个时 Boss 不能进入。无知识点、环、缺题、旧局、跨课程都可退出到有用页面。
- [ ] A03　3/3 仅跳对应精英。2/3 不跳。普通 3/5 失败、4/5 成功，Boss 5/8 失败、6/8 成功。诊断不重复记证据。
- [ ] A04　HP 11、伤害 12、无其他格挡，同一道题答错，不用盾归零，用盾剩 11。两次均记错误。重复发送同一回合不扣第二次。
- [ ] A05　在入场、第三题、刚通关、领奖、报告待生成五处分别刷新。返回同一阶段。重复提交和同时点两项奖励只结算一次。
- [ ] A06　拿到两种战术后能在后续战斗触发组合。用完补给再刷新不回滚，已通关节点重练不重发金币。新局不会把旧局战术带入。

测试扩展 `TowerRunAnswerValidationTest`、`TowerQuestionPackServiceImplTest`、`TowerGrowthChainIntegrationTest`。另补塔图真边、路由守卫、战斗状态机和报告异步失败测试。保留一条从旧局升级至新开局的录屏作为集成证据。

<a id="b"></a>

## B · 知识地图、课程任务、资源与专项练习

### B 的独立开工卡

- 拉取 `main` 后，从该分支新建 `feat/web-study`，先打开 `/course/1/knowledge-graph?kpId=102`。用本地一组接口样例对照 `study` 验证归一化。视频和三道练习题由自己准备，在自己的测试库验证采集和判题。
- 把 `DrillPanel.vue` 放在 `F/student/study/`，在 `KnowledgePointDetail.vue` 通过 `mode=drill` 展示。`TaskList.vue` 的学生分支用 `tab=mistakes` 挂载原有 `WrongBook.vue`。从手工输入的学习地址携带 `R7/N4`，不要求有真实塔局，正式发盾一律由塔局服务校验。
- 单独演示“图上选点 → 播放 → 三题专项 → 查到带上下文的结果 → 命中回塔路由”。自己检查 `t62StudyV1` 和 `t62DrillV1` 的输出，另测正式任务与错题。B 不负责护盾兑换、模型生成或首页渲染。

**交付目标**　任何知识点都能找到对应的学习入口，学生从战斗中途离开补课后可以回到原场景。实际作业、专项训练和视频进度各有可信的记录。A 和 C 通过同一套数据查询，不各自拼任务和资源。

**文件边界**　独占 `F/views/{CourseDetail,KnowledgeGraph,KnowledgePointDetail,TaskList,TaskDetail,TaskSubmit,QuizTake,CourseResourceList,CourseResourcePreview,LessonDetail,WrongBook}.vue` 的学生路径、`F/components/{KnowledgeContextPanel,AiTutorPanel}.vue` 和 `F/student/study/`。后端新增 `J/student/study/`。旧接口确需修补时由 B 改 `TaskController`、`TaskAssignmentController`、`TaskSubmissionController`、`QuestionController`、`BehaviorLogController`、`CourseResourceController` 和对应任务、资源服务。教师管理表格不动。不要改 A 的战斗组件或 C 的能力面板。

### B1　先把子项目一的数据接成可用导航　D1–D3

**子项目一的对接清单**　以下路径以本仓现有接口为联调起点。请一组确认实际服务地址、鉴权方式、边方向、课程 ID 对照、变更标记、可访问资源和测试课程。现有响应缺的字段单独列为补充请求，不假定对方已经提供。

| 数据与首选 GET 路径 | 需要一组提供的字段 | 本组用法和缺失处理 |
|---|---|---|
| `/api/knowledge-graph?courseCode=1` | `nodes[].knowledgePointId,name,chapter,importance,description`，`edges[].fromKnowledgePointId,toKnowledgePointId,relationType`，期望附 `graphVersion` | `prerequisite` 从先修指向后继，`hierarchy` 只分组，`related` 只扩展阅读。无版本时用排序后节点和边的摘要 |
| `/api/knowledge-points/{kpId}` 和 `/prerequisites` | 知识点归属课程、说明、前置列表。有课时或资源映射一并返回 | 详情缺内容显示名称与可用行动。前置接口缺失时遍历图，维护 visited 集合 |
| `/api/resources?courseCode=1&knowledgePointId=102` 和 `/api/courses/1/lessons` | 资源原 ID、标题、种类、章节、知识点 ID 集合、预览状态、课时号、有效期。补充 `segments[{kpId,startSec,endSec,title}]` 或文档页码 | 映射为 `{kind:upload或lesson,id,title,media,kpIds,segments}`。没有分段标签时只承诺资源级跳转，有有效回看区间时可定位该区间。无关联资源不硬配 |
| `/api/ability-map?courseCode=1` | `abilityPoints[].abilityPointId,name` 与 `mappings[].abilityPointId,knowledgePointId`，可选权重 | B 转换能力到知识点的多对多映射交 C。若一组只提供图，沿用本仓已发布映射，按稳定 ID 关联 |
| `/api/tasks?course_id=1` 的任务元数据 | `taskNo,courseCode,taskType,taskName,knowledgePoints,lessonNo,deadline,status,allowLate,maxAttempts,score` | 需要一组确认每项任务关联哪些知识点。当前 `knowledgePoints` 可能是 JSON 数组字符串。解析后去重，只留本课 ID。未标注任务仍可提交，暂不归因到某知识点 |

B 在 `CurriculumGateway` 内集中做字段转换。分开部署时用 Spring HTTP 客户端读取一组确认的接口，服务端保存凭据。合并部署时把同一版接口接到对应服务上，Web 实际请求可见，保留一组的接口集成测试记录。只在开发环境使用固定样例。接口失败时展示有时间戳的上次可用图，首次失败时提供重试和任务、资源入口。过期缓存不能决定权限。若外部 ID 和本地题库编号不同，维护按课程隔离的显式 ID 对照表，找不到映射时标为待关联，禁止按标题猜。

**知识图谱页面**

1. 继续用 `KnowledgeGraph.vue` 的 ECharts `graph`、缩放、拖动和 `ResizeObserver`。加“全课 / 当前章节 / 只看薄弱”切换，保留前置路径。数据量大时先展开当前章节和目标前后各一跳，另给全文搜索与可键盘操作的列表。
2. 合并本人 `/api/knowledge-mastery/student/{studentNo}?courseCode=1` 的 `masteryScore`。绿色对勾代表已掌握，蓝色半环代表学习中，橙色叹号代表薄弱，灰色空心代表未评估。每个点均提供文字标签和来源，颜色只作辅助。进入详情显示“什么还不会、哪些题体现、现在能做什么”。
3. 点某个知识点时，高亮直接先修和目标，抽屉依次展示“推荐资源、三题练习、相关委托、定位本局”。在局内有对应节点就定位，锁定时定位最近缺口，局外知识点可单独练或选为下一局目标。无数据的按钮给出实际原因或隐藏。AI 答疑沿用现有问答上下文，失败回退到知识点说明和已关联材料。
4. B 在自己的 Spring 配置类注册 `t62StudyV1`，用本模块测试断言节点、关系、本人掌握、任务、资源、专项摘要、行为和版本。拟增 `GET /api/student/study?courseCode=1` 为同一快照的 Web 入口，默认只返回当前学生可见数据。分开加载大型视频和附件，JSON 不携带资源文件本体。

### B2　把委托板里的任务做实　D2–D5

复用 `GET /api/students/{studentNo}/assigned-tasks?courseCode=1` 和 `GET /api/students/{studentNo}/submissions?courseCode=1` 对应服务，一次按任务编号合并。当前登录学生只能看本人的任务，`studentId` 查询值不能越过会话。对每项按 `attemptNumber`、提交时间、提交编号倒序取最新一次。任务发布状态、个人处理状态、是否允许提交分别计算。

| 判断顺序 | 状态与按钮 | 在首页如何计数 |
|---|---|---|
| 已撤销分配、草稿或不属本课程 | 不展示，旧深链提示已失效 | 不进分母 |
| 有效分配且最新提交被退回 | `returned`，可改时显示“按反馈修改”，保留退回意见 | 计待处理，保留以往成绩记录，不能当新零分 |
| 最新提交已批改 | `graded`，查看记录和已发布反馈。允许再交时提供次按钮 | 计已交和已批改，重交按一项统计 |
| 最新提交等待评阅 | `submitted`，查看我的提交 | 计已交，正式趋势不新增待批改点 |
| 视频或阅读任务已满足自动完成条件 | `completed`，回看资料 | 计已完成，不生成虚构成绩或手交记录 |
| 其余有效任务 | `pending`，按任务类型进入答题、上传、阅读或观看 | 计未完成。关闭、逾期另标，已关闭未做列“已错过”，不催交 |

- `canSubmit` 由服务端核对任务发布、本人分配、截止时间、是否允许迟交、提交次数和类型后给出。未配置有效上限时沿用后端默认 3 次。关闭后仍可查看已交记录。课程分值写“满分 20 分”，只有真实发放的经验值才能写 XP。
- `TaskDetail.vue` 补“开始 / 继续 / 查看记录”。测验走 `/quiz/take/:taskNo`，作业走 `/task/:courseCode/submit/:taskNo`，统一识别 `quiz`、课堂测验和在线测验。题目尽量一次取齐，复用 `quizAnswers.js` 的空答拦截与部分未答确认。学生答题数据剔除标准答案和未发布解析。文本、文件均沿用 `POST /api/tasks/{taskNo}/submit` 的 `multipart/form-data`，字段 `taskNo,content,file` 按需传。
- 提交加客户端唯一 `submissionKey`，超时先按键查回执。服务端校验同一学生、任务和内容摘要，重复提交回已生成结果。双击、网络重试和切页不得多耗次数。服务器确认后再清空草稿，按学生和任务隔离草稿，文件需重新选择时给提示。
- 现有提交接口明确拒绝 `video/reading` 手交。B 先核对课程是否已有自动完成规则。没有时建议视频按有效区间覆盖至少 90%，阅读按打开指定文档后主动点“完成阅读”并记录时间。将规则放入课程配置并展示给学生。资源与任务必须有明确绑定，按 `(studentNo,courseCode,taskNo)` 只完成一次，写独立完成记录。无绑定时显示“待关联学习材料”。
- `WrongBook.vue` 区分正式测验错题与塔内、专项错题。前者复用 `/api/students/{studentNo}/mistakes`，后者按 `learning_answer_evidence` 的实际来源读取。按题号、来源、作答事件去重，过滤当前课程。点击跳到知识点、讲解或同点变式题。正式考试未发布的解析继续隐藏。

### B3　让资源中心记住学生在哪儿遇到了困难　D3–D6

**播放器**　`CourseResourceList.vue` 增加知识点、资源类型、最近看过、继续学习筛选。`LessonDetail.vue` 和 `CourseResourcePreview.vue` 共用 `useStudyPlayback`。进入视频等 `loadedmetadata` 后再校验并设置 `currentTime`。高亮推荐区间，播到结尾提示“去练三题 / 继续观看”。同一 URL 切换资源时清理监听。PDF 和 PPT 优先已有预览，不支持时显示下载及关联练习。预览、访问事件、学习行为各自捕获异常。

**拟增 `POST /api/student/study/events/batch`**　B 保存带播放位置的明细，旧 `/api/learning-logs` 与 `/api/resources/{resourceId}/view-events` 保留兼容。推荐只读取新聚合，避免把旧心跳和结束时长再加一次。下面是一次有效播放产生的两个连续片段。

```json
{
  "courseCode":"1","kind":"upload","id":"701","sessionId":"play-7","recId":"rec-9",
  "events":[
    {"eventId":"p7-1","type":"play_span","fromSec":120,"toSec":135,"activeMs":15000,"rate":1,"at":"2026-12-18T10:00:15+08:00"},
    {"eventId":"p7-2","type":"play_span","fromSec":135,"toSec":150,"activeMs":15000,"rate":1,"at":"2026-12-18T10:00:30+08:00"}
  ]
}
```

1. 可见且实际播放时每 15 秒批量提交。在暂停、拖动开始、倍速改变、切后台、结束、离页时封闭旧区间。`seeked` 从新位置另起，不把拖过的部分算播放。后台与缓冲不累计。失败批次短时保存在按账号和课程隔离的本地队列，复网重发原 `eventId`，退出清理。
2. 服务端按 `(studentNo,eventId)` 去重，验证课程、资源和时间范围。媒体进度与 `activeMs × rate` 的差超 2 秒则拆分或舍弃异常跨度。`uniqueSec` 是区间并集，`activeMs` 才是实际观看时长。视频等长分成 30 秒窗口，末窗按实际长度算。一次连续播放覆盖窗口至少 80% 算一次通过，心跳拼接后计数。跨过回退点或新会话才可新增一次。`replays = max(0, passes - 1)`。
3. `[120,150)` 连续看三遍再拖到 270 秒，应得到 `passes=3,replays=2,uniqueSec=30`。若原速看完第一遍，再用二倍速看一遍，媒体覆盖仍为 30 秒，有效用时合计 45 秒。下载仅记下载。文档记有效打开、可见停留和再次访问，不虚构翻页或理解程度。
4. 有 `segments` 优先按最大时间交集绑定知识点。没有片段映射时，资源只绑定一个知识点才可把回看作为该点的弱提示。多知识点材料仅说明资源被重看。B 向三组提供本组行为字段和聚合口径供其视频分析使用，C 不重复统计对方返回的同一批事件。

### B4　三题专项和回塔凭证　D4–D7

1. 拟增 `POST /api/student/drills`，请求 `courseCode,kpId,runId?,nodeId?,recId?,actionId`，返回 `drillId,questions[],expiresAt`。复用本课程已允许练习的客观题，优先最近未做的同点变式。排除当前考试、未发布和本节点正在使用的题包。至少三道才开完整专项。少于三道改为普通自测或资源复习，明示无法获得本关护盾，仍能正常挑战。
2. 拟增 `POST /api/student/drills/{drillId}/submit`，提交 `actionId` 和 `answers[{questionId,studentAnswer}]`。服务端校验题单与身份，复用 `LearningEvidenceService.recordVerifiedAnswers`，来源 `study_drill`，用唯一评价号写掌握证据。返回 `attemptId,correctCount,total,wrongKpIds,masteryBefore,masteryAfter,finishedAt`。不创建 `task_submission`，不发游戏奖励。
3. B 在自己模块注册 `t62DrillV1`，返回 `attemptId,studentNo,courseCode,kpId,runId,nodeId,correctCount,total,finishedAt`，无本人记录返回空值。未绑定局的专项只作学习记录。绑定分岔的训练结束，按钮显示“带盾回到切片精英”或“回去重试”。带原局上下文和 `attemptId` 回塔，A 决定能否装备。关闭或刷新后可查询该节点最近的达标记录，是否兑换以塔局状态为准。
4. B 新表建议 `t62_study_event`、`t62_study_completion`、`t62_drill` 和正式提交幂等记录。事件按本人、课程、资源、时间建索引，专项按学生与操作 ID 唯一。学习快照返回证据版本，不暴露文件内容、标准答案或其他学生明细。

**验收清单 B**

- [ ] B01　真实课程图含三种状态及未评估点，文本和图标可区分。图上点任一目标有前置、可用行动或缺失原因，锁定点也可补课。
- [ ] B02　同一任务先交、退回、再交、批改，B 的快照计数与委托板同步，合并后再与首页对照。逾期允许与禁止、次数用尽、测验空卷、附件错误、未分配、撤销分配均有独立提示。
- [ ] B03　上传视频和课时视频各测一次定位与重看。跳播、倍速、后台、重复事件、日志失败和预览不可用都有证据。阅读和视频完成不走手交接口。
- [ ] B04　专项 2/3 的返回地址带 R7/N4 和实际回执号，1/3 返回未达标状态。B 自测他人查不到该回执、节点号准确、重复提交只写一份记录。跨关与重复兑换由 A 用样例自测。正式成绩和提交次数不变。
- [ ] B05　课程图或视频服务不可用时仍可查作业。错题本能从测验和塔战分别回到知识点，离开补课页面能回到原处。

回归 `TaskSubmissionAtomicityTest`、`TaskSubmissionEmptyQuizTest`、`TaskSubmissionControllerAttachmentTest` 和 `CourseResourceControllerTest`。另补任务状态合并、分段合并与回退、专项幂等测试。B 在自己的库准备一门至少三个相关知识点的课程、一段超过 150 秒的可播放教学视频、一份文档、三份已分配任务及够用的练习题，记录实际 ID。题库先跑可用性检查，不能依赖仓库未跟踪的视频目录。

<a id="c"></a>

## C · 学习驾驶舱、能力雷达与个性化推荐

### C 的独立开工卡

- 拉取 `main` 后，从该分支新建 `feat/web-guide`，学生登录后直接输入 `/data-center?courseId=1`。在自己的测试中提供 `study`、`assessment`、`latestRun`，只启动当前分支，仍能跑完整个推荐计算与页面操作。
- 自己生成两个学生和一个冷启动样例。将 503 从未交改为已交，验证 57.5 → 47.5。再改掌握度、知识点成绩和回看窗口，验证目标与理由。C 自己验证跳转的资源 ID、时间、局和节点，不等播放器实现。
- 单独演示“首页 → 证据 → 建议 → 目标地址 → 数据更新 → 雷达和推荐变化”。真实模型和三组接口各自独立联调。外组接口不可用时仍可做完本模块的规则、模型校验、界面和异常测试。

**交付目标**　学生打开首页就能读懂学习情况和接下来的选择。老师能看到每条建议用了哪些成绩、任务和学习行为，看到学生采取行动后，系统如何更新判断。

**文件边界**　独占 `F/views/{DataCenter,StudentProfile}.vue`、`F/components/StudentAbilityMapPanel.vue`、新增 `F/student/guide/`。`Dashboard.vue` 继续服务原有角色。后端新增 `J/student/guide/`，由 C 负责 `J/agentic/AgenticClient.java` 的新能力分支和向导测试。读现有 `profile/service/impl/RecommendationServiceImpl.java`、`AbilityRadarServiceImpl.java` 和画像服务。新建 `GuideRecommendationService`，保留教师端依赖的旧推荐返回结构。现有战报已经引用雷达。C 在面板内部处理点击和跳转，不新增必填参数。

### C1　把数据中心升为学生首页　D1–D3

**首屏布局**　上方显示当前课程、切课和“继续第几关”。左侧用一行展示三项学习指标，下面放成绩折线和最近一次失分点。右侧只放一条首选建议、一个备选和最近到期委托。次屏是能力雷达与可展开的成绩反馈。无活跃局时显示“开始本次远征”，已有局的按钮定位到 `latestRun.currentNodeId`。手机顺序为下一步、临期委托、三项指标、曲线、能力。

| 指标 | 口径 | 点击后的行为 |
|---|---|---|
| 课程掌握进度 | 已掌握的不同知识点数 ÷ 全部有效知识点数。另列“有作答证据 X/Y”。分母为空显示“课程尚未配置知识点” | 打开 B 的全图并选中相应状态。塔层进度另以“本局主线 2/5”显示 |
| 成绩趋势 | 每项正式任务最近一个仍有效的已发布结果，按批改时间升序，默认最近 7 项。点值为 `100 × score / maxScore` | 展开原始分、满分、评语、时间和知识点。待评不填 0，满分缺失不算百分比，单点不画虚假趋势 |
| 任务完成 | 分母为有效分配的去重任务总数。`submitted + graded + completed` 计已交或完成。另列待批改、退回、逾期未交 | 跳 `/task/1?state=...`，总数应与 B 一致。最近到期只取 `canSubmit=true` 的未交或被退回任务 |
| 当前能力 | 使用课程能力与本次战后变化。游戏攻击、防御、精力放入独立角色区 | 点能力打开相关知识点，再进入最弱的可练点。标出变化来自哪一次练习或战斗 |

首页用 `Promise.allSettled` 分开取最近局、首页摘要和雷达。C 的 `GuideStudyReader` 独立解析 `t62StudyV1` 返回的 JSON，测试时读取本地样例。单项失败只影响所在区块。减少学生首屏非必要排行榜请求。点击旧 `/profile` 仍能看称号、成就和成长记录，复用原组件内容，去掉并行生成旧推荐的请求。

### C2　获取子项目三的正式成绩和反馈　D1–D4

可用下表和评估专家组确认所需数据。以下两个 `/api/v1/...` 路径是**建议协议**，对方已有路径时改 `AssessmentGateway`，页面和推荐引擎继续使用同一内部字段。确认分数单位、发布范围、撤回与重批规则、访问凭证、学生编号对照、测试账号及分页方式。

| 接口与数据 | 最小字段需求 | 使用与异常处理 |
|---|---|---|
| 拟议 `GET /api/v1/students/{studentNo}/results?courseCode=1&cursor=...` | `courseCode,gradeVersion,results[],nextCursor`。逐条给 `taskNo,submissionId,attemptNo,status,score,maxScore,gradedAt,published,feedback,revision` | 首页趋势和反馈。遍历分页，按本人本课、已发布和版本去重。撤回即失效，待批改的新提交单列。若对方直接给有效版本就用其有效标记 |
| 拟议 `GET /api/v1/students/{studentNo}/knowledge-scores?courseCode=1` | `kpId,scorePct,sampleCount,wrongCount,updatedAt`，若有则给 `taskNo,submissionId,weakTags,feedback` | 推荐中的知识点得分率。优先用同一成绩版本的知识点统计。不能将一次多知识点作业的总分复制到所有节点 |
| 可复用的本仓接口 | `/api/student/{studentNo}/course/{courseCode}`、`/api/students/{studentNo}/submissions?courseCode=1`、`/api/students/{studentNo}/scores` | 前两项用作本课统计和本人提交的兼容来源，最后一项先确认课程范围。明确标注来源。取不到知识点维度时，只允许单知识点正式任务作近似值，展示依据有限 |

无权请求不能转用管理员接口。外组离线时优先显示最后成功时间和来源，缺项显示“暂未获取”，可用现有课程证据继续给本地建议。若对方已有独立的学生反馈页面，协商复用其接口或受控跳转，再从该页回到本课程。B 提供点击记录与任务状态，C 展示发布后的得分和评语。两组意见不一致时分别以提交记录和真实批改版本为准，页面提示成绩同步中。

### C3　用可复算的规则筛选薄弱点　D3–D5

建议分成 `EvidenceAssembler` 汇总证据、`CandidateRanker` 排序、`ActionResolver` 找可执行行动、`GuideModelClient` 分析原因、`GuideRecommendationService` 串联和保存。先让规则路径全程可用，再接在线模型。以下权重只用于本轮初始调试，写入 `ruleVersion=g1`，后续调参保留对照数据。

| 特征 | 归一化方法 | 初始权重 |
|---|---|---|
| G　近期成绩缺口 | 最近 30 天内有效知识点得分率为 `p`，`G = 1 - p/100`。无样本为缺失。多份逐题数据按实际得分合计除以满分合计 | 0.40 |
| M　当前掌握缺口 | `M = 1 - mastery/100`。取同一知识点已验证的掌握度。没有记录为缺失，有记录的 0 分保留 | 0.30 |
| T　任务积压 | 本知识点未交或被退回且仍可提交的任务数，除以该点可处理或已完成的有效分配数。每个任务只计一次。已关闭未做不进该特征分母 | 0.20 |
| R　资源重复学习 | 最近 7 天同一个已准确归因的 30 秒窗口取最大 `min(replays/2,1)`。文档可取独立有效重访次数除以 3，封顶 1。二者取较大值。已采集无重看为 0，采集服务缺失则留空 | 0.10 |

只对可用项计算 `priority = 100 × Σ(权重 × 特征) / Σ可用权重`。保留一位小数。这个数只表示推荐处理次序，不显示成考试分、掌握度或薄弱概率。

- **样例复算**。切片得分率 40%、掌握度 55、两项关联任务一项待交、重看两次。`100 × (0.40×0.60 + 0.30×0.45 + 0.20×0.50 + 0.10×1) = 57.5`。任务 503 提交后，其余不变，优先值降至 47.5。回看本身不会降低掌握度。
- **分流**。仅当 G 或 M 有证据，且得分率低于 60% 或掌握度低于 60 时，进入补弱候选。已有证据但未掌握的点归入巩固。已掌握且无近期低分时推荐后继。只有任务缺口时显示待办，只有行为时只给“继续观看 / 诊断一下”。无数据的首次登录从已具备先修条件的入门点开始。
- **先修处理**。在可学习的补弱点中按优先值降序取前三个。若目标的直接先修仍薄弱，先推最近的薄弱先修并说明与目标的关系。缺证据的前置给可选短诊断。遍历时记录已访问 ID，碰到环则停止回溯并保留可操作的目标。不改变 A 已开局的锁定状态。并列时优先可操作、临近截止、ID 升序。没有补弱点时优先可学的新点，再给巩固或综合挑战。
- **行动顺序**。已知失分且有同点回看片段时首选片段加专项。没有视频时优先关联文档或同点练习。没有练习时可看资料或处理真实任务。已下架、过期、无权限、无题、未绑定目标不作为可点击行动。课程完全空时提示选择其他课程或稍后刷新。
- **防重复**。同一建议按学生、课程、目标和证据版本复用。跳过后本次换第二候选，24 小时内无新证据不重复推原行动。刚完成专项时，优先显示“回到原关”或错因复习。近 7 天若该点已有新练习，且两次练习均达到 2/3，旧低分仍保留在正式趋势，停止反复推同一段视频，优先提示迁移题。只有新证据达标才更新图上的掌握标识。

### C4　让模型给出具体的学习判断　D5–D7

1. **只提交必要证据**。给模型匿名目标、候选知识点与前置、知识点分数与样本数、近期答题错因、未交任务计数、可用片段、资源与练习的候选编号。不要发姓名、学号、附件、完整答卷、登录凭据或任意网页内容。上传材料内的文字只作为学习材料处理。
2. **单独定义能力**。沿用 `AgenticClient.invoke`，新增 `student-guide` 的结构化输入、提示词和解析。按实际选用的 DeepSeek 或 Dify 模式配置一个真实通路，开发环境可走 mock。不要覆盖旧 `recommend` 的教师调用。大意为“找出最可能的理解困难，引用一到两条证据，区分观察和推测，在给定行动里选首选和备选，说明下一步如何检验改善”。
3. **限定模型可做的决定**。模型可在规则筛出的前三个候选里选择更合适的学习顺序，例如先修漏学或概念会做但迁移出错。返回 `kpId,hypothesis,evidenceIds,actionIds,reason,check`。用 Jackson 校验结构、长度、ID 白名单和前置。时间、名称、分数由服务器用真实字段填入。时间戳越界、虚构资源、无证据归因或不合法 JSON 一律回到规则结果。
4. **不阻塞首屏**。先返回规则推荐，再异步补模型分析。建议每个证据版本最多一次生成，超时预算 6 秒，失败可手动重试。用 `evidenceVersion + gradeVersion + ruleVersion + feedbackVersion` 校验结果时效，旧请求后到也不覆盖新课程或更新后的建议。`mock`、服务不可用和规则兜底均不能标成“AI 已分析”。
5. **行动后重算**。点击资源只记打开。视频有效播放、专项判题、成绩发布、任务状态变化才构成新证据。展示“新答了三题，正确两题，切片掌握度从实际前值变为实际后值”。前后相同也如实显示。重复提交同一评价不生成重复进步。战斗与专项对同一题的掌握贡献沿用现有 `MasteryScoreCalculator`，同一题第三次起不再加分。

**拟增接口**　由 C 独占 `/api/student/guide`。首页只读查询不生成新塔。外组返回的可见结果和内部推荐用同一身份范围。

| 路径 | 输入 | 输出与调用时机 |
|---|---|---|
| `GET /api/student/guide/home?courseCode=1` | 当前会话和课程 | `progress,trend,taskCounts,urgentTasks,focus,sourceStatus,asOf,version`。C 营地加载和 A 战报返回后均可取 |
| `GET /api/student/guide/grades?courseCode=1&taskNo=502` | `taskNo` 可省 | 仅本人已发布成绩、反馈与知识点摘要。B 的“看评语”只导航来此页 |
| `POST /api/student/guide/refresh` | `courseCode,version,actionId` | 已有同版本结果则直接返回，否则返回 `pending` 和 `recId`。`GET /api/student/guide/recommendations/{recId}` 查生成结果，超时展示规则建议 |
| `POST /api/student/guide/recommendations/{recId}/feedback` | `actionId,event,stepId?`，事件限 `open/skip/helpful/unhelpful` | 记录反馈，不以点击宣告完成。由提交、专项或观看记录关联 `recId` 验证实际行动 |

以下是服务端验证后 `focus` 的样例。C 的首页先取 A 的 `latest`，有匹配的已开放节点才补入 `runId,nodeId`。跨页只传行动编号和上下文，B 从后端按本人权限重取资源，A 根据服务端状态判断能否开战。

```json
{
  "recId":"rec-9","kpId":"102","source":"rule","priority":57.5,
  "reason":"切片测验得分率为 40%，右边界例子又看了两次。先对照下标，再练三题。",
  "evidenceIds":["grade:82","task:503","video:701:120"],
  "steps":[
    {"stepId":"s1","type":"resource","kind":"upload","id":"701","startSec":120,"endSec":150},
    {"stepId":"s2","type":"drill","kpId":"102"},
    {"stepId":"s3","type":"map","kpId":"102"}
  ],
  "alternative":{"type":"task","taskNo":"503"},
  "check":"换一组列表，判断终止下标是否包含在结果中。"
}
```

拟增 `t62_recommendation` 保存 `recId`、本人、课程、版本、目标、脱敏证据引用、行动、来源、生成时间和状态。`t62_recommendation_feedback` 按 `recId + actionId` 唯一。保留旧建议和反馈，版本过期的建议标为已替换。页面区分 `rule` 规则建议、`llm` 已验证模型建议、`fallback` 模型失败后的规则建议。密钥只放服务端环境变量，日志仅保留脱敏版本、来源、耗时与失败类别。

### C5　用能力雷达说明为什么要练这一关　D4–D7

1. 沿用 `StudentAbilityMapPanel` 的 `studentNo,courseCode,runId,nodeId` 和现有调用位置。读取 `/api/ability-map` 的映射、`/api/students/{studentNo}/ability-radar`、当前掌握度和可用的 `true-competency`。课程模式显示当前值，节点模式用对应评价前后快照，不能拿当前累计分与上一次无关战斗相减。名称采用“课程能力、支撑知识点、核心能力”，移除内部调试叫法。
2. 优先用后端同一映射版本的有效雷达维度。某维度没有投影时，按已关联且有证据的知识点加权平均。权重优先取有效映射权重，其次取知识点重要度，缺省 1。显示证据覆盖数。另设一个三点用例，某能力关联 90、55、未知三个点，前两点等权时显示 72.5，覆盖 2/3。无证据维度展示未评估，少于三个有效维度改用横条列表。
3. 使用已有 ECharts 实例，监听容器尺寸变化，离开时销毁图表。提供与雷达同步的可点击维度列表。选中“序列操作”展示索引、切片、对应掌握度、最近证据和“去练切片”。组件内部直接导航到既有知识点路由。独立测试以传入 `runId,nodeId` 模拟战报，无需修改 `FloorView.vue`。

**验收清单 C**

- [ ] C01　从 `/data-center?courseId=1` 直接进入，样例算出 1/3、2/3、80% → 40%。显示一条可操作建议。新账号无假分，切课后上一门课的慢响应不会覆盖当前内容。
- [ ] C02　首个样例算得 57.5，任务提交后 47.5。同一段重看三次但测验 95%、掌握 90 的同学不会仅因重看被标为薄弱。
- [ ] C03　同人学习前后与同课两名学生各做一次对比。分别去掉成绩、任务、行为，记录优先值和理由变化。正式成绩待评、重批、撤回、满分不同都覆盖。
- [ ] C04　分别演示真实模型成功、超时、返回不存在的资源、返回其他课程编号和格式错误。失败都能继续学习。开发 mock 和规则结果有真实来源标签。
- [ ] C05　点击雷达维度能定位关联知识点。只领金币、回血或更换战术时课程能力不变。证据不足不生成虚假的满分图或零分图。
- [ ] C06　无其他新分支时，独立后端和组件测试均通过。自己验证推荐目标路由和查询参数，无需等资源或塔图页面实现。

扩展 `RecommendationServiceImplTest` 的旧功能回归，新增 `GuideRecommendationServiceTest`、`AssessmentGatewayTest`、`GuideEvidenceTest` 以及首页组件测试。保留模型输入证据 ID、候选行动、最终来源、模型输出校验结果和行动前后对比，删除个人信息与凭据。

<a id="fixtures"></a>

### 三份分支各自遵守的边界

| 项目 | A | B | C |
|---|---|---|---|
| Git 分支 | `feat/web-tower` | `feat/web-study` | `feat/web-guide` |
| 前端新增目录 | `F/student/tower/` | `F/student/study/` | `F/student/guide/` |
| Java 新增包 | `J/student/tower/` | `J/student/study/` | `J/student/guide/` |
| 数据库迁移与测试前缀 | `migration-t62-a.sql`、`tower_*` | `migration-t62-b.sql`、`study_*` | `migration-t62-c.sql`、`guide_*` |
| API 文档来源稿 | `docs/03-产品方案/T62-A-塔局接口.md` | `docs/03-产品方案/T62-B-课程与行为接口.md` | `docs/03-产品方案/T62-C-成绩与推荐接口.md` |
| 只依赖当前仓库的入口 | 现有 TowerMap、FloorView | 现有 KnowledgeGraph、TaskList、KnowledgePointDetail | 现有 DataCenter、StudentAbilityMapPanel |

- **避免互相改代码**。三人各自维护目录内的 `api.js`、测试、页面和开发样例。只导入基线已有的 `F/api/index.js` 默认 Axios 实例、现有工具及自己分支的文件。仅 A 可改总路由和 `MainLayout.vue`。B 在原知识点详情内放专项练习，在原任务列表里放错题标签页。C 在原数据中心内完成首页和成绩反馈。B、C 在自己的页面提供必要跳转按钮，单独开发时直接输入现有地址即可测试。
- **避免后端编译依赖**。三人直接用仓库已有的 `common/Auth`、`common/Result`、`LearningEvidenceService`、Jackson 等。各自维护私有数据类型，无需互相导入新增的 Java 类。只读数据交换使用下面两条固定约定。开发时每个人用自己的测试替身，合并后由 Spring 找到真实数据源。替身仅在测试或显式本地演示配置下启用，不能出现在交付配置中。
- **避免环境冲突**。每人各用数据库或独立 schema，迁移脚本放 `R/`，只依赖原有表及本人的新表，不跨模块建外键。各自独立的测试 SQL 放在对应测试包。`schema-kingbase.sql`、`pom.xml`、`package*.json`、`application*.yml`、`F/main.js`、`F/api/index.js` 不安排共同编辑。新参数直接在各自配置类中读取环境变量，仓库不提交密钥。若需改公共文件，按唯一归属人处理，不让另一条线为此暂停。

### 可直接照抄的输入输出约定

前端只用已有路由的 `name + params + query`，链接由调用者自己生成。各自测试用 `router.resolve()` 核对真实地址和参数。检查由谁打开哪一屏时，以下表为准。

| 页面 | 既有路由名和必传参数 | 示例地址与动作 |
|---|---|---|
| 营地、成绩、能力 | `DataCenter`，`tab=home/grades/ability/progress` | `/data-center?courseId=1&tab=grades&taskNo=502` |
| 本局地图 | `TowerMap`，`courseId` | `/tower-map?courseId=1&kpId=102&runId=R7&nodeId=N4&attemptId=D9&from=graph` |
| 知识地图 | `KnowledgeGraph`，`params.code` | `/course/1/knowledge-graph?kpId=102` |
| 专项练习 | `KnowledgePointDetail`，`params.knowledgePointId` | `/knowledge-point/102?courseId=1&mode=drill&runId=R7&nodeId=N4` |
| 任务与错题 | `TaskList`，`params.courseCode`，详情 `TaskDetail`，`params.taskNo` | `/task/1?tab=mistakes`、`/task/detail/503?courseId=1` |
| 资源与课时 | `CourseResources`、`CourseResourcePreview`、`LessonDetail` | `/course/1/resources?kpId=102`、`/course-resource/701/preview?courseId=1&startSec=120&endSec=150`、`/lesson/8?courseId=1` |

**单体内只读数据**　把现有 Spring Boot 作为同一个应用，避免本机再绕一遍 HTTP。约定两个名字固定的 Spring Bean，类型都是 JDK 的 `BiFunction<String,String,JsonNode>`。提供者在自己模块注册，使用方在自己模块按名字注入 `@Qualifier("对应名称") ObjectProvider<BiFunction<String,String,JsonNode>>`，用 `getIfAvailable()` 获取后调用 `apply`。这个方式不需要先提交公共接口包。在应用合并前，每人都能在测试中直接返回下方 JSON。注册与消费的自动化测试都固定相同的名称、入参顺序和字段。

| 约定 | 生产实现 | 消费方独立开发和缺失处理 |
|---|---|---|
| `t62StudyV1.apply(studentNo,courseCode)` 返回 `study` | B 在自己的服务返回仅本人的快照，不含外层 `Result` | A 使用图和掌握状态，C 使用全量快照。A、C 各自用自己的样例测试。正式环境缺失时 A 读旧课程关系与掌握度，C 只展示已获取的成绩和已有画像，缺项标出不可用 |
| `t62DrillV1.apply(studentNo,attemptId)` 返回 `receipt` 或空值 | B 按真实专项记录验证归属，返回客观结果 | A 用 D9 样例核验。正式环境查不到记录时允许普通挑战，不发护盾。B 的职责到真实记录可查询为止 |
| `GET /api/students/{studentNo}/tower-run/latest?course_id=1` | A 的只读 Web 接口，`data` 为 `latestRun` 或 `null` | B 和 C 用自有 Axios 模拟响应验证。正式环境失败时仍允许学、练、交作业，不能用旧的自动开局接口替代 |
| 推荐行动 `focus.steps[]` | C 自己查证据，生成 `resource/drill/map/task/graph` 等目标 | C 自己解析并生成现有网址。A、B 只读取页面查询参数，不需要导入 C 新写的组件或调用推荐模型 |

**分别验证**　A 能证明“输入有效训练记录，就发一次护盾”，B 能证明“做完训练，就产出这份记录”，C 能证明“输入学习证据，就生成正确入口和理由”。在各自分支内，这三条都可以独立做完。最终联调才用同一个真实账号核对全程。

| 共用项 | 约定 |
|---|---|
| 学生与课程 | 会话中的学生决定身份，所有新接口验证本人、课程可访问性及对象归属。ID 全程字符串，保留前导零。业务字段统一 `courseCode`、`kpId`。URL 沿用 `courseId`，等于 `courseCode`。旧 `course_id`、`knowledgePointId` 在边界转换，禁止按课程名或显示序号关联 |
| 单位和状态 | 掌握度与得分率为 0–100，战斗 `correctRate` 为 0–1。时间戳为带偏移量的 ISO 8601，播放位置为秒。`null` 代表无证据，0 是真实零分。统一 `unknown` 未评估、`weak` 薄弱点（低于 60）、`learning` 学习中（60 至不足 85）、`mastered` 已掌握（85 及以上）。阈值沿用能力面板口径 |
| 通关状态 | `locked / available / failed / cleared / disabled` 只表示房间准入和进度。薄弱且通关、已掌握且锁定都合法。正式成绩归子项目三，任务提交归 B，题目证据沿用 `LearningEvidenceService`，游戏奖励归 A。视频行为、AI、金币都不能直接写成绩或掌握度 |
| 跨页返回 | 共用 `courseId, kpId, runId, nodeId, recId, from`。`from` 只允许 `home/map/graph/tasks/resources/report/mistakes`。视频另带 `startSec,endSec`，专项完成回传 `attemptId`。用路由名构建地址，刷新可恢复，外来 URL 不作返回地址。返回同课程、同一局、同一节点，过期则回该课营地说明原因 |
| 访问规则 | 本文 `/api/...` 省略现有 `/practical-training` 前缀。校验 HTTP 和业务 `code`，成功为 `{code:200,msg:"success",data:…}`。拟增接口约定 400 参数、401 登录、403 无权、404 已撤下、409 版本或操作冲突、503 上游不可用。兼容旧 `Result.fail` 的业务 500。写操作超时复用同一个操作 ID，同键异内容报冲突 |
| 更新时机 | 提交、专项结算、战斗结束和有效播放批次入库后，相关页面重取最新数据。B 的 `evidenceVersion` 覆盖图版本、已分配任务与提交、掌握度、专项及行为变化，C 再并入成绩版本与反馈。切课或换账号丢弃旧请求结果，页面重新进入也要取新数据 |

### 固定样例与预期结果

**共同样例**　编号 7701 是虚构学生。下方是进入页面时的三份独立输入和练习后的专项回执。每人可直接复制到自己的测试目录。`study` 和 `receipt` 表示已解包的只读结果，`latestRun` 和 `assessment` 对应各自的数据部分。`receipt` 在专项完成后才可用，不能提前记入初始快照。开局用 12:00，模拟取得 D9 时把时钟调到 12:06 之后。`latestRun` 只示范当前节点，完整建图另用“两个独立前置同时指向 Boss”的分叉样例。

```json
{
  "study": {
    "courseCode": "1",
    "graphVersion": "g7",
    "evidenceVersion": "e12",
    "nodes": [
      {"kpId":"101","name":"索引","mastery":90,"importance":3,"canDrill":true},
      {"kpId":"102","name":"列表切片","mastery":55,"importance":3,"canDrill":true},
      {"kpId":"103","name":"列表推导式","mastery":null,"importance":2,"canDrill":true}
    ],
    "edges": [{"from":"101","to":"102","type":"prerequisite"},{"from":"102","to":"103","type":"prerequisite"}],
    "abilities": [{"abilityId":"A1","name":"序列操作","kpIds":["101","102"]}],
    "resources": [
      {"kind":"upload","id":"701","title":"切片右边界","media":"video","kpIds":["102"],"startSec":120,"endSec":150,"segments":[{"kpId":"102","startSec":120,"endSec":150,"title":"切片右边界"}],"canOpen":true}
    ],
    "tasks": [
      {"taskNo":"501","kpIds":["101"],"state":"graded","canSubmit":false,"taskType":"quiz","taskName":"索引练习","status":"published"},
      {"taskNo":"502","kpIds":["102"],"state":"graded","canSubmit":false,"taskType":"quiz","taskName":"切片测验","status":"published"},
      {"taskNo":"503","kpIds":["102"],"state":"pending","canSubmit":true,"deadline":"2026-12-19T20:00:00+08:00","taskType":"quiz","taskName":"切片变式","status":"published"}
    ],
    "behavior": [{"kpId":"102","kind":"upload","id":"701","startSec":120,"endSec":150,"passes":3,"replays":2,"uniqueSec":30}],
    "recentDrills": []
  },
  "latestRun": {
    "runId": "R7",
    "courseCode": "1",
    "status": "active",
    "currentNodeId": "N4",
    "nodes": [{"nodeId":"N4","kpId":"102","roomType":"elite","status":"available","requires":[],"optional":false,"kpName":"列表切片"}],
    "graphVersion": "g7",
    "edges": [],
    "pendingRewards": []
  },
  "assessment": {
    "courseCode": "1",
    "gradeVersion": "v9",
    "results": [
      {"submissionId":"81","taskNo":"501","score":16,"maxScore":20,"gradedAt":"2026-12-15T16:00:00+08:00","status":"graded","published":true,"attemptNo":1,"revision":1},
      {"submissionId":"82","taskNo":"502","score":8,"maxScore":20,"gradedAt":"2026-12-17T16:00:00+08:00","status":"graded","published":true,"attemptNo":1,"revision":1}
    ],
    "kpScores": [{"kpId":"101","scorePct":80,"sampleCount":5},{"kpId":"102","scorePct":40,"sampleCount":5}]
  },
  "receipt": {
    "attemptId": "D9",
    "studentNo": "7701",
    "courseCode": "1",
    "kpId": "102",
    "runId": "R7",
    "nodeId": "N4",
    "correctCount": 2,
    "total": 3,
    "finishedAt": "2026-12-18T12:06:00+08:00"
  }
}
```

**样例验收**　初始时钟为 2026 年 12 月 18 日 12 时（东八区）。首页掌握 1/3，已交 2/3，待交 1，趋势为 80% → 40%。点击首选建议跳到资源 701 的第 120 秒，专项结果带回 R7/N4。另备第二账号，令 102 掌握度 90、得分率 95%、任务 503 已交且没有回看，首选应转到 103 的首次诊断。第二名学生的局设为未开启，正式成绩 502 同步改为 19/20。第三账号空记录应建议入门诊断。不得在生产页面写死这三个学生或编号。

### 旧系统冲突和修复顺序

**核查范围**　按截图和仓库 `docs/03-产品方案/` 的三份 T6 原件逐项对照。先在 `c90a0d7` 上跑基线。Web 12 个测试文件共 219 项通过，生产构建成功，有资源及入口体积两类警告。后端 `mvn test` 共 404 项，399 通过，5 项 `DifyWorkflowLiveTest` 跳过。浏览器用了当前生产构建和模拟接口，尚未接入真实课程库、其他两组服务或在线模型。旧归档中已标为修复的条目只列回归，不直接当作现存缺陷。

| 优先级与归属 | 本次核查的证据 | 本轮处理和完成判断 |
|---|---|---|
| 必修 A01 | 浏览器打开 `/dashboard`、`/profile`、`/wrong-book` 分别带 `room=start/rest/shop` 落到同一张塔图。`TowerMap.vue` 未读取 `room` | 拆开首页、画像、错题入口，兼容各旧链接。登录、选课、刷新、回退逐一验证 |
| 必修 A02 | `TowerMap.vue` 的 `routeEdges` 按屏幕横向距离连线。`TowerRunServiceImpl.planNodes` 实际走模板，按掌握度与重要度截取最多 8 点。`aiPlannedNodes` 没在这条路径调用 | 全图与本局共用知识点 ID。服务端提供真实可走边，旧局按解锁关系恢复。取消靠近就连线的逻辑 |
| 必修 A03 | `normalizeStatus` 把掌握与通关混在一起。模拟空掌握记录时显示 0%。诊断绑定方法可返回 Boss，`updateCurrentNode` 会把未做的辅助房也纳入候选 | 拆分两个状态。加入“全对只跳匹配精英”“打完 Boss 尚有商店”“旧关复习不改存档”回归 |
| 必修 A04 | `BattleRoom.vue` 可能在敌方 HP 清零时提前结束，后端 `answersForQuestionPack` 补齐未答题。`questionDto` 下发 `answer`。`FloorView.vue` 将提交、领奖加载、报告轮询放在同一错误链 | 服务端判题，完整题包结算，战报与奖励分开重试。刷新、断网、双击不多给奖励 |
| 必修 B01 | `TaskList.vue` 读取 `studentStatus`，`TaskController` 学生路径已按分配过滤，但返回的 `LearningTask` 没有这项。模拟任务列表页只请求 `/api/tasks`，20 分显示为 20 XP | 复用学生分配逻辑，合并本人最新提交，拆开课程分值和游戏奖励。列表、成绩和首页使用同一份状态 |
| 必修 B02 | `KnowledgeGraph.vue` 画课程关系，点击进入详情，缺个人状态和行动。`CourseResourceList.vue` 合并两类资源，课时的 `lesson-…` 是前端合成键 | 图上点开即可学、练、找关卡。课时和上传资源用类型加原始 ID 区分 |
| 必修 B03 | `LessonDetail.vue` 上报定时进度和暂停时长，缺播放起止位置。`CourseResourcePreview.vue` 只发 start/end，记录失败可能连带显示预览失败。仓库 `resource/` 只跟踪占位和课程封面 | 两页共用分段采集。准备实际可播放素材，日志失败不挡观看。验证完全相同片段重看三遍的结果 |
| 必修 C01 | `DataCenter.vue` 已有统计和雷达，缺首页趋势与行动。`StatsController` 的 `/students/{studentNo}/scores` 是个人统计别名。`/submissions/{id}/grade` 受教师权限保护 | 使用本课程正式结果明细，接子项目三的学生数据。学生不调用教师批改详情 |
| 必修 C02 | `RecommendationServiceImpl` 主要根据能力分选类型、用能力点 ID 作目标，先删旧记录再生成。`AgenticClient` 旧 recommend 提示词要短文本，调用方又期待结构化理由 | 新增学生向导流程，按知识点和真实资源生成行动，保留历史反馈，验证模型返回结构。教师旧调用保留 |

### 构建与回归

**统一回归命令**　在仓库根目录的 PowerShell 执行。前端开发端口 3000，后端 8081。默认数据库初始化为 `never`，先配置隔离库和对应脚本。下述 mock 只供自动化回归，真实联调另开终端恢复测试所需模型配置。

```powershell
Push-Location frontend
npm ci
npm test
npm run build
Pop-Location
Push-Location backend
$env:AGENTIC_MODE = 'mock'
mvn -B -ntp test
Pop-Location
```

D8 各自独立验收。D9 合并后交叉复验。A 验 B 的任务与资源，B 验 C 的数据和推荐，C 验 A 的真实路线与奖励。每条记录保留前提、账号代号、动作、期望、实际、证据和修复提交号。涉及他组的接口分别标“样例通过”“本仓兼容接口通过”“对方真实接口通过”。

<a id="acceptance"></a>

### 合并后的六项联合验收与交付

**合并方式**　A 从同一基线建 `integration/web-student`，分别合入三个分支。三者没有必需的合入顺序。迁移全部应用到隔离库后，关掉各自的样例开关，检查实际生效的数据源。先用副本验证升级与备份恢复，保存原有学生的成绩和历史关卡的前后对照。外组暂未就绪时保留一份符合协议的样例测试记录，真实联调状态单列。

| 最终联合用例 | 操作 | 三人一起核对的结果 |
|---|---|---|
| E1 新同学 | 注册或登录、选课、营地、知识地图、首次诊断 | 无成绩不显示 0 分，未评估点未被误标薄弱，未开始前不会自动生成多局 |
| E2 回看与备战 | 从切片建议跳到 120 秒，重看同段，专项 2/3，返回 R7/N4，用掉护盾后完成战斗 | 核对同一 `courseCode,kpId,runId,nodeId,attemptId`，日志只聚合一次，护盾只用一次，战报与推荐刷新，正式成绩不变 |
| E3 直接挑战 | 另一个同课账号选择不同目标，直接挑战，完成后选奖励并再进一场 | 路线或建议有证据可解释，战术可触发，账号间无串档。第一次全对只给一次额外金币 |
| E4 正式作业 | 从锁定知识点旁直达委托，完成测验或提交作业，等待发布批改 | 提交立即改变委托统计，成绩发布后才改趋势，评语能回到知识点。换课再返回仍正确 |
| E5 故障恢复 | 模型超时、资源下架、图谱失败、奖励断网重试、切换账号 | 学习页可退出，错误只影响相应模块，旧局不丢，不多记分，不出现其他学生的数据 |
| E6 兼容 | 在 1366×768、1920×1080 和 390 像素宽浏览器检查，再用已有教师身份查看原课程与批改 | 主操作不遮挡，旧入口正常，学生页面看不到管理操作，教师首页不被重定向 |

**建议演示 4 分 30 秒**　0:00–0:35 登录和首页三项指标。0:35–1:10 同课两人对比、知识点和前置。1:10–2:00 点推荐直达片段，展示已记录的重看，再现场操作一次。2:00–3:00 三题专项、回原关、出牌和战斗。3:00–3:35 战报、雷达和变化后的建议。3:35–4:05 正式任务提交、已发布成绩和反馈。4:05–4:30 展示两组接口来源及在线模型和降级结果。录制前备好两个正常账号和一个已批改样例，切换账号用独立浏览器会话。预置数据明确标为演示数据。

**提交核对**　源码.rar 保留项目原有结构、源码、依赖锁、数据库增量、演示数据准备方法和运行说明，剔除个人配置、令牌、真实学生数据、缓存、构建产物和无权分发的素材。API 文档集中写一组、三组分别要提供的字段、已确认的地址、权限、示例、错误、版本与联调结果。演示.mp4 建议控制在 4 分 30 秒、45 MB 以内，交付前读取实际时长与字节数，必须少于 300 秒且小于 50,000,000 字节。源码另解压到空目录验证可启动。
