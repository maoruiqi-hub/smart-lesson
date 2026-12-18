# C 组员任务书 · 学习驾驶舱、能力雷达与个性化推荐

**范围与依据**　只做 Web 学生端及其后端支持，保留教师现有流程。基线为 smart-lesson 的 `main` 提交 `c90a0d7`。所有拟增功能、天数和分值都是本轮开发建议，外组真实路径须与对方核对。

### C 的独立开工卡

- 拉取 `main` 后，从该分支新建 `feat/web-guide`，学生登录后直接输入 `/data-center?courseId=1`。在自己的测试中提供 `study`、`assessment`、`latestRun`，只启动当前分支，仍能跑完整个推荐计算与页面操作。
- 自己生成两个学生和一个冷启动样例。将 503 从未交改为已交，验证 57.5 → 47.5。再改掌握度、知识点成绩和回看窗口，验证目标与理由。C 自己验证跳转的资源 ID、时间、局和节点，不等播放器实现。
- 单独演示“首页 → 证据 → 建议 → 目标地址 → 数据更新 → 雷达和推荐变化”。真实模型和三组接口各自独立联调。外组接口不可用时仍可做完本模块的规则、模型校验、界面和异常测试。

### 个人排期

按三人各自负责一条完整功能线、每天一个工作日估算，有效开发 8 天，另留 2 天联调与提交。没有串行的准备期。若某条线提前完成，直接按自己的清单补异常测试和录制片段。

| 时间 | C　向导 |
| --- | --- |
| D1 | 直接打开数据中心，用样例算出 57.5、1/3、2/3，确认三组字段 |
| D2 | 完成成绩适配、首屏指标、趋势及空数据 |
| D3–D4 | 做候选排序、行动选择、能力雷达下钻 |
| D5 独立演示 | 同课两人、同人前后各跑一次，验证推荐变化与目标地址 |
| D6–D7 | 模型、反馈、异常降级，联调三组 |
| D8 分支验收 | 只用 C 分支做完整回归，留算法案例、成绩接口与首页演示 |
| D9 合并验证 | 验证真实数据、推荐与反馈变化 |
| D10 交付 | 汇编 API 文档，核对验收证据 |

### 开工前统一的数据与接口

路径简写 `F = frontend/src`，`J = backend/src/main/java/com/neu/CoursePlatform`，`R = backend/src/main/resources`。沿用 Vue 3、Vue Router、Element Plus、Axios 和 `F/utils/echarts.js` 已注册的折线图、关系图和雷达图。后端沿用 Java 17、Spring Boot、MyBatis-Plus、现有 HttpSession 和数据库。开发先跑隔离测试，集成时使用独立的 PostgreSQL 或校方兼容库，保留现有数据。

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

### 旧系统冲突和修复顺序

**核查范围**　按截图和仓库 `docs/03-产品方案/` 的三份 T6 原件逐项对照。先在 `c90a0d7` 上跑基线。Web 12 个测试文件共 219 项通过，生产构建成功，有资源及入口体积两类警告。后端 `mvn test` 共 404 项，399 通过，5 项 `DifyWorkflowLiveTest` 跳过。浏览器用了当前生产构建和模拟接口，尚未接入真实课程库、其他两组服务或在线模型。旧归档中已标为修复的条目只列回归，不直接当作现存缺陷。

| 优先级与归属 | 本次核查的证据 | 本轮处理和完成判断 |
|---|---|---|
| 必修 C01 | `DataCenter.vue` 已有统计和雷达，缺首页趋势与行动。`StatsController` 的 `/students/{studentNo}/scores` 是个人统计别名。`/submissions/{id}/grade` 受教师权限保护 | 使用本课程正式结果明细，接子项目三的学生数据。学生不调用教师批改详情 |
| 必修 C02 | `RecommendationServiceImpl` 主要根据能力分选类型、用能力点 ID 作目标，先删旧记录再生成。`AgenticClient` 旧 recommend 提示词要短文本，调用方又期待结构化理由 | 新增学生向导流程，按知识点和真实资源生成行动，保留历史反馈，验证模型返回结构。教师旧调用保留 |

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
