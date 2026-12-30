# TASK-07 批改与反馈完成报告

## 结论

已在现有 Python 单课程、多教学班中接入教师评阅和学生反馈。报告、考试、批次、正式成绩发布及更正经过本地业务验证。真实 Gemini 简答 7/10 通过，真实报告返回未通过校验，未生成有效建议。两次真实调用额度已用完。Dify 平台未实际导入。因此可以准备下一阶段的本地集成验收，暂不能将外部模型与工作流视为验收通过。本次停止在 TASK-07。

## 接手时的不足和本次改动

|原有情况|处理结果|
|---|---|
|作业服务以总分、简短分析和评语为主，未形成可编辑的四维量规与对应的原文证据|新增任务量规、后端加权、点击定位、教师分与模型分分列及公开开关|
|主观题原先主要给逐题分数，缺少有上限的分点依据和独立复核记录|读取发布试卷，按 questionId 与得分点校验，真空答本地处理，不对客观题重复收费|
|附件已有读取能力，但教师难以定位 Word 表格、段落和 PDF 页，扫描资料可能只有部分正文|复用本地提取，增设分块、原文校验和不完整材料转人工。支持文字、PDF、DOCX、二进制 DOC|
|建议与成绩的版本、撤回采纳和批次进度信息不足|按提交、附件、评分要求、模型和版本保留历史，通过乐观版本和任务锁确认，批量预检和取消均独立于成绩发布|
|学生点击重新提交后按钮仍锁定|单独维护编辑状态，支持取消或替换提交。替换后旧建议只留历史|

## 关键实现

- 后端 GradingRules 负责结构校验、分点与加权，AiDocuments 负责提取，GradingEngine 复用 AiRouter 和 TASK-06 的调用限制。GradingDesk 读取任务与版本并处理复核，ReviewLedger 使用追加事件，GradingResults 只向学生扩展已发布结果。GradingBatch 采用单线程有界队列，GradingController 对接已有评分事务。
- Web 教师任务发布页加入量规。提交列表内加入原文和评阅双栏、维度编辑、依据定位、反馈和历史、逐题采用、批次和统计导出。学生成绩详情显示本人已公开的反馈，视频复习走原学习播放器。
- 评分与教学资源均使用已有课程目录。报告的覆盖情况与 TASK-04 考试掌握度分开，教师确认结果依原发布服务进入正式成绩。导出只包含已确认或已发布结果。
- 第三方集成沿用原体系。旧 Dify 使用场景级兼容开关，未替换密钥或变动已发布工作流。禁止未确认发布、静态分析不执行学生代码。

## 数据库与一致性

没有新增表、字段、迁移脚本或依赖。沿用 ai_result，targetType 为 REVIEW7_ 加任务 ID，targetId 为本任务提交 ID 或答卷 ID，任务级事件使用任务 ID。结果类型为 ADVICE7_ 前缀及 RUBRIC、SUGGESTED、DRAFT、REJECTED、FAILED、CONFIRMED、BATCH。记录包含班级、学生、教师、时间、提交摘要、量规快照、版本和可用的模型计量。通用 AI 查询入口拒绝直接读取评阅事件。

写建议不写任务分。教师确认时在事务内锁定任务并重新核对 revision，复用原 TaskSubmission 或 ExamAttempt 评分入口。发布后由 GradeItem 提供分数，调整进入原更正流程。模型请求期间不持有任务写锁。对批改中发生的重新提交和过期复核请求返回冲突。进程内防重和批量队列适用于当前单实例部署，未实现多节点分布式调度。

## 交付及复查

- [四维评分规则](TASK-07-四维评分规则.md)
- [智能批改与反馈 API](TASK-07-智能批改API接口文档.md)
- [Dify 状态、节点与导入方法](TASK-07-Dify工作流说明.md)
- [70 项测试、65 项验收与截图索引](TASK-07-测试与验收记录.md)
- [原创 PDF](samples/Python数据清洗实验报告.pdf) · [DOCX](samples/Python数据清洗实验报告.docx) · [DOC](samples/Python基础实验报告.doc) · [简答题](samples/Python简答题测试样例.md) · [核对说明](samples/四维评分预期核对说明.md)

## 真实验证与限制

|项目|结果|
|---|---|
|Gemini|2 次合计 2793 Token。真实简答识别适用场景缺失。真实报告计量 2052 Token，业务校验失败，未采纳、未重试。未保留原始返回，不推测具体字段。新 schema 和错误细分仅本地复验|
|Dify|配置入口 http://localhost/apps，Docker 引擎不可用。无法确认工作空间内旧应用实际状态。两套 0.4.0 DSL 已完成本地解析和代码节点验证，未导入、未发布、未调用真实平台|
|测试|后端 566 项、Web 245 项通过。浏览器采用本地模拟网关，实际上传、入库、班级权限、评分及发布均走真实业务代码。区分测试入口与真实外部调用，详见验收记录|
|附件|不支持 OCR、宏执行、公式语义识别或 Word 原版式重建。遇到图像、不可完整解析或超长文字需人工处理。原文引用要求严格，轻微改写也可能被拦截|
|学生公开|教师须复核公开的评语和建议。考试不公开模型分析、参考答案及内部得分点文本，仅给与教师确认分一致的匿名得分点分值。不可见的参考答案仍要求教师避免在手写评语中透露|
|运行范围|单机批次重启后可查历史，不自动续跑。未对大规模多实例并发或生产环境做压测。无真实费用账单信息|

不改鸿蒙端，未压缩项目、录制视频或进入 TASK-08。后续复验应在独立授权预算下验证真实报告，通过已有工作空间验证两个 DSL 的导入及插件兼容性。

## 本阶段变更文件

与接手时的工作区内容摘要对比，业务源码与测试变更如下。另有当前目录内的文档、样例和截图。

- [AiController.java](../../backend/src/main/java/com/smartcourse/backend/controller/AiController.java)
- [GradingController.java](../../backend/src/main/java/com/smartcourse/backend/controller/GradingController.java)（新增）
- [QuestionController.java](../../backend/src/main/java/com/smartcourse/backend/controller/QuestionController.java)
- [TaskController.java](../../backend/src/main/java/com/smartcourse/backend/controller/TaskController.java)
- [ApiRequests.java](../../backend/src/main/java/com/smartcourse/backend/dto/ApiRequests.java)
- [AiResultRepository.java](../../backend/src/main/java/com/smartcourse/backend/repository/AiResultRepository.java)
- [AiDocuments.java](../../backend/src/main/java/com/smartcourse/backend/service/AiDocuments.java)
- [AiRouter.java](../../backend/src/main/java/com/smartcourse/backend/service/AiRouter.java)
- [AiScene.java](../../backend/src/main/java/com/smartcourse/backend/service/AiScene.java)
- [GradeWorkbook.java](../../backend/src/main/java/com/smartcourse/backend/service/GradeWorkbook.java)
- [GradingBatch.java](../../backend/src/main/java/com/smartcourse/backend/service/GradingBatch.java)（新增）
- [GradingDesk.java](../../backend/src/main/java/com/smartcourse/backend/service/GradingDesk.java)（新增）
- [GradingEngine.java](../../backend/src/main/java/com/smartcourse/backend/service/GradingEngine.java)（新增）
- [GradingResults.java](../../backend/src/main/java/com/smartcourse/backend/service/GradingResults.java)（新增）
- [GradingRules.java](../../backend/src/main/java/com/smartcourse/backend/service/GradingRules.java)（新增）
- [ReviewLedger.java](../../backend/src/main/java/com/smartcourse/backend/service/ReviewLedger.java)（新增）
- [GradingRulesTest.java](../../backend/src/test/java/com/smartcourse/backend/service/GradingRulesTest.java)（新增）
- [GradingSmoke.java](../../backend/src/test/java/com/smartcourse/backend/service/GradingSmoke.java)（新增）
- [ReviewLedgerIntegrationTest.java](../../backend/src/test/java/com/smartcourse/backend/service/ReviewLedgerIntegrationTest.java)（新增）
- [grading.ts](../../frontend/src/api/grading.ts)（新增）
- [tasks.ts](../../frontend/src/api/tasks.ts)
- [PublishedReview.vue](../../frontend/src/components/student/PublishedReview.vue)（新增）
- [GradingRubric.vue](../../frontend/src/components/teacher/GradingRubric.vue)（新增）
- [ReportReview.vue](../../frontend/src/components/teacher/ReportReview.vue)（新增）
- [ReviewBatch.vue](../../frontend/src/components/teacher/ReviewBatch.vue)（新增）
- [ReviewTools.vue](../../frontend/src/components/teacher/ReviewTools.vue)（新增）
- [StudyPlayer.vue](../../frontend/src/components/video/StudyPlayer.vue)
- [StudentGradesView.vue](../../frontend/src/views/student/StudentGradesView.vue)
- [StudentResourcesView.vue](../../frontend/src/views/student/StudentResourcesView.vue)
- [StudentTaskDetailView.vue](../../frontend/src/views/student/StudentTaskDetailView.vue)
- [TeacherTaskSubmissionsView.vue](../../frontend/src/views/teacher/TeacherTaskSubmissionsView.vue)
- [TeacherTasksView.vue](../../frontend/src/views/teacher/TeacherTasksView.vue)
- [grading.test.ts](../../frontend/tests/grading.test.ts)（新增）
