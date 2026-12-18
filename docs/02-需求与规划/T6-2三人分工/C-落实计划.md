# C 落实计划 · 学习驾驶舱、能力雷达与个性化推荐

> 一句话定位：把 `C-驾驶舱能力雷达与AI推荐.md` 细化成可以直接在 `feat/web-guide` 分支落地的文件清单、接口契约、数据表、算法规则、测试用例与逐日验收。
> 阅读前置：[C 任务书](C-驾驶舱能力雷达与AI推荐.md)、[总计划](../T6-2学生端Web三人并行开发计划.md)、[联调样例与预期结果](联调样例与预期结果.json)。
> 状态：待实施（2026-12-18，文档基线 `3d64928`，代码基线承接 `c90a0d7`）。

---

## 1. 基线、边界与已定决策

### 1.1 基线与分支

| 项目 | 约定 |
|---|---|
| 仓库 | `maoruiqi-hub/smart-lesson`（私有） |
| 文档基线 | `3d64928`（包含 A/B/C 任务书与联调样例） |
| 代码基线 | `c90a0d7`（上学年代码已迁入，前端 12 个测试文件 219 项、后端 404 项为基线参考） |
| C 开发分支 | 从 `main` 新建 `feat/web-guide`，开发期不拉 A/B 分支 |
| 独立入口 | 登录后直接打开 `/data-center?courseId=1` |
| API 前缀 | 文中 `/api/...` 省略现有 `/practical-training` 上下文路径 |

### 1.2 文件边界（不越界）

**C 独占 / 新增：**

- 前端：`frontend/src/views/DataCenter.vue`、`frontend/src/views/StudentProfile.vue`、`frontend/src/components/StudentAbilityMapPanel.vue`、新增 `frontend/src/student/guide/` 整个目录（含 `api.js`、组件、纯函数与测试）。
- 后端：新增包 `backend/src/main/java/com/neu/CoursePlatform/student/guide/`（含 controller/service/dto/entity/mapper/config）；`backend/src/main/java/com/neu/CoursePlatform/agentic/AgenticClient.java` 新增 `student-guide` 能力分支；`backend/src/main/resources/migration-t62-c.sql`。
- 文档：`docs/03-产品方案/T62-C-成绩与推荐接口.md`（实现阶段产出）。

**C 不修改：**

- `frontend/src/router/index.js`、`frontend/src/views/MainLayout.vue`、`frontend/src/utils/{authContext,visualMode}.js`、`frontend/src/api/index.js`、`frontend/src/main.js`、`frontend/package*.json`、`frontend/vitest.config.js`。
- `backend/pom.xml`、`backend/src/main/resources/schema-kingbase.sql`、`application*.yml`、`backend/src/main/java/com/neu/CoursePlatform/profile/service/impl/RecommendationServiceImpl.java` 的旧教师端行为、教师管理页面。
- 旧 `/profile`、`/dashboard`、`/stats`、`/progress` 的路由重定向由 A 在 `router/index.js` 处理；C 在 `DataCenter.vue` 内解析 `tab=home|grades|ability|progress` 与 `taskNo`。独立开发时直接打开 `/data-center?courseId=1&tab=...` 即可验证。

### 1.3 已确认决策

1. **新表命名**：`t62_recommendation`、`t62_recommendation_feedback`；迁移文件 `migration-t62-c.sql`；包/目录前缀 `guide`。
2. **成绩来源**：`AssessmentGateway` 默认 `auto`——配置了外组地址优先调外组 `/api/v1/...`；外组失败时优先返回最后成功缓存并标 `stale`；未配置、无缓存或缓存不可用时回退本仓兼容接口（`TaskSubmissionService`、`LearningTaskService`、`LearningAnswerEvidence`、`KnowledgeMasteryService` 等），并标明来源与依据限制。
3. **真实模型通路**：沿用现有 `agentic.mode=deepseek`（`AgenticClient.invoke("student-guide", request)`）；开发/自动化测试用 `AGENTIC_MODE=mock`；mock、不可用和规则兜底一律不得标成 AI 已分析。

### 1.4 与 A/B 的只读协作约定

| 约定 | C 的使用方式 | 缺失处理 |
|---|---|---|
| Spring Bean `t62StudyV1`，类型 `BiFunction<String,String,JsonNode>`，返回 `study` 快照（不含外层 `Result`） | `GuideStudyReader` 用 `@Qualifier("t62StudyV1") ObjectProvider<BiFunction<String,String,JsonNode>>` 获取并 `apply(studentNo, courseCode)`，Jackson 解析 | Bean 缺失或解析失败：`study` 相关区块标 `unavailable`（`progress` 的课程指标/`taskCounts` 为 null，`focus` 为 null，页面对应位置显示“暂未获取”），仍展示已获取成绩与已有画像/雷达 |
| `GET /api/students/{studentNo}/tower-run/latest?course_id=1`（A 只读接口，`data` 为 `latestRun` 或 `null`） | 前端 `F/student/guide/api.js` 用自有 Axios 调用；只用于“继续第几关”和“本局主线 n/m”展示，不调用旧 `getOrCreateActiveRun` | 失败按无活跃局处理，只影响继续按钮与主线进度 |
| 推荐行动 `focus.steps[]` / `alternative` | C 自己生成结构化动作；前端用路由名生成地址；A/B 只读取页面查询参数 | 不依赖 A/B 新组件或后端类 |
| `study.recentDrills[]` | 容错读取字段 `attemptId,kpId,runId,nodeId,correctCount,total,finishedAt`（可选 `masteryBefore,masteryAfter`） | 缺字段时按 3.6 的兜底查 `LearningAnswerEvidence` + `KnowledgeMasteryHistory`；两者皆无则不展示变化 |
| 知识地图状态筛选 | 从掌握进度点击跳 `KnowledgeGraph` 时带 `from=home&status=weak|learning|mastered|unknown` | B 未实现筛选时忽略 query，仍能打开全图 |

**固定口径**（所有实现、测试、文档共用）：

- ID 全程字符串，保留前导零；业务字段 `courseCode`、`kpId`；URL 沿用 `courseId`，值等于 `courseCode`。
- 掌握度、得分率单位 0–100；战斗正确率 0–1；时间为带偏移量 ISO 8601（统一 `+08:00` 输出）；播放位置为秒。
- `null` 代表无证据，`0` 是真实零分；状态阈值：`unknown` 未评估、`weak <60`、`learning 60~<85`、`mastered >=85`。
- `from` 仅允许 `home/map/graph/tasks/resources/report/mistakes`；视频另带 `startSec,endSec`；专项带 `runId,nodeId`。
- 统一响应 `{code,msg,data}`，成功 `200/"success"`；拟增接口使用 400 参数、401 未登录、403 无权、404 不存在/已撤下、409 版本冲突、503 上游不可用。

---

## 2. 前端可落实任务

令 `F = frontend/src`。新增目录 `F/student/guide/`，只导入基线 `F/api/index.js` 默认 Axios 实例、现有工具与自身文件。

### 2.1 `F/student/guide/` 文件清单

| 文件 | 职责与实现要点 |
|---|---|
| `api.js` | 封装 `getGuideHome(studentNo, courseCode)` → `GET /api/student/guide/home?courseCode=`；`getGuideGrades` → `GET /grades`；`refreshGuide(courseCode, version, actionId?)` → `POST /refresh`；`getGuideRecommendation(recId)` → `GET /recommendations/{recId}`；`postGuideFeedback(recId, body)` → `POST /recommendations/{recId}/feedback`；`getLatestRun(studentNo, courseCode)` → A 的 `GET /api/students/{studentNo}/tower-run/latest?course_id=`。统一校验 HTTP 与业务 `code`。 |
| `model.js` | 纯函数：`normalizeStudy/home` 计算指标、状态、趋势、任务计数、到期排序；禁止把 `null` 当 0。导出函数供测试直接调用。 |
| `destinations.js` | 纯函数 `destination(action, context)`：只返回 `{name, params, query}`，不手拼字符串；支持 `resource`（`kind=upload`→`CourseResourcePreview`，`kind=lesson`→`LessonDetail`）、`drill`/`map`/`graph`/`task`/`knowledge`。所有目标附带合法 `from`、`courseId`、`kpId`、可选 `runId/nodeId/recId/startSec/endSec`。具体对照见 2.5。 |
| `abilityRadarModel.js` | 纯函数：雷达维度合并与权重回退、覆盖数、状态、<3 维横条列表、节点模式前后快照取值；公式见 2.7。 |
| `useGuideData.js` | `Promise.allSettled` 分别请求 latestRun/home/radar/画像；维护 `requestSeq`（或以 studentNo+courseId 生成 token）丢弃旧课程/旧账号的慢响应；切课重新拉取；`refresh` 后轮询 `getGuideRecommendation`（上限 6 秒，超时展示规则建议）；`feedback` 发送后本地更新并触发同版本重取。 |
| `components/HomeMetrics.vue` | 首屏三指标（掌握进度、成绩趋势摘要、任务完成）；显示“有作答证据 X/Y”；空分母显示“课程尚未配置知识点”。 |
| `components/ScoreTrend.vue` | 使用 `F/utils/echarts.js` 已注册折线图；单点不画线；`scorePct=null` 不参与绘图；点击数据点跳成绩 tab 并带 `taskNo`。 |
| `components/GuideFocusCard.vue` | 首选建议 + 备选 + 依据列表（`evidenceIds` 对应的可读说明）+ 来源标签；按钮“开始/继续/跳过/有用/无用”；不可用动作禁用并给原因；6 秒轮询模型期间保持可用；显示 `recentChange`（如“新答了三题，正确两题，切片掌握度从 50 变为 58”）。 |
| `components/UrgentTasks.vue` | 最近到期委托；只展示 `canSubmit=true` 且未交/被退回，按截止时间升序，最多 3 条；点击到 `TaskDetail`。 |
| `components/GuideGrades.vue` | 成绩与反馈 tab：原始分/满分/评语/时间/知识点；待批改单列；支持 `taskNo` 高亮展开；来源/同步状态提示。 |
| `components/GuideProgress.vue` | 学习进度 tab：知识点状态分布、任务分母明细、与首页口径一致。 |
| `components/GuideProfileSummary.vue` | 从 `StudentProfile.vue` 抽出的称号/徽章/成就/成长记录展示，供 ability tab 复用；不请求旧推荐。 |
| `__tests__/fixtures/sampleFixture.js` | 复制 `联调样例与预期结果.json` 的测试数据；只允许出现在测试目录，生产组件不得写死 7701/102/701 等 ID。 |

### 2.2 `DataCenter.vue` 改造

1. **顶部栏**：当前课程名、课程切换下拉（`searchCourse('')` 或已有 `getCourseList`）；“继续第几关”按钮——`latestRun.status==='active'` 且存在 `currentNodeId` 时定位 `latestRun.currentNodeId`，无活跃局显示“开始本次远征”；切换课程 `router.replace({ name:'DataCenter', query:{ courseId, tab, ... } })` 并重置局部状态。
2. **tab 与查询参数**：`route.query.tab` 允许 `home/grades/ability/progress`，默认 `home`；非法值回落 `home`；`taskNo` 传入 `GuideGrades` 展开对应已发布成绩。`watch(() => [route.query.tab, route.query.taskNo, courseId, studentNo])` 加载对应数据。
3. **首屏布局**：左上当前课程 + 切课 + 继续按钮；左侧一行三项学习指标；下方成绩折线 + 最近一次失分点；右侧只放一条首选建议、一个备选和最近到期委托；次屏能力雷达与可展开成绩反馈；角色游戏属性（攻击/防御/精力）放独立角色区，与课程能力分开。手机（≤760px）顺序为：下一步建议 → 临期委托 → 三项指标 → 曲线 → 能力。
4. **指标口径与点击**（详见 3.5 与 2.3）：
   - 课程掌握进度：`progress.mastered / progress.total`，另列“有作答证据 `evidenced/total`”；另有 `latestRun` 时显示“本局主线 n/m”；分母为 0 显示“课程尚未配置知识点”；点击跳 `KnowledgeGraph`（带对应状态筛选 query，见 2.5）。
   - 成绩趋势：显示最近 7 个有效发布结果；点值/点开成绩区跳 `DataCenter` 的 `tab=grades&taskNo=...`；待评不填 0，满分缺失不算百分比，单点不画折线。
   - 任务完成：`done/total`，另列 `pending/awaitingReview/returned/overdue`；点击进 `TaskList` 带 `state`；最近到期只取 `canSubmit=true` 的未交/被退回任务。
   - 当前能力：位于次屏能力区（雷达+能力摘要）；显示来自课程能力与本次战后变化，点击维度展开支撑知识点并可去练最弱可练点。
5. **并发与降级**：`Promise.allSettled([getLatestRun, getGuideHome, getProfileSummary(角色区/等级)])` 与 `StudentAbilityMapPanel` 独立加载；任一请求失败只影响其所在区块（错误/空态/暂未获取）。首屏不请求排行榜；不调用旧 `getRecommendations`/`generateRecommendations`。切课或换账号后丢弃旧请求（`requestSeq` 比对），不得覆盖当前内容。
6. **加载与空态**：保持 `/data-center` 原有视觉体系（game 背景与现有类名），loading 使用分区块而非整页阻塞；无学习上下文保留现有 warning 提示。

### 2.3 成绩/任务/推荐展示规则（`model.js`）

- **趋势**：输入 `home.trend[]`（已由后端规范化），过滤 `published && scorePct !== null`，按 `gradedAt` 升序取最近 7 条；`scorePct = score/maxScore*100`（保留一位小数）。`maxScore <= 0 || null` 不绘制；无数据展示“暂无已发布成绩”；单条展示数值卡片/点，不画趋势线。
- **最近失分点**：按 `gradedAt` 最新的有效结果中得分率最低/最近一条，展示分数、满分、批改时间、关联知识点；没有时为空。
- **任务计数**：`taskCounts.total` 为 `study.tasks` 按 `taskNo` 去重后的有效分配数；`done = state ∈ {submitted, graded, completed}`；`awaitingReview = state === 'submitted'`；`returned = state === 'returned'`；`overdue = 未完成且 deadline 有值且早于 asOf`；`pending = 未完成且未逾期且不在 returned`。后端为唯一计算源，前端只展示，离线/缺失时调用 `model.js` 同口径校验。
- **状态**：用统一阈值 `unknown/weak/learning/mastered`；雷达无证据显示“未评估”，不得绘制 0 值假图。

### 2.4 来源标签与反馈交互

- 来源标签：`rule` → “规则建议”；`llm` → “AI 分析（已校验）”；`fallback` → “模型失败 · 规则兜底”；mock/不可用时显示规则或“AI 暂不可用”，**不能**显示“AI 已分析”。
- 点击步骤按钮：先调用 `postGuideFeedback(recId, {actionId: stepId, event:'open', stepId})` 再按 `destinations.js` 导航；备选 `actionId` 默认 `'alt'`；`skip` 调反馈后重取 home（后端换第二候选）；`helpful/unhelpful` 只记反馈，不代表完成。
- 行动完成与数据更新由 B 的播放/专项/提交和 A 的战报触发；返回首页后重取，比较版本与 `recentChange` 展示前后变化；重复相同评价不得重复累加进步文案。

### 2.5 目标地址对照（用路由名生成，测试用 `router.resolve()` 核对）

| 动作 | 目标路由名 | 参数 / 查询 |
|---|---|---|
| 资源视频（`kind=upload`） | `CourseResourcePreview` | `params.resourceId=id`；`query={courseId,kpId,startSec,endSec,from,recId}`，示例 `/course-resource/701/preview?courseId=1&startSec=120&endSec=150&kpId=102&from=home&recId=rec-9` |
| 资源课时（`kind=lesson`） | `LessonDetail` | `params.lessonNo=id`；`query={courseId,kpId,startSec,endSec,from,recId}` |
| 专项/知识点/去练 | `KnowledgePointDetail` | `params.knowledgePointId=kpId`；`query={courseId,mode:'drill',runId?,nodeId?,from,recId?}`，示例 `/knowledge-point/102?courseId=1&mode=drill&runId=R7&nodeId=N4` |
| 地图/回原关/继续远征 | `TowerMap` | `query={courseId,kpId?,runId?,nodeId?,from}`；活跃局带当前节点 `kpId/runId/nodeId`；开始新局只带 `courseId` |
| 知识图谱/掌握进度点击 | `KnowledgeGraph` | `params.code=courseId`；`query={kpId?,status?,from:'home'}` |
| 任务指标点击 | `TaskList` | `params.courseCode=courseId`；`query={state,from:'home'}`，示例 `/task/1?state=pending` |
| 具体任务/备选任务 | `TaskDetail` | `params.taskNo=taskNo`；`query={courseId,from,recId}`，示例 `/task/detail/503?courseId=1` |

禁止把外来 URL、`router.back()` 作为 `from` 来源；`from` 不在白名单则回退 `home`。

### 2.6 `StudentProfile.vue` 清理

- 保留称号、徽章、成就、成长记录、能力变化历史与排行榜（排行榜仅切到该 tab 时懒加载），复用 `StudentAbilityMapPanel` 新实现。
- 移除挂载时 `loadRecs()` 与“个性化推荐”tab 中调用 `getRecommendations/generateRecommendations/feedbackRecommendation` 的逻辑（可改为静态入口链接到 `/data-center`）；确保打开旧 `/profile`（独立开发阶段或 A 合并后）不再并行触发旧推荐生成。

### 2.7 `StudentAbilityMapPanel.vue` 与 `abilityRadarModel.js`

1. **命名**：界面文案统一“课程能力、支撑知识点、核心能力”；移除“课程要点”“能力点”等内部调试叫法（保留接口字段名兼容）。
2. **数据加载**：沿用现有 `Promise.allSettled`（`getAbilityMap`、`getKnowledgeGraph`、`getKnowledgeMastery`、`getTrueCompetency`、`getAbilityRadar`）；保持 props `studentNo, courseCode, runId, nodeId, compact` 不变，`FloorView` 无需修改。
3. **维度计算优先级**：
   - 若 `/api/students/{studentNo}/ability-radar` 返回 `dimensions` 且与当前映射版本一致，使用其 `beforeScore/afterScore/delta/evidenceKnowledgeCount/totalKnowledgeCount`；节点模式（传 `runId,nodeId` 且后端返回 `mode='node'`）展示对应评价前后快照，不拿当前累计分和上次无关战斗相减。
   - 某维度缺失投影时，按已关联且有证据的知识点加权平均：`score = Σ(mastery_i × w_i) / Σw_i`；`w_i` 优先有效映射权重（`mapping.weight`/`strength`，无则跳过），其次 `KnowledgePoint.importance`，缺省 1；结果保留一位小数（如 90 与 55 等权 → 72.5）；`evidenceKnowledgeCount/totalKnowledgeCount` 对应覆盖 2/3。
   - 无证据维度状态为 `unknown`（“未评估”），不参与雷达数值，不显示 0 或 100 假图；课程能力有效维度（有数值）少于 3 个时改用横条列表展示。
4. **图表**：复用 `F/utils/echarts.js` 已注册雷达图组件；每个图只建一个 `echarts.init` 实例，容器尺寸变化用 `ResizeObserver` + `window.resize`，卸载 `disconnect`/`dispose`；重新加载时清空/重建 option 不残留旧图。
5. **交互**：雷达旁提供与图同步的可点击维度列表（按钮/列表均可键盘访问）；选中维度显示：能力名、掌握/前后分、支撑知识点列表（名称、状态、掌握度、最近证据摘要）、最弱可练点的“去练”按钮。点击知识点或去练用路由名导航到 `KnowledgePointDetail`（带 `courseId,mode='drill',runId?,nodeId?`）；组件内部处理，不新增必填 props。
6. **独立性**：只领金币/回血/换战术不改变 `getAbilityRadar`/`getKnowledgeMastery` 数据，课程能力不变；组件测试通过传入 `runId,nodeId` 模拟战报，不依赖 FloorView 修改。

---

## 3. 后端可落实任务

令 `J = backend/src/main/java/com/neu/CoursePlatform`。新增包 `J/student/guide/`，不导入 A/B 新增类；只复用基线 `common/Auth`、`common/Result`、Jackson、既有 service/mapper。

### 3.1 包内文件清单

```text
backend/src/main/java/com/neu/CoursePlatform/student/guide/
├── config/GuideProperties.java
├── config/GuideExecutorConfig.java          # guideModelExecutor 有界线程池
├── controller/StudentGuideController.java
├── dto/GuideHomeResponse.java
├── dto/GuideProgress.java
├── dto/GuideTrendPoint.java
├── dto/GuideTaskCounts.java
├── dto/GuideUrgentTask.java
├── dto/GuideFocus.java
├── dto/GuideActionStep.java
├── dto/GuideSourceStatus.java
├── dto/GuideVersion.java
├── dto/GuideGradeResponse.java
├── dto/GuideRefreshRequest.java
├── dto/GuideFeedbackRequest.java
├── dto/GuideRecommendationView.java
├── entity/GuideRecommendation.java
├── entity/GuideRecommendationFeedback.java
├── mapper/GuideRecommendationMapper.java
├── mapper/GuideRecommendationFeedbackMapper.java
├── service/GuideStudyReader.java
├── service/AssessmentGateway.java
├── service/HttpAssessmentGateway.java
├── service/LocalAssessmentGateway.java
├── service/CompositeAssessmentGateway.java
├── service/GuideEvidenceAssembler.java
├── service/GuideCandidateRanker.java
├── service/GuideActionResolver.java
├── service/GuideModelClient.java
├── service/GuideRecommendationService.java
└── support/GuideResultFactory.java         # 构造 400/401/403/404/409/503 的 Result
```

另修改：`J/agentic/AgenticClient.java`（仅新增 `student-guide` prompt/解析，保留旧能力行为）；新增 `backend/src/main/resources/migration-t62-c.sql`。

### 3.2 配置与安全

`GuideProperties` 用 `@ConfigurationProperties(prefix = "guide")`（或等价 `@Value`），默认值写在类中，可由环境变量覆盖，**不改 `application*.yml`**：

| 环境变量 / 属性 | 默认 | 说明 |
|---|---|---|
| `GUIDE_ASSESSMENT_MODE` / `guide.assessment.mode` | `auto` | `auto` 外组优先+缓存+本仓兜底；`remote` 仅外组；`local` 仅本仓兼容 |
| `GUIDE_ASSESSMENT_BASE_URL` | 空 | 外组服务根地址（为空时 `auto` 直接走本仓兼容） |
| `GUIDE_ASSESSMENT_TOKEN` | 空 | 外组 Bearer Token，只放服务端环境变量，不提交、不写日志 |
| `GUIDE_ASSESSMENT_RESULTS_PATH` | `/api/v1/students/{studentNo}/results` | 外组成绩路径 |
| `GUIDE_ASSESSMENT_KNOWLEDGE_SCORES_PATH` | `/api/v1/students/{studentNo}/knowledge-scores` | 外组知识点得分路径 |
| `GUIDE_ASSESSMENT_CONNECT_TIMEOUT_MS` / `READ_TIMEOUT_MS` | 2000 / 4000 | 外组 HTTP 超时 |
| `GUIDE_MODEL_TIMEOUT_MS` | 6000 | 模型分析预算 |
| 现有 `AGENTIC_MODE`、`ANTHROPIC_*` | 沿用 | 真实模型走 `AgenticClient` 现有 DeepSeek 配置；`AGENTIC_MODE=mock` 时不得标 AI |

- 只取 `HttpSession` 的 `student` 身份；所有查询用会话学号，拒绝信任 query/body 中的 `studentNo`。
- 课程可访问性：校验 `CourseService.getById(courseCode)` 存在；对象归属：`recId` 必须属于当前学生且同课程，否则 403/404。
- 日志只记脱敏版本、来源、耗时、失败类别（`timeout/invalid_json/hallucinated_id/other_course/empty`）；不记录学生姓名、学号、附件、完整答卷、Token。

### 3.3 接口契约

所有路径在 `/api/student/guide` 下，响应统一 `Result` JSON；错误用 3.1 的 `GuideResultFactory` 设置 `code/msg`（兼容旧业务 500 不改 `Result`）。

#### 1) `GET /home?courseCode=1`

输入仅 query `courseCode`（字符串）。返回 `data`：

```json
{
  "progress": {
    "mastered": 1, "total": 3, "evidenced": 2,
    "courseConfigured": true,
    "mainlineCleared": 0, "mainlineTotal": 1,
    "statusCounts": { "unknown": 1, "weak": 1, "learning": 0, "mastered": 1 }
  },
  "trend": [
    { "taskNo": "501", "taskName": "索引练习", "submissionId": "81", "attemptNo": 1, "revision": 1,
      "score": 16, "maxScore": 20, "scorePct": 80, "gradedAt": "2026-12-15T16:00:00+08:00",
      "kpIds": ["101"], "feedback": null },
    { "taskNo": "502", "taskName": "切片测验", "submissionId": "82", "attemptNo": 1, "revision": 1,
      "score": 8, "maxScore": 20, "scorePct": 40, "gradedAt": "2026-12-17T16:00:00+08:00",
      "kpIds": ["102"], "feedback": null }
  ],
  "taskCounts": { "total": 3, "done": 2, "pending": 1, "awaitingReview": 0, "returned": 0, "overdue": 0 },
  "urgentTasks": [
    { "taskNo": "503", "taskName": "切片变式", "state": "pending", "canSubmit": true,
      "deadline": "2026-12-19T20:00:00+08:00", "kpIds": ["102"] }
  ],
  "focus": {
    "recId": "rec-9", "kpId": "102", "kpName": "列表切片",
    "source": "rule", "priority": 57.5,
    "reason": "切片测验得分率为 40%，同段视频回看 2 次。先看对应片段，再练三题。",
    "evidenceIds": ["grade:82", "task:503", "video:701:120"],
    "steps": [
      { "stepId": "s1", "type": "resource", "kind": "upload", "id": "701", "startSec": 120, "endSec": 150 },
      { "stepId": "s2", "type": "drill", "kpId": "102" },
      { "stepId": "s3", "type": "map", "kpId": "102" }
    ],
    "alternative": { "actionId": "alt", "type": "task", "taskNo": "503" },
    "check": "换一组列表，判断终止下标是否包含在结果中。",
    "modelStatus": "pending"
  },
  "recentChange": null,
  "sourceStatus": [
    { "source": "study", "status": "ok", "updatedAt": "2026-12-18T12:00:00+08:00", "message": null },
    { "source": "assessment", "status": "ok", "updatedAt": "2026-12-18T12:00:00+08:00", "message": "本仓兼容接口" },
    { "source": "model", "status": "pending", "updatedAt": "2026-12-18T12:00:00+08:00", "message": null }
  ],
  "asOf": "2026-12-18T12:00:00+08:00",
  "version": { "evidenceVersion": "e12", "gradeVersion": "v9", "ruleVersion": "g1", "feedbackVersion": "f1", "key": "e12|v9|g1|f1" }
}
```

- `focus` 可为 `null`（无推荐/数据不足）；`alternative` 可为 `null`；`modelStatus ∈ {none,pending,succeeded,failed,disabled}`。
- `sourceStatus` 至少含 `study/assessment/model` 三项；`status ∈ {ok,limited,stale,unavailable,fallback,pending}`。
- `recentChange`（可为 null）：`{attemptId,kpId,kpName,correctCount,total,masteryBefore,masteryAfter,finishedAt,source}`；重复相同 `attemptId` 不生成重复进步提示，前后相同也如实返回。
- 首页查询**只读**：不自动生成塔局（不调用 `getOrCreateActiveRun`）。规则推荐同步返回；满足条件时异步启动一次模型分析并返回 `source:"rule"`、`modelStatus:"pending"`，前端可非阻塞轮询 `GET /recommendations/{recId}` 升级为 `llm`/`fallback`。

#### 2) `GET /grades?courseCode=1&taskNo=502`

`taskNo` 可省；只返回本人已发布成绩与反馈、待批改列表、知识点得分摘要：

```json
{
  "courseCode": "1", "gradeVersion": "v9", "asOf": "2026-12-18T12:00:00+08:00",
  "sourceStatus": [{ "source": "assessment", "status": "ok", "updatedAt": "2026-12-18T12:00:00+08:00", "message": "本仓兼容接口" }],
  "results": [
    { "submissionId": "81", "taskNo": "501", "taskName": "索引练习", "attemptNo": 1, "revision": 1,
      "status": "graded", "published": true, "score": 16, "maxScore": 20, "scorePct": 80,
      "gradedAt": "2026-12-15T16:00:00+08:00", "feedback": null, "kpIds": ["101"] }
  ],
  "pending": [{ "submissionId": "90", "taskNo": "503", "status": "submitted", "submittedAt": "2026-12-18T10:00:00+08:00" }],
  "kpScores": [{ "kpId": "101", "name": "索引", "scorePct": 80, "sampleCount": 5, "wrongCount": 1, "updatedAt": null, "basis": "formal_assessment" }]
}
```

`taskNo` 存在时仍返回同一结构（前端聚焦该任务；未知 taskNo 返回 404 或空对应项并 msg 说明）。待批改不能计入 `results` 趋势；撤回结果不返回。

#### 3) `POST /refresh`

请求 body：`{ "courseCode": "1", "version": "e12|v9|g1|f1", "actionId": "s1" }`（`version/actionId` 可省）。
返回：

- 版本不匹配/已过期：`409`，`{code:409,msg:"版本已更新，请先重新加载首页",data:null}`。
- 同版本已有完成的模型结果或已存在 pending 任务：直接返回 `200`，`data={status:"ready"|"pending",recId,version,focus?}`。
- 同版本仅规则结果且未尝试过模型（或上次失败手动重试）：启动/复用异步生成，返回 `200`，`data={status:"pending",recId,version}`；每证据版本自动生成最多一次，手动 refresh 可重试失败任务（记录新的尝试时间/失败类别，不覆盖旧反馈）。
- 模型不可用/mock：返回 `200`，`status:"ready"` 且 `focus.source` 为 `rule` 或 `fallback`（按是否尝试过真实模型），不得返回 `llm`。

#### 4) `GET /recommendations/{recId}`

- 归属校验失败：403；不存在：404。
- 返回 `{recId,status:"pending|ready|failed|replaced",rec:GuideFocus|null,version,source,modelStatus,failureCategory,updatedAt}`。
- `status=pending` 时 `rec` 可带规则版 `focus`（`source:"rule"`）；完成返回 `source:"llm"` 或 `"fallback"` 的已验证结果；`replaced` 表示被新版本替代；旧版本结果不得覆盖当前版本。

#### 5) `POST /recommendations/{recId}/feedback`

请求 body：`{ "actionId": "s1", "event": "open|skip|helpful|unhelpful", "stepId": "s1" }`；`stepId` 可省。校验 `event` 白名单、`actionId` 必须是该 rec 的 stepId 或 `alt`；按 `(recId, actionId)` 唯一 upsert，返回 `{recId,actionId,event,updatedAt,version}`。记录反馈不宣告完成；实际完成仍由 B 的播放/专项记录或正式提交决定。

### 3.4 数据模型：`backend/src/main/resources/migration-t62-c.sql`

Kingbase/PostgreSQL 兼容、幂等（`IF NOT EXISTS`），建表不跨模块外键；应用启动或联调前在隔离库手动/迁移执行（不改 `schema-kingbase.sql`）。

```sql
CREATE TABLE IF NOT EXISTS t62_recommendation (
    rec_id VARCHAR(64) PRIMARY KEY,
    student_no VARCHAR(64) NOT NULL,
    course_code VARCHAR(64) NOT NULL,
    kp_id VARCHAR(64),
    source VARCHAR(16) NOT NULL,          -- rule / llm / fallback
    status VARCHAR(16) NOT NULL,          -- pending / ready / failed / replaced
    model_status VARCHAR(16) DEFAULT 'none', -- none / pending / succeeded / failed / disabled
    priority NUMERIC(5,1),
    evidence_version VARCHAR(128) NOT NULL,
    grade_version VARCHAR(128) NOT NULL,
    rule_version VARCHAR(32) NOT NULL,
    feedback_version VARCHAR(128) NOT NULL,
    composite_version VARCHAR(256) NOT NULL,
    reason TEXT,
    check_text VARCHAR(512),
    evidence_ids_json TEXT,
    steps_json TEXT,
    alternative_json TEXT,
    model_hypothesis TEXT,
    failure_category VARCHAR(64),
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    generated_at TIMESTAMP,
    replaced_by VARCHAR(64)
);

CREATE INDEX IF NOT EXISTS idx_t62_rec_student_course_version
    ON t62_recommendation(student_no, course_code, composite_version);
CREATE INDEX IF NOT EXISTS idx_t62_rec_created
    ON t62_recommendation(student_no, course_code, created_at);

CREATE TABLE IF NOT EXISTS t62_recommendation_feedback (
    id VARCHAR(64) PRIMARY KEY,
    rec_id VARCHAR(64) NOT NULL,
    student_no VARCHAR(64) NOT NULL,
    course_code VARCHAR(64) NOT NULL,
    action_id VARCHAR(64) NOT NULL,
    step_id VARCHAR(64),
    event VARCHAR(16) NOT NULL,           -- open / skip / helpful / unhelpful
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    CONSTRAINT uk_t62_rec_feedback UNIQUE (rec_id, action_id)
);

CREATE INDEX IF NOT EXISTS idx_t62_rec_feedback_student
    ON t62_recommendation_feedback(student_no, course_code, updated_at);
```

- ID 生成：`rec_id` 形如 `rec-<uuid/雪花>`，确保唯一且字符串；`composite_version = evidenceVersion + "|" + gradeVersion + "|" + ruleVersion + "|" + feedbackVersion`。
- 版本过期：新版本生成后把同学生同课程旧 `status='ready'` 记录标 `replaced`、`replaced_by=新recId`；旧异步任务写回前检查当前版本仍匹配且记录未被替换，否则丢弃。
- 持久化内容不含姓名/学号以外的 PII（学号仅作内部索引，返回给模型前脱敏移除）。

### 3.5 推荐规则引擎（可复算）

所有逻辑独立纯函数/服务，注入 `Clock`（默认系统，测试固定 `2026-12-18T12:00:00+08:00`）保证结果确定。

#### 3.5.1 输入证据

- `study`：`nodes[{kpId,name,mastery,importance,canDrill}]`、`edges[{from,to,type}]`（`from` 先修 → `to` 后继，只取 `prerequisite`）、`abilities[{abilityId,name,kpIds}]`、`resources[{kind,id,title,media,kpIds,startSec,endSec,segments[{kpId,startSec,endSec,title}],canOpen}]`、`tasks[{taskNo,kpIds,state,canSubmit,deadline,taskType,taskName,status}]`、`behavior[{kpId,kind,id,startSec,endSec,passes,replays,uniqueSec}]`、`recentDrills[]`、`graphVersion`、`evidenceVersion`。
- `assessment`：规范化后的 `results[]`、`kpScores[]`、`gradeVersion`、`sourceStatus`。
- `feedback`：该学生本课历史反馈（用于 `feedbackVersion` 与 24 小时跳过/换候选）。
- `latestRun`：仅前端展示与 `map` 动作上下文，不作为推荐特征来源。

#### 3.5.2 四特征（缺失不参与分母）

| 特征 | 定义（可复算） |
|---|---|
| G 近期成绩缺口 | 取 `assessment.kpScores` 中该点最近 30 天内（`updatedAt` 在 `[asOf-30d, asOf]`；样例无 `updatedAt` 时视为当前有效）的得分率 `p`（0–100），`G = 1 - p/100`；无样本为 `null`。多份逐题得分按 `Σscore/ΣmaxScore` 合计；知识点成绩与成绩版本不一致时不用。`p=0` 时 `G=1`。 |
| M 当前掌握缺口 | `study.nodes[].mastery` 非 null 时 `M = 1 - mastery/100`；无记录 `null`；`mastery=0` 保留为 `M=1`。 |
| T 任务积压 | 该点关联任务（`tasks[].kpIds` 含该点）去重后：分母=可处理或已完成的有效分配数（排除 `status` 为 `draft/cancelled`、未分配、或 `state=pending && status=closed` 的已关闭未做）；分子=`state ∈ {pending, returned} && canSubmit===true` 的未交/退回任务数。分母为 0 → `null`；有分母无积压 → `0`。 |
| R 资源重复学习 | 仅当 `study.behavior` 为数组（采集可用）时计算；`behavior` 为 `null`/字段缺失 → `null`。视频类记录 `min(replays/2, 1)`（`replays` 缺失但有 `passes` 时用 `max(0,passes-1)/2`）；文档类 `min(visits/3, 1)`（`revisits` 同义；无 visits 用 `replays/3` 封顶 1）；取该点所有记录最大值；已采集但无重看 → 0。 |

`priority = round_half_up(100 × Σ(w_i × f_i) / Σw_i, 1)`；初始权重 `G=0.40, M=0.30, T=0.20, R=0.10`；`ruleVersion="g1"`。只把非 null 特征纳入分子分母与 `evidenceIds`。

**样例复算**：102 得率 40%（G=0.60）、掌握度 55（M=0.45）、任务 502/503 中 503 可交（T=1/2=0.50）、重看 2 次（R=1.00）→ `100×(0.40×0.60+0.30×0.45+0.20×0.50+0.10×1.00)=57.5`。503 由 pending 变 submitted 后 `T=0`（分母仍 2）→ `47.5`。回看只改变 R，不直接降低掌握度。

#### 3.5.3 候选分流与排序

1. **节点状态**：`weak` 当且有 G/M 证据且（`p<60` 或 `mastery<60`）；`mastered` 当 `mastery>=85` 且（`p` 缺失或 `p>=85`）；`consolidate`（已有证据但未掌握）为有 G/M 证据且非 weak/mastered；`unknown` 无 G/M 证据。
2. **补弱候选**：`weak` 节点按 `priority` 降序取前 3；并列依次：有可执行行动优先（`canDrill`/有可用资源/待办任务）、临近截止（最近 deadline 早者优先）、`kpId` 升序。
3. **先修优先**：对每个候选，沿 `prerequisite` 边逆向找先修（visited 集合防环；环则停止并保留原目标）；若目标的直接先修仍为 `weak`，先推最近的薄弱先修作为 `focus`，`reason` 说明“先补 X（目标 Y 的先修）”；不修改 A 的锁定/通关状态。
4. **无补弱点时**：先推可学新点（`unknown` 且所有先修非 `weak`/已满足），按 `importance` 降序、`kpId` 升序；再推 `consolidate`（priority 降序）；最后给 `mastered` 的“综合挑战”（drill/map）。
5. **仅有任务/行为**：无 G/M 且 T>0 → 显示待办任务行动；无 G/M 且无任务积压但 R>0 → 仅给“继续观看 / 诊断一下”（资源或 drill）；无任何证据（全课程均无 G/M 且无任务/行为）→ 冷启动：从已具备先修条件（无先修，或先修均非 weak）的入门点按 `importance` 降序、`kpId` 升序取第一个（样例新同学 → 101）并给入门诊断/知识入口。
6. **空课程**：无节点/无证据/无资源/无任务 → `focus=null`，页面提示“课程内容尚未配置或暂不可用”。

#### 3.5.4 行动选择与步骤（`GuideActionResolver`）

- **可用性过滤**：资源 `canOpen!==true`、下架、过期、无权限、未绑定当前点（`kpIds`/`segments` 都不含该点）一律剔除；任务仅 `canSubmit===true && state ∈ {pending, returned}` 可行动；知识点不存在/无题/节点禁用不可 drill。
- **顺序**：
  1. 已知失分/薄弱且有同点可看视频片段（`media==='video'` 且 `segments` 有该点有效起止）→ 首个 `resource` 步骤（同点多段取 `startSec` 最小，再按 resource id 字典序；`kind/id/startSec/endSec` 来自真实字段）。
  2. 无视频→若同点有可打开文档（`media!=='video'`）取一个 `resource`；否则同点可练（`canDrill`）取 `drill`。
  3. 有练习时补 `drill`（`stepId` 递增）；动作列表末尾加 `map`（目标知识点）作为本局定位。
  4. 仅任务分支：首要 `task` 步骤（最早 deadline，再 taskNo 升序）；仅行为分支：同点可看资源优先，否则 `drill` 诊断。
  5. 全无可用资源/练习/任务：退化为 `graph` 或 `map` 指向知识点；资源不可点击时不得出现在 steps。
  6. `alternative`：优先同点最早到期可交任务 `{actionId:'alt',type:'task',taskNo}`；否则取第二候选的首要行动；再否则取当前点的 `map`/`graph`；无候选则 `null`。
  7. `check`：规则模板 `换一组“{kpName}”题目，不看提示独立完成并说明理由。`（模型成功时可用其合法 `check`，否则用此模板）；`reason` 由服务端用真实字段拼装（名称、得分率、掌握度、重看次数、任务数），不写死 ID。
- **去重与疲劳**：
  - 同学生+课程+目标+`composite_version` 复用已有 ready 记录与 `recId`；不重复创建。
  - `skip` 反馈后本次换第二候选；同学生+课程+原 action 在 24 小时内且 `evidenceVersion/gradeVersion` 未变化，不重复推原行动（查询反馈 join 推荐记录）。
  - 近 7 天若该点已有新练习（`recentDrills`）且新旧两次均 `>=2/3`：停止反复推同一段视频；优先“回到原关”（有 `runId,nodeId` 时 `map` 步骤置前）或错因复习/迁移题（`drill`/`task`）。
  - 刚完成专项（最近一条 `recentDrills` 在近 7 天且属于当前点）：优先 `map` 回原关 + 错因复习，不先推同视频。
  - 正式成绩/趋势始终保留历史低分；只有新证据达标才由 `study` 侧更新掌握标识，C 只读不写掌握度。

### 3.6 行动前后变化 `recentChange`

1. 优先使用 `study.recentDrills` 最新一条含 `masteryBefore/masteryAfter` 的记录。
2. 否则用 `attemptId` 查询基线 `LearningAnswerEvidenceMapper`：`sourceId=attemptId && knowledgePointId=kpId && studentNo=当前学生`；取对应 `KnowledgeMasteryHistoryMapper` 的 `beforeScore/afterScore`（按 `createdAt` 最新）；题目数/正确数取 drill 记录。
3. 否则若当前推荐创建时保存过该点 mastery 基线且 `evidenceVersion` 已变化，用基线与当前 `study.nodes[].mastery` 对比；无有效证据则 `recentChange=null`。
4. 相同 `attemptId` 不重复计进步；前后值相同也如实显示（如“掌握度保持 55”）；不修改掌握度表。战斗与专项共享现有 `MasteryScoreCalculator` 口径（同题第三次起不加分由既有证据服务保证）。

### 3.7 成绩接入 `AssessmentGateway`

#### 3.7.1 外组协议（HttpAssessmentGateway）

- `GET {base}/api/v1/students/{studentNo}/results?courseCode={courseCode}&cursor={cursor}`；响应最小字段 `courseCode,gradeVersion,results[],nextCursor`；逐条 `taskNo,submissionId,attemptNo,status,score,maxScore,gradedAt,published,feedback,revision`（可选 `withdrawn/effective`）。
- 遍历分页直到 `nextCursor` 为空（单次最多 100 页防死循环）；`Authorization: Bearer ${GUIDE_ASSESSMENT_TOKEN}`（若配置）；超时 connect 2s/read 4s；失败或 HTTP 非 2xx/结构非法视为网关失败，不转用管理员接口。
- `GET .../knowledge-scores?courseCode=...`：`courseCode,gradeVersion,kpScores[{kpId,scorePct,sampleCount,wrongCount,updatedAt,taskNo?,submissionId?,weakTags?,feedback?}]`；与结果 `gradeVersion` 不一致时丢弃 kpScores 并标 `stale`。
- **规范化**：只留本人本课；`withdrawn=true` 或 `status=withdrawn/revoked` 丢弃；`published===false` 或 `status ∈ {pending,submitted}` 进 `pending` 列表，不进趋势/特征；已发布有效结果按 `taskNo` 分组，取最新（`gradedAt` 降序 → `attemptNo` → `revision` → `submissionId` 字典序）；同一 `submissionId` 按 `revision` 保留最新；`maxScore` 缺失/<=0 时 `scorePct=null`；`gradeVersion` 缺失时按规范化结果 JSON 的 SHA-256 前 12 位生成 `remote-<hash>`。

#### 3.7.2 本仓兼容接口（LocalAssessmentGateway）

- 数据源：`TaskSubmissionService.listByStudentNoAndCourse(studentNo, courseCode)`、`LearningTaskService`、`KnowledgePointService`、`LearningAnswerEvidenceMapper`、`KnowledgeMasteryHistoryMapper`、`KnowledgeMasteryService`（只读）。
- `results`：排除 `superseded`；`graded` → `published=true,status=graded`；`submitted` → `pending`；`returned` 单独保留待交（不参与趋势）；同一任务取最新一次（`attemptNumber,submitTime,submissionId` 降序）；`maxScore=LearningTask.score`；`scorePct` 规则同上；`gradedAt=interventionAt != null ? interventionAt : submitTime`（字段限制写入 `sourceStatus.message` 与结果项 `timeBasis:"submit_time"`）；`revision=attemptNumber`；`taskName=LearningTask.taskName`；`kpIds` 解析 `LearningTask.knowledgePoints` JSON 数组（兼容逗号字符串），只保留本课知识点。
- `kpScores`：优先按 `LearningAnswerEvidence` 按 `kpId` 聚合最近 30 天（`answeredAt >= asOf-30d`）：`scorePct=round(100*correctCount/total,1)`、`sampleCount=total`、`wrongCount=total-correct`、`updatedAt=max(answeredAt)`、`basis="answer_evidence"`；无证据时仅允许单知识点正式任务（`kpIds.size()==1` 且已发布有效结果）按 `Σscore/ΣmaxScore*100` 近似，`basis="single_kp_task_approx"`；多知识点任务绝不把总分复制到各点。`gradeVersion="local-"+sha256(规范结果+kpScores)[0..12]`。
- `sourceStatus` 标来源 `本仓兼容接口`；C 不写成绩/掌握度表。

#### 3.7.3 `auto` 组合策略

1. `mode=local` → 直接 Local；`mode=remote` → 只调远程，失败返回错误/空并标 unavailable。
2. `mode=auto`：未配 `base-url` → Local；已配置 → 先 Remote：成功则缓存 `CachedAssessment(snapshot, fetchedAt)` 到内存 `ConcurrentHashMap<studentNo|courseCode>` 并返回 `external`；失败且缓存存在 → 返回缓存并标 `status:"stale"`（显示最后成功时间与来源）；失败且无缓存 → 回退 Local 并标 `source:"legacy_fallback"`；外组知识维度缺失时允许 Local 作为补充但每项标注 `basis`，不得混用不同成绩版本。
3. 切课/换学生按 key 隔离；缓存仅存本次进程内存，不落日志/不跨学生。外组离线时页面显示“成绩同步中/最后成功于 ...”但继续可用本地证据给出规则建议。

### 3.8 模型分析 `GuideModelClient` 与 `AgenticClient`

1. **输入脱敏**：只构造匿名数据结构：`targetCandidateIds`（规则候选 kp，不含姓名学号）、知识点名称/重要度/前置关系、该点 `scorePct/sampleCount/mastery`、近期错因摘要（若有 `weakTags/errorTags`）、未交任务计数、可用资源与练习白名单（含 `kind,id,title,media,startSec,endSec`、`kpId`）、规则推荐与备选候选编号。**不发送**姓名、学号、附件、完整答卷、登录凭据、任意网页内容；日志不含原文。
2. **调用**：`AgenticRequest` capability `"student-guide"`，`courseCode` 可传，`context` 放上述匿名输入；`AgenticClient` 新增：
   - `getSystemPrompt("student-guide")`：要求严格返回 JSON `{"kpId":"...","hypothesis":"...","evidenceIds":["..."],"actionIds":["..."],"reason":"...","check":"..."}`，说明只可从给定候选/证据/行动白名单选择、区分观察与推测、不编造 ID/分数/时间、使用中文。
   - DeepSeek 路径复用 `parseDeepSeekResponse`，确保得到 Map；Dify 路径可将 `result` 文本按 JSON 解析兼容（不要求新增 Workflow）；mock 路径返回通用 mock 数据时 `GuideModelClient` 视为不可用/规则，不得判为 `llm`；旧 `recommend` 调用与测试保持原样。
3. **输出校验**（Jackson + 手写规则；任何失败 → `fallback` 规则结果并记录 `failureCategory`）：
   - 必填字段存在且类型正确；`hypothesis` 1–200 字、`reason` 1–240 字、`check` 1–200 字；限制嵌套/超长防注入。
   - `kpId` 必须在规则筛出的 top3 候选白名单内，且不能违反前置解析结果。
   - `evidenceIds` 1–3 个，全部属于本次输入允许证据集合（`grade:*`,`task:*`,`video:*:*` 等），不得引用未提供证据。
   - `actionIds` 1–3 个，全部在本次候选行动白名单内；顺序可调整但服务器按白名单重建步骤对象；任何虚构资源/其他课程 ID/未知任务/越界时间一律拒绝。
   - 服务器用真实字段生成/填充最终 `kpName`、`priority`、`steps`、`alternative`、`evidenceIds` 可读文案；模型 `reason` 只作为经校验的补充句，前面拼接服务器事实句，避免模型改写分数/时间/名称。
4. **异步与时效**：
   - `GuideRecommendationService` 先构造规则 `focus` 写入/复用 `t62_recommendation` 并立即返回；满足触发条件时提交到 `guideModelExecutor`（有界线程池，最多 2 并发模型请求）。
   - 每个 `composite_version` 自动最多生成一次；`future.get(GUIDE_MODEL_TIMEOUT_MS, MILLISECONDS)`，超时取消/忽略后续结果并写 `source=fallback, model_status=failed, failure_category=timeout, status=ready`；手动 `POST /refresh` 可重试。
   - 写回前重新查库确认 `composite_version` 与当前一致且状态未被替换；旧请求后到不得覆盖新课程/更新后的建议。结果缓存/存库并带 `generated_at`。
   - `source` 语义：规则未调模型=`rule`；模型成功通过校验=`llm`；模型失败/超时/非法/幻觉或 mock= `fallback`/`rule`（均不是 `llm`）。`modelStatus` 同步反映。
5. **日志**：`log.info("guide model source={} version={} elapsedMs={} failure={}")` 等脱敏字段；不打印 prompt 原文/模型原文中的个人信息；异常堆栈只含类别，不打印 token。

### 3.9 `GuideRecommendationService` 编排

1. `GET /home`：`GuideStudyReader.read()` → `AssessmentGateway.fetch()` → 合并版本（`feedbackVersion` 由该学生本课反馈记录的最大 `updatedAt`+条数哈希；无反馈 `f0`）→ 若 `study` 不可用：仍构建成绩/趋势与 `sourceStatus`，`progress` 中学习指标置 null、`taskCounts=null`、`focus=null`；若成绩不可用：趋势/评分空但用 study 掌握度仍可规则推荐并标来源。
2. 计算 `GuideEvidenceAssembler` → `GuideCandidateRanker` → `GuideActionResolver` 生成规则候选；查找同版本已有记录（优先复用 ready）；否则保存规则记录 `status=ready, source=rule`。
3. 若模型可用（`!agenticClient.isMockMode()` 且 `isConfiguredForRealAi()`）且同版本尚未尝试：标记 `model_status=pending`，异步生成；home 返回规则 `focus` + `recId` + `modelStatus:"pending"`；若不可用/ mock：`modelStatus:"disabled"`（或 `none`），`source` 保持 `rule`，不写 `llm`。
4. `POST /refresh`：校验版本 → 已完成返回 ready；pending 返回 pending；失败或无尝试则设 pending 并提交重试；`recId` 复用或新建（失败重试新建并保留旧反馈，旧记录不删）。旧版本记录标 `replaced`。
5. `feedback`：校验归属与 actionId/event → upsert → 版本变化（feedbackVersion 改变）；不触发掌握度/成绩写入；open/skip 立即反映到重新加载 home 时的候选/疲劳逻辑。
6. 持久化用 MyBatis-Plus Mapper（`@TableName` 映射 `t62_recommendation`/`t62_recommendation_feedback`，`IdType.INPUT` 由服务生成 ID）；测试中用 Mockito mock Mapper，不要求连库。

---

## 4. 测试与验收计划

### 4.1 后端测试（新增在 `backend/src/test/java/com/neu/CoursePlatform/student/guide/` 或对应包）

| 测试类 | 必测场景 |
|---|---|
| `GuideStudyReaderTest` | 直接解析联调样例 `study`（字段/字符串 ID/空数组/null）；`t62StudyV1` Bean 缺失返回 unavailable；非法 JSON 不抛未捕获异常；缺失字段容错；不泄漏异常栈给接口。 |
| `GuideEvidenceTest` | 样例 57.5；503 改 submitted 后 47.5；缺 G/M/T/R 的分母归一化；mastery=0 与 null 区分；视频重看 2 次 R=1；文档重访；behavior=null 为缺失、空数组为 0；T 排除 closed 未做/重复任务；一位小数四舍五入。 |
| `GuideCandidateRankerTest` | 补弱/巩固/后继/仅任务/仅行为/冷启动分流；同课两名学生不同结果（7701→102，7702→103，7703→101）；先修薄弱优先与理由；环不崩溃；并列排序（可操作→截止→ID）；top3 截断。 |
| `GuideActionResolverTest` | 样例 steps 为 resource 701[120,150]+drill 102+map 102，alternative=task 503；无视频改文档/练习；canOpen=false/下架/过期/无题被过滤；仅任务/仅行为/无资源退化；死路不返回空步骤；`reason`/`check` 使用真实名称字段；`skip` 换第二候选；近 7 天 2/3 达标不再推同视频；刚完成专项优先回原关。 |
| `AssessmentGatewayTest` | Remote 分页遍历、去重取最新有效结果、撤回丢弃、待批改单列、重批新 revision 覆盖旧、maxScore 0/null 不算百分比、gradeVersion 一致/缺失摘要；KnowledgeScores 版本不一致拒绝；Remote 失败返回缓存标 stale；无缓存 auto 回退 Local 并标 legacy；Local 映射 graded/submitted/returned/superseded 与单知识点近似（多知识点不复制）；权限/管理员接口不被调用；超时。 |
| `GuideModelClientTest` | 输入不含姓名/学号/附件/答卷；真实成功输出被采纳且 source=llm；超时/非法 JSON/缺字段/超长/虚构资源/其他课程 kp/未知 evidenceId/越界时间/前置违规→fallback；mock 不算 llm；服务器回填真实字段；脱敏日志（不记录原文敏感字段）。 |
| `GuideRecommendationServiceTest` | home 同步规则+异步升级；每版本最多一次自动生成、refresh 重试；旧版本异步结果后到不覆盖新版本；status pending/ready/failed/replaced；同版本复用 recId；feedback upsert、event 白名单、skip 24h 行为；版本 key 变化；study/assessment 不可用降级；recentChange 前后相同与重复 attemptId；权限参数。 |
| `StudentGuideControllerTest` | 5 个接口路径/参数/返回结构/状态码（400/401/403/404/409/503）；会话身份优先、拒绝他人 recId；feedback 非法 event/actionId；courseCode 不存在；旧业务 500 兼容。 |
| `GuideMigrationTest` | H2 PostgreSQL 模式执行 `migration-t62-c.sql`：两表存在、字段/唯一约束 `(rec_id, action_id)`、可重复执行不报错。 |
| 回归/扩展 | `RecommendationServiceImplTest` 原 3 项必须继续通过；`AgenticClientTest` 扩展 student-guide prompt/解析但不影响旧 capability；`ApplicationTest` 通过。 |

### 4.2 前端测试（`frontend/src/student/guide/__tests__/` 等）

| 测试文件 | 必测场景 |
|---|---|
| `guideApi.spec.js` | 五个接口的 URL/params/body 与错误响应处理；`getLatestRun` 路径；不修改全局 axios 实例。 |
| `guideModel.spec.js` | 样例计算 1/3、2/3、done 2/3、待交 1、trend [80,40]、urgent 503；null mastery 不显示 0；单点不画线；空分母提示；状态阈值边界 59/60/84/85。 |
| `guideDestinations.spec.js` | 用真实 `router.resolve()` 验证 resource/lesson/drill/map/graph/task/knowledge 所有分支的 URL 与 query；`from` 白名单回退；不出现未编码非法值。 |
| `ScoreTrend.spec.js` | ECharts 折线渲染、单点/空/缺 maxScore 行为、点击 emit taskNo、卸载销毁。 |
| `GuideFocusCard.spec.js` | 来源标签 rule/llm/fallback/mock 不误标；依据与备选展示；点击 open 反馈后导航；skip 触发重取；不可用动作禁用；recentChange 文案。 |
| `DataCenter.spec.js` | 样例页渲染指标/建议/委托；`tab` 与 `taskNo` 路由同步；局部请求失败只降级对应区块；切课/换账号慢响应被丢弃；无上下文提示。 |
| `StudentAbilityMapPanel.spec.js` | 维度 90/55/null 等权→72.5、覆盖 2/3；权重优先级 mapping>importance>1；节点模式用前后快照；无证据显示未评估；<3 有效维度横条；点击维度/去练导航到 KnowledgePointDetail；ResizeObserver/dispose；不产生假 0 图。 |
| `StudentProfile.spec.js` | 打开不调用 getRecommendations/generateRecommendations/feedbackRecommendation；称号/成就/成长记录仍加载；排行榜懒加载。 |
| 回归 | 既有 12 个测试文件 219 项全部通过；不修改既有测试期望来规避失败。 |

### 4.3 固定回归命令（执行实现阶段使用）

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

说明：本地 `frontend/node_modules` 未安装；执行前按上面 `npm ci`。构建允许保留既有资源/入口体积 warning，但不得新增编译错误。后端 `AGENTIC_MODE=mock` 仅用于自动化回归，真实模型联调另开环境。

### 4.4 C01–C06 验收映射

| 验收项 | 自动化证据 | 手工/演示证据 |
|---|---|---|
| C01 | `GuideHome`/`DataCenter` 样例测试：1/3、2/3、80→40、单条可操作建议；切课竞态测试；新账号无假分 | 浏览器 `/data-center?courseId=1` 直接进入；切课、刷新 |
| C02 | 57.5→47.5 测试；重看 3 次但 95%/90% 不判薄弱测试 | 演示提交 503 前后 priority 变化 |
| C03 | 同人前后/同课两人/删 G/T/R/待评/重批/撤回/满分差异测试 | 用 7701/7702/7703 演示与截图 |
| C04 | 模型成功/超时/虚构资源/跨课程/非法 JSON/兜底/mock 来源测试 | 切换模型配置与故障注入演示 |
| C05 | 雷达 72.5/覆盖/节点快照/点击导航测试；游戏属性变更不影响雷达 | 点击维度定位知识点，执行领金币/回血/换战术检查能力不变 |
| C06 | `npm test`、`npm run build`、`AGENTIC_MODE=mock mvn test` 全绿；无 A/B 分支可独立运行 | 独立演示“首页→证据→建议→目标地址→数据更新→雷达/推荐变化” |

---

## 5. 逐日排期（对齐任务书 D1–D10）

| 时间 | 当天可勾选产出 | 当天验收 |
|---|---|---|
| D1 | 完成 `GuideStudyReader` + fixture/样例测试；确认 study/assessment/latestRun 三组字段；建立 `feat/web-guide` 开发骨架与样例复制 | 用样例解析出 57.5、1/3、2/3；确认字段无遗漏 |
| D2 | 前端 `DataCenter.vue` 首屏框架、`model.js`、`ScoreTrend.vue`、课程切换与竞态；后端 `LocalAssessmentGateway` 与 `/grades` 骨架 | 80→40 趋势、空数据/单点/满分缺失、切课旧响应不覆盖通过 |
| D3 | `GuideEvidenceAssembler`、`GuideCandidateRanker` 与单测；`HomeMetrics`/`UrgentTasks` 接入真实 home API | 57.5→47.5、三人样例（7701/7702/7703）、G/M/T/R 缺失归一化通过 |
| D4 | `GuideActionResolver`、`GuideRecommendationService` 规则路径、`migration-t62-c.sql`；前端 `GuideFocusCard`/反馈；雷达 `abilityRadarModel` + 面板下钻 | 目标地址正确、备选/不可用过滤、72.5 与 2/3 覆盖、先修/环测试通过 |
| D5 独立演示 | 串联“同课两人、同人前后”独立演示；自备 mock 数据跑完整计算与页面操作 | 不依赖 A/B 分支，验证 57.5→47.5 与目标地址/参数 |
| D6 | `GuideModelClient` + `AgenticClient` student-guide 分支 + 校验单测；`/refresh` + 轮询 + 异步 executor | 成功/超时/非法 JSON/虚构资源/跨课程/mock 标签通过 |
| D7 | 反馈/去重/疲劳/版本失效/降级完善；`CompositeAssessmentGateway` 外组 HTTP 解析与缓存测试；`StudentProfile.vue` 清理 | 24 小时/跳过/近 7 天规则、外组失败缓存、无旧推荐请求通过 |
| D8 分支验收 | 补齐全部前后端测试与 C01–C06 证据；执行 `npm test/build`、`mvn test`；整理 API 文档草稿 `T62-C-成绩与推荐接口.md` | 仅用 C 分支完整回归全绿；算法案例、成绩接口、首页演示可复现 |
| D9 合并验证 | 与 A/B 合并到集成环境，接入真实 `t62StudyV1`、`tower-run/latest`、路由分流、真实成绩源与模型 | 验证真实数据、推荐与反馈变化、真实来源标签、外组联调状态单列 |
| D10 交付 | 汇总 API 文档（字段/示例/错误/版本/联调结果）、验收记录、演示素材（C 负责 API 文档汇编） | 文档字段与实现一致；录制/源码核对完成 |

---

## 6. 依赖、风险与待联调确认

1. **外组（子项目三）协议**：`/api/v1/...` 为建议协议，真实地址/鉴权/分页/发布撤回规则/学生编号对照/测试账号需联调确认；确认后只改 `HttpAssessmentGateway` 配置/路径，页面与推荐继续使用内部字段。联调记录分“样例通过 / 本仓兼容接口通过 / 对方真实接口通过”。
2. **子项目一（B）**：`t62StudyV1` 的 `recentDrills`、`behavior` 字段名与 `graphVersion/evidenceVersion` 生成口径需对齐；C 读取时按联调样例容错，不依赖 B 新 Java 类。
3. **A 的路由**：A 合并前 C 独立从 `/data-center?courseId=1` 进入；A 合并后 `/profile → /data-center?tab=ability`、`/stats → tab=grades`、`/progress → tab=progress`，C 页面必须正确响应 `tab/taskNo`。
4. **模型密钥**：`ANTHROPIC_AUTH_TOKEN` 等只放环境变量；无密钥/`AGENTIC_MODE=mock` 时显示规则建议与“AI 暂不可用”，不能伪称 AI 分析。
5. **性能与首屏**：首页只用 `Promise.allSettled` 并行必要的三个请求；排行榜、画像成就等懒加载；模型不阻塞首屏（6 秒预算）。
6. **旧系统冲突回归**：保留 `RecommendationServiceImplTest`；不改教师端旧接口；`StudentProfile.vue` 不再并行生成旧推荐；`StatsController` 与 `DataCenter` 旧统计仅作为兼容参考，不混入新口径。

---

## 7. 完成定义（DoD）

- 代码：C 独占与新增文件全部落地，未越界修改公共文件；`migration-t62-c.sql` 可在隔离库幂等执行。
- 文档：`docs/03-产品方案/T62-C-成绩与推荐接口.md` 包含 5 个接口、字段、示例、错误码、版本与三组数据来源状态；本计划中的约定与实现一致。
- 测试：4.3 命令全绿；既有测试无回归；C01–C06 均有自动化或可复现手工证据。
- 联调：外组/B/A 未就绪时可按样例独立演示；合并后按联调结果更新文档状态与未决项。

---

## 8. 落实结果（2026-12-18，`feat/web-guide`）

已完成 C 模块端到端实现并在本地验证：

- 后端：新增 `student/guide` 包（`GuideRecommendationService`、`GuideEvidenceAssembler`、`GuideCandidateRanker`、`GuideActionResolver`、`GuideModelClient`、`LocalAssessmentGateway` / `HttpAssessmentGateway` / `CompositeAssessmentGateway`、`StudentGuideController` 等）；`AgenticClient` 仅新增 `student-guide` 提示词分支；新增 `migration-t62-c.sql`。为了不修改公共 `Application` 的 `@MapperScan`，C 包内新增 `config/GuideMapperConfig` 单独扫描 `student.guide.mapper`。
- 前端：新增 `src/student/guide/`（api/model/destinations/abilityRadarModel/useGuideData 与首页、趋势、推荐、到期任务、成绩、进度、成长组件）；重写 `DataCenter.vue` 为学生驾驶舱并支持 `tab/taskNo`、课程切换、竞态丢弃与分块降级；升级 `StudentAbilityMapPanel.vue`；`StudentProfile.vue` 移除旧推荐自动请求与入口。
- 文档：`docs/03-产品方案/T62-C-成绩与推荐接口.md` 已落地，字段与实现一致。
- 验证结果：
  - 前端：`npm test` 22 个测试文件、262 个测试全部通过（既有 219 + 新增 43）；`npm run build` 成功。
  - 后端：`AGENTIC_MODE=mock mvn -B -ntp test` 共 442 个测试，0 失败、0 错误、5 个既有 `DifyWorkflowLiveTest` 跳过（既有 404 + 新增 38）。
- 仍待联调：真实 `t62StudyV1` / A 的 `tower-run/latest` 路由与真实外组成绩地址、真实 DeepSeek 密钥由集成环境变量注入；未改动 A/B 文件与公共配置。
