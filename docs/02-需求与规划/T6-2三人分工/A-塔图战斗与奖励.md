# A 组员任务书 · 塔图、战斗与奖励

**范围与依据**　只做 Web 学生端及其后端支持，保留教师现有流程。基线为 smart-lesson 的 `main` 提交 `c90a0d7`。所有拟增功能、天数和分值都是本轮开发建议，外组真实路径须与对方核对。

### A 的独立开工卡

- 拉取 `main` 后，从该分支新建 `feat/web-tower`。第一项测试把 `study`、`latestRun` 输入 A 自己的读档与建图函数。浏览器从 `/tower-map?courseId=1` 进入，选择 R7/N4。
- 测试中让 `t62DrillV1` 的本地替身依次返回 D9、1/3、其他学生、其他节点、空值。A 自己保存装备、出牌和奖励状态。只在自己模块校验返回地址，测试中直接把查询串传给塔图。
- 单独演示“选打法 → 进入关卡 → 用盾 → 暂停恢复 → 战斗结算 → 领取奖励”。即使拿掉 B、C 两份代码，也能用本地题包跑完。最终联合验收才把 D9 换成真实专项结果。

### 个人排期

按三人各自负责一条完整功能线、每天一个工作日估算，有效开发 8 天，另留 2 天联调与提交。没有串行的准备期。若某条线提前完成，直接按自己的清单补异常测试和录制片段。

| 时间 | A　塔局 |
| --- | --- |
| D1 | 用样例载入 R7/N4，验证带盾、无盾两种状态，查现有守卫 |
| D2 | 完成登录选课分流、读档、恢复旧局 |
| D3–D4 | 做服务端路线、诊断、回合判题，验证地图和可走边一致 |
| D5 独立演示 | 注入训练记录，做一次真实备战、战斗和领奖 |
| D6–D7 | 打法组合、幂等、旧局兼容、断网恢复 |
| D8 分支验收 | 只用 A 分支做完整回归，留塔局接口与战斗演示 |
| D9 合并验证 | 在集成分支合并三个已自测分支，查存档和奖励 |
| D10 交付 | 源码打包、重建和启动说明 |

### 开工前统一的数据与接口

路径简写 `F = frontend/src`，`J = backend/src/main/java/com/neu/CoursePlatform`，`R = backend/src/main/resources`。沿用 Vue 3、Vue Router、Element Plus、Axios 和 `F/utils/echarts.js` 已注册的折线图、关系图和雷达图。后端沿用 Java 17、Spring Boot、MyBatis-Plus、现有 HttpSession 和数据库。开发先跑隔离测试，集成时使用独立的 PostgreSQL 或校方兼容库，保留现有数据。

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

### 旧系统冲突和修复顺序

**核查范围**　按截图和仓库 `docs/03-产品方案/` 的三份 T6 原件逐项对照。先在 `c90a0d7` 上跑基线。Web 12 个测试文件共 219 项通过，生产构建成功，有资源及入口体积两类警告。后端 `mvn test` 共 404 项，399 通过，5 项 `DifyWorkflowLiveTest` 跳过。浏览器用了当前生产构建和模拟接口，尚未接入真实课程库、其他两组服务或在线模型。旧归档中已标为修复的条目只列回归，不直接当作现存缺陷。

| 优先级与归属 | 本次核查的证据 | 本轮处理和完成判断 |
|---|---|---|
| 必修 A01 | 浏览器打开 `/dashboard`、`/profile`、`/wrong-book` 分别带 `room=start/rest/shop` 落到同一张塔图。`TowerMap.vue` 未读取 `room` | 拆开首页、画像、错题入口，兼容各旧链接。登录、选课、刷新、回退逐一验证 |
| 必修 A02 | `TowerMap.vue` 的 `routeEdges` 按屏幕横向距离连线。`TowerRunServiceImpl.planNodes` 实际走模板，按掌握度与重要度截取最多 8 点。`aiPlannedNodes` 没在这条路径调用 | 全图与本局共用知识点 ID。服务端提供真实可走边，旧局按解锁关系恢复。取消靠近就连线的逻辑 |
| 必修 A03 | `normalizeStatus` 把掌握与通关混在一起。模拟空掌握记录时显示 0%。诊断绑定方法可返回 Boss，`updateCurrentNode` 会把未做的辅助房也纳入候选 | 拆分两个状态。加入“全对只跳匹配精英”“打完 Boss 尚有商店”“旧关复习不改存档”回归 |
| 必修 A04 | `BattleRoom.vue` 可能在敌方 HP 清零时提前结束，后端 `answersForQuestionPack` 补齐未答题。`questionDto` 下发 `answer`。`FloorView.vue` 将提交、领奖加载、报告轮询放在同一错误链 | 服务端判题，完整题包结算，战报与奖励分开重试。刷新、断网、双击不多给奖励 |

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
