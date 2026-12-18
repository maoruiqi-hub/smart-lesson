# B 组员任务书 · 知识地图、课程任务、资源与专项练习

**范围与依据**　只做 Web 学生端及其后端支持，保留教师现有流程。基线为 smart-lesson 的 `main` 提交 `c90a0d7`。所有拟增功能、天数和分值都是本轮开发建议，外组真实路径须与对方核对。

### B 的独立开工卡

- 拉取 `main` 后，从该分支新建 `feat/web-study`，先打开 `/course/1/knowledge-graph?kpId=102`。用本地一组接口样例对照 `study` 验证归一化。视频和三道练习题由自己准备，在自己的测试库验证采集和判题。
- 把 `DrillPanel.vue` 放在 `F/student/study/`，在 `KnowledgePointDetail.vue` 通过 `mode=drill` 展示。`TaskList.vue` 的学生分支用 `tab=mistakes` 挂载原有 `WrongBook.vue`。从手工输入的学习地址携带 `R7/N4`，不要求有真实塔局，正式发盾一律由塔局服务校验。
- 单独演示“图上选点 → 播放 → 三题专项 → 查到带上下文的结果 → 命中回塔路由”。自己检查 `t62StudyV1` 和 `t62DrillV1` 的输出，另测正式任务与错题。B 不负责护盾兑换、模型生成或首页渲染。

### 个人排期

按三人各自负责一条完整功能线、每天一个工作日估算，有效开发 8 天，另留 2 天联调与提交。没有串行的准备期。若某条线提前完成，直接按自己的清单补异常测试和录制片段。

| 时间 | B　学习 |
| --- | --- |
| D1 | 直接打开知识点详情，跑三点图、两种资源、任务列表，确认一组字段 |
| D2 | 完成地图状态、前置和任务状态合并 |
| D3–D4 | 做视频定位、有效区间采集、正式作业和专项提交 |
| D5 独立演示 | 真实播放、真实练习、查询训练结果，验证回塔参数 |
| D6–D7 | 双播放器去重、错题、退回、附件，联调一组 |
| D8 分支验收 | 只用 B 分支做完整回归，留课程接口与学习演示 |
| D9 合并验证 | 验证真实资源、专项记录和正式任务 |
| D10 交付 | 录制并压缩完整演示 |

### 开工前统一的数据与接口

路径简写 `F = frontend/src`，`J = backend/src/main/java/com/neu/CoursePlatform`，`R = backend/src/main/resources`。沿用 Vue 3、Vue Router、Element Plus、Axios 和 `F/utils/echarts.js` 已注册的折线图、关系图和雷达图。后端沿用 Java 17、Spring Boot、MyBatis-Plus、现有 HttpSession 和数据库。开发先跑隔离测试，集成时使用独立的 PostgreSQL 或校方兼容库，保留现有数据。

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

### 旧系统冲突和修复顺序

**核查范围**　按截图和仓库 `docs/03-产品方案/` 的三份 T6 原件逐项对照。先在 `c90a0d7` 上跑基线。Web 12 个测试文件共 219 项通过，生产构建成功，有资源及入口体积两类警告。后端 `mvn test` 共 404 项，399 通过，5 项 `DifyWorkflowLiveTest` 跳过。浏览器用了当前生产构建和模拟接口，尚未接入真实课程库、其他两组服务或在线模型。旧归档中已标为修复的条目只列回归，不直接当作现存缺陷。

| 优先级与归属 | 本次核查的证据 | 本轮处理和完成判断 |
|---|---|---|
| 必修 B01 | `TaskList.vue` 读取 `studentStatus`，`TaskController` 学生路径已按分配过滤，但返回的 `LearningTask` 没有这项。模拟任务列表页只请求 `/api/tasks`，20 分显示为 20 XP | 复用学生分配逻辑，合并本人最新提交，拆开课程分值和游戏奖励。列表、成绩和首页使用同一份状态 |
| 必修 B02 | `KnowledgeGraph.vue` 画课程关系，点击进入详情，缺个人状态和行动。`CourseResourceList.vue` 合并两类资源，课时的 `lesson-…` 是前端合成键 | 图上点开即可学、练、找关卡。课时和上传资源用类型加原始 ID 区分 |
| 必修 B03 | `LessonDetail.vue` 上报定时进度和暂停时长，缺播放起止位置。`CourseResourcePreview.vue` 只发 start/end，记录失败可能连带显示预览失败。仓库 `resource/` 只跟踪占位和课程封面 | 两页共用分段采集。准备实际可播放素材，日志失败不挡观看。验证完全相同片段重看三遍的结果 |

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
