# TASK-06 完成报告

## 结论

已实现统一提供方、七类 AI 业务适配、附件解析、建议复用和教师确认。普通教学功能在四种环境下均能独立运行。后端 528 项、前端 239 项通过。鸿蒙目录无本阶段改动。未提交 Git、未更换数据库、未更改 Dify 容器或云账单设置。

Google 官方 gemini-3.1-flash-lite 单次短文本请求认证成功，HTTP 200，2959 毫秒，输入 6、输出 2、总计 8 Token。严格回显 OK 比较未通过。返回文本未记录，原因未知，未重试。六类 Dify 与 SiliconFlow 保留配置和调用路径，真实请求均为 0。没有将本地样例标为真实模型效果。

**可以进入 TASK-07 的本地实现和离线测试。** 真实评分精度、复杂文件、多模态与生产成本控制需要在另行批准的真实验证中评估。没有开展四维评分、批量批改或整班云端分析。

## 决策与兼容性

- 采用现有 Java HttpClient 和 Jackson。新增 Apache PDFBox 2.0.35 与 poi-scratchpad 5.3.0，继续使用已有 poi-ooxml 5.3.0。未新增前端依赖、数据表或独立生产服务。
- 已设置当前 Windows 用户的 GEMINI_API_KEY。新 Gemini profile 需明确启用，普通部署保留 LEGACY 路由。可用 [Gemini 配置说明](TASK-06-Gemini配置说明.md) 中的 Start 命令启动。
- 成绩、视频与规则组卷仍由原模块处理。批改建议保存在 ai_result，必须主动采用并走原评分、发布流程。原通用三条占位写入返回 501。旧客户端若依赖占位成功状态需要改用专用接口。旧 Dify 若输出缺字段或超分会被拒绝。
- 当前限额与并发去重按单个后端进程执行，重启会重置计数。工作流内部模型和用量不能仅靠平台配置确认。密钥保存在用户环境中，同一账号下的其他进程有读取能力。演示上线前建议轮换对话中提供的凭据。
- 文件验证侧重数字正文，Word 页数依赖文档元数据。图表、嵌入对象、扫描件的语义完整性仍需教师检查。主动中止网页不能保证上游撤销已接受的请求。

## 54 项验收

已通过表示相应代码或本机证据成立。Dify 和 SiliconFlow 的兼容性按本地协议验证判定。第 47 项按更严格的短文本精确匹配要求保守标为部分通过。具体场景见 [测试记录](TASK-06-测试与验收记录.md)。

| 核查项 | 状态 | 证据与范围 |
|---|---|---|
| 01. 完成原有 AI 服务专项核查。 | 已通过 | 原有AI服务核查报告记录调用入口和风险 |
| 02. 完成六类 Dify 工作流代码核查。 | 已通过 | 六个配置槽、系统提示、输入变量、输出提取方式均已核对 |
| 03. 区分真实 AI 接口和原有占位接口。 | 已通过 | 通用占位写入改为 501，原专用能力可用 |
| 04. 原有 Dify 调用能力得到保留。 | 已通过 | 本机协议验证聊天、六工作流和上传，线上配置未复验 |
| 05. 原有 SiliconFlow 调用能力得到保留。 | 已通过 | 保留旧配置、普通与流式请求，真实服务未调用 |
| 06. Gemini Provider 实际实现。 | 已通过 | DirectModelClient 实现文本、流、结构化及附件输入 |
| 07. Gemini 使用官方 API。 | 已通过 | 官方地址固定，真实 HTTP 200 |
| 08. Gemini 模型名称可配置。 | 已通过 | GEMINI_MODEL 与业务 model 可覆盖 |
| 09. API Key 完成安全本地配置。 | 已通过 | Windows 用户级变量已写入，读回确认，官方接受认证 |
| 10. 后续启动项目不需要重复输入密钥。 | 已通过 | Gemini.ps1 可从当前用户环境补读，换终端不必重新输入 |
| 11. Git 跟踪文件中没有新增真实密钥。 | 已通过 | 跟踪文件、Git 差异和新增源码扫描 0 命中 |
| 12. 构建产物中没有新增真实密钥。 | 已通过 | JAR 解包、classes 与 dist 0 命中 |
| 13. 日志中没有完整密钥。 | 已通过 | 测试日志 0 命中，异常注入测试通过 |
| 14. 统一 AI 服务调用架构实际可用。 | 已通过 | 七类业务经过 AiRouter |
| 15. 支持全局 Provider 切换。 | 已通过 | AI_PROVIDER 和配置属性生效 |
| 16. 支持按照业务单独选择 Provider。 | 已通过 | 场景覆盖测试通过 |
| 17. 支持完全关闭 AI 服务。 | 已通过 | DISABLED 与 ai.enabled 总开关 |
| 18. AI 服务关闭时普通教学功能正常。 | 已通过 | 隔离端口 18091 全部普通流程可用 |
| 19. 支持普通聊天调用。 | 已通过 | 本机聊天及官方短文本均返回非空文本 |
| 20. 支持原有 SSE 流式聊天接口。 | 已通过 | SSE 中文分片、终止事件和浏览器渲染通过 |
| 21. 支持结构化 JSON 输出。 | 已通过 | Google Schema 请求与本地业务 JSON 解析已验证 |
| 22. 支持模型返回结果业务校验。 | 已通过 | AiOutput 与领域服务分别校验 |
| 23. 完成知识图谱草稿适配。 | 已通过 | 图谱草稿、循环与外部节点检查 |
| 24. 完成课程目录草稿适配。 | 已通过 | 目录预览和取消，浏览器记录目录写入为零 |
| 25. 完成 AI 智能组卷适配。 | 已通过 | 候选过滤、硬条件校验后保存试卷 20，未自动发布 |
| 26. 保持规则自动组卷独立可用。 | 已通过 | 四种环境下规则选题通过 |
| 27. 完成学习推荐适配。 | 已通过 | 已发布成绩、节点、视频及可见资源，按人按班复用 |
| 28. 完成考试主观题建议适配。 | 已通过 | 冻结试卷的主观题由教师确认，重复建议复用 |
| 29. 完成作业评分建议适配。 | 已通过 | 正文、真实本地附件处理及范围说明 |
| 30. 保留已有 Dify 作业附件处理能力。 | 已通过 | 本机 Dify 文件上传及图片和文档变量通过 |
| 31. 完成 Gemini 文档输入适配基础。 | 已通过 | 本地解析 PDF 和 Word、模拟 inlineData 图片，原生扫描件未实传 |
| 32. AI 返回结果不会自动发布正式成绩。 | 已通过 | 作业和答卷生成前后正式评分不变 |
| 33. 教师人工批改能力正常。 | 已通过 | 人工评分和发布由原流程完成 |
| 34. 不存在页面刷新自动调用计费模型。 | 已通过 | 监测刷新、路由预填、重新挂载均未自动生成 |
| 35. 不存在服务启动自动调用计费模型。 | 已通过 | 四个进程启动无外部探测，手动入口默认关闭 |
| 36. 不存在默认跨模型自动重试。 | 已通过 | 失败路径仅一次，不跨提供方切换 |
| 37. 用户重复点击具备防重复处理。 | 已通过 | 前端忙状态和同一用户后端并发保护 |
| 38. AI 调用具备合理的次数限制。 | 已通过 | 用户频次与当日上限可配置，进程级统计 |
| 39. AI 业务具备合理的 Token 限制。 | 已通过 | 分场景设置上下文与输出上限，Dify 工作流内部由部署控制 |
| 40. 具有模型调用用量记录。 | 已通过 | 记录请求场景、耗时、状态和可用用量 |
| 41. HTTP 错误和超时处理完善。 | 已通过 | 本机 400、401、403、404、429、500、503、超时与中断 |
| 42. 学生和教师数据权限正确。 | 已通过 | 学生跨人 403、教师跨班 404、通用结果禁止旁路 |
| 43. 模型输出不会被直接无条件信任。 | 已通过 | 字段、对象归属、题号、分数和图关系检查 |
| 44. 实际 Gemini 请求总次数不超过 1 次。 | 已通过 | 官方短文本 1 次，未重试 |
| 45. 真实 Dify 请求次数为 0。 | 已通过 | 真实 Dify 0 次 |
| 46. 真实 SiliconFlow 请求次数为 0。 | 已通过 | 真实 SiliconFlow 0 次 |
| 47. 完成普通文本真实连通性验证或记录实际失败原因。 | 部分通过 | 官方 HTTP 200 和非空文本解析通过，但严格 OK 比较失败，未重试 |
| 48. 完成核心模型本地 Mock 测试。 | 已通过 | DirectModelClientTest 40 项通过，另有业务测试及 Web 测试 |
| 49. 完成前序任务必要回归测试。 | 已通过 | 四种环境各 22 项，目录与知识点以读取和对象关联检查为主 |
| 50. 前后端构建完成实际验证。 | 已通过 | Maven package、Vue 类型、构建、Vitest 全通过 |
| 51. 页面保持统一、美观、专业。 | 已通过 | Edge 三种分辨率，建议分独立采用、对话可停止、目录可预览 |
| 52. 鸿蒙端完全未修改。 | 已通过 | 鸿蒙目录未改动 |
| 53. 所有必要接口说明文档完整。 | 已通过 | 六份交付文档和四张本机截图 |
| 54. 可以继续进行 TASK-07 四维批改开发。 | 已通过 | 具备本地开发和模拟测试前提，正式使用前需另做授权的真实样本评测 |

## 文件清单

按阶段开始时的文件摘要与完成时比较，列出后端、Web 和测试变化。仅本阶段新增的脚本和文档另外列示。未回滚既有未提交内容。

| 文件 | 变化 |
|---|---|
| [pom.xml](../../backend/pom.xml) | 修改 |
| [Gemini.ps1](../../backend/scripts/Gemini.ps1) | 新增 |
| [GlobalExceptionHandler.java](../../backend/src/main/java/com/smartcourse/backend/common/GlobalExceptionHandler.java) | 修改 |
| [AiChatController.java](../../backend/src/main/java/com/smartcourse/backend/controller/AiChatController.java) | 修改 |
| [AiController.java](../../backend/src/main/java/com/smartcourse/backend/controller/AiController.java) | 修改 |
| [GradeController.java](../../backend/src/main/java/com/smartcourse/backend/controller/GradeController.java) | 修改 |
| [QuestionController.java](../../backend/src/main/java/com/smartcourse/backend/controller/QuestionController.java) | 修改 |
| [TaskController.java](../../backend/src/main/java/com/smartcourse/backend/controller/TaskController.java) | 修改 |
| [TeacherGradeController.java](../../backend/src/main/java/com/smartcourse/backend/controller/TeacherGradeController.java) | 修改 |
| [AiResultRepository.java](../../backend/src/main/java/com/smartcourse/backend/repository/AiResultRepository.java) | 修改 |
| [AiChatService.java](../../backend/src/main/java/com/smartcourse/backend/service/AiChatService.java) | 修改 |
| [AiCourseCatalogService.java](../../backend/src/main/java/com/smartcourse/backend/service/AiCourseCatalogService.java) | 修改 |
| [AiDocuments.java](../../backend/src/main/java/com/smartcourse/backend/service/AiDocuments.java) | 新增 |
| [AiErrors.java](../../backend/src/main/java/com/smartcourse/backend/service/AiErrors.java) | 新增 |
| [AiExamGradingService.java](../../backend/src/main/java/com/smartcourse/backend/service/AiExamGradingService.java) | 修改 |
| [AiHomeworkGradingService.java](../../backend/src/main/java/com/smartcourse/backend/service/AiHomeworkGradingService.java) | 修改 |
| [AiKnowledgeGraphService.java](../../backend/src/main/java/com/smartcourse/backend/service/AiKnowledgeGraphService.java) | 修改 |
| [AiLearningRecommendationService.java](../../backend/src/main/java/com/smartcourse/backend/service/AiLearningRecommendationService.java) | 修改 |
| [AiOutput.java](../../backend/src/main/java/com/smartcourse/backend/service/AiOutput.java) | 新增 |
| [AiPaperGenerateService.java](../../backend/src/main/java/com/smartcourse/backend/service/AiPaperGenerateService.java) | 修改 |
| [AiRouter.java](../../backend/src/main/java/com/smartcourse/backend/service/AiRouter.java) | 新增 |
| [AiScene.java](../../backend/src/main/java/com/smartcourse/backend/service/AiScene.java) | 新增 |
| [AiSuggestions.java](../../backend/src/main/java/com/smartcourse/backend/service/AiSuggestions.java) | 新增 |
| [DifyGatewayService.java](../../backend/src/main/java/com/smartcourse/backend/service/DifyGatewayService.java) | 修改 |
| [DirectModelClient.java](../../backend/src/main/java/com/smartcourse/backend/service/DirectModelClient.java) | 新增 |
| [application-gemini.properties](../../backend/src/main/resources/application-gemini.properties) | 新增 |
| [application.properties](../../backend/src/main/resources/application.properties) | 修改 |
| [ControllerBranchCoverageTest.java](../../backend/src/test/java/com/smartcourse/backend/controller/ControllerBranchCoverageTest.java) | 修改 |
| [PlatformServiceControllerTest.java](../../backend/src/test/java/com/smartcourse/backend/controller/PlatformServiceControllerTest.java) | 修改 |
| [AiChatServiceTest.java](../../backend/src/test/java/com/smartcourse/backend/service/AiChatServiceTest.java) | 修改 |
| [AiExamGradingServiceTest.java](../../backend/src/test/java/com/smartcourse/backend/service/AiExamGradingServiceTest.java) | 修改 |
| [AiHomeworkGradingServiceTest.java](../../backend/src/test/java/com/smartcourse/backend/service/AiHomeworkGradingServiceTest.java) | 修改 |
| [AiLearningRecommendationServiceTest.java](../../backend/src/test/java/com/smartcourse/backend/service/AiLearningRecommendationServiceTest.java) | 修改 |
| [AiPaperGenerateServiceTest.java](../../backend/src/test/java/com/smartcourse/backend/service/AiPaperGenerateServiceTest.java) | 修改 |
| [DirectModelClientTest.java](../../backend/src/test/java/com/smartcourse/backend/service/DirectModelClientTest.java) | 新增 |
| [GeminiSmoke.java](../../backend/src/test/java/com/smartcourse/backend/service/GeminiSmoke.java) | 新增 |
| [TestAiRouter.java](../../backend/src/test/java/com/smartcourse/backend/service/TestAiRouter.java) | 新增 |
| [application-test.properties](../../backend/src/test/resources/application-test.properties) | 修改 |
| [TASK-06-API接口文档.md](../../docs/TASK-06/TASK-06-API接口文档.md) | 新增 |
| [TASK-06-Gemini配置说明.md](../../docs/TASK-06/TASK-06-Gemini配置说明.md) | 新增 |
| [TASK-06-原有AI服务核查报告.md](../../docs/TASK-06/TASK-06-原有AI服务核查报告.md) | 新增 |
| [TASK-06-完成报告.md](../../docs/TASK-06/TASK-06-完成报告.md) | 新增 |
| [TASK-06-测试与验收记录.md](../../docs/TASK-06/TASK-06-测试与验收记录.md) | 新增 |
| [TASK-06-统一AI服务架构.md](../../docs/TASK-06/TASK-06-统一AI服务架构.md) | 新增 |
| [advice-1536.png](../../docs/TASK-06/screenshots/advice-1536.png) | 新增 |
| [catalog-1366.png](../../docs/TASK-06/screenshots/catalog-1366.png) | 新增 |
| [chat-1366.png](../../docs/TASK-06/screenshots/chat-1366.png) | 新增 |
| [teacher-1536.png](../../docs/TASK-06/screenshots/teacher-1536.png) | 新增 |
| [ai.ts](../../frontend/src/api/ai.ts) | 修改 |
| [courses.ts](../../frontend/src/api/courses.ts) | 修改 |
| [exams.ts](../../frontend/src/api/exams.ts) | 修改 |
| [grades.ts](../../frontend/src/api/grades.ts) | 修改 |
| [knowledge.ts](../../frontend/src/api/knowledge.ts) | 修改 |
| [papers.ts](../../frontend/src/api/papers.ts) | 修改 |
| [tasks.ts](../../frontend/src/api/tasks.ts) | 修改 |
| [teacherGrades.ts](../../frontend/src/api/teacherGrades.ts) | 修改 |
| [ExistingRecommendation.vue](../../frontend/src/components/grades/ExistingRecommendation.vue) | 修改 |
| [useRecommendation.ts](../../frontend/src/components/grades/useRecommendation.ts) | 新增 |
| [AiPaperDialog.vue](../../frontend/src/components/teacher/AiPaperDialog.vue) | 修改 |
| [GraphDraft.vue](../../frontend/src/components/teacher/knowledge/GraphDraft.vue) | 修改 |
| [StudentAiAssistantView.vue](../../frontend/src/views/student/StudentAiAssistantView.vue) | 修改 |
| [StudentGradesView.vue](../../frontend/src/views/student/StudentGradesView.vue) | 修改 |
| [TeacherCourseCatalogView.vue](../../frontend/src/views/teacher/TeacherCourseCatalogView.vue) | 修改 |
| [TeacherResourcesView.vue](../../frontend/src/views/teacher/TeacherResourcesView.vue) | 修改 |
| [TeacherTaskSubmissionsView.vue](../../frontend/src/views/teacher/TeacherTaskSubmissionsView.vue) | 修改 |
| [aiSafety.test.ts](../../frontend/tests/aiSafety.test.ts) | 新增 |
| [apiCoreWrappers.test.ts](../../frontend/tests/apiCoreWrappers.test.ts) | 修改 |
| [apiExplicitExpansion.test.ts](../../frontend/tests/apiExplicitExpansion.test.ts) | 修改 |
| [studentScores.test.ts](../../frontend/tests/studentScores.test.ts) | 修改 |

## 文档索引

[原有服务核查](TASK-06-原有AI服务核查报告.md) · [统一架构](TASK-06-统一AI服务架构.md) · [Gemini 配置](TASK-06-Gemini配置说明.md) · [API 接口](TASK-06-API接口文档.md) · [测试与验收记录](TASK-06-测试与验收记录.md)
