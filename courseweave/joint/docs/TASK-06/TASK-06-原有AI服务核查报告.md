# TASK-06 原有 AI 服务核查报告

核查日期为 2026 年 12 月 28 日。依据为接手时的工作区、TASK-01 至 TASK-05 完成记录、后端有效配置项和 Web 调用点。工作区没有找到单独的 TASK-00 成果报告，未将早期推断当成实测证据。以下 Java 文件相对 `backend/src/main/java/com/smartcourse/backend`，视图相对 `frontend/src`。

## 运行基线和能确认的范围

- Spring Boot 4.1.0，Maven Wrapper，Java 编译目标 17，本机以 JDK 21 执行。JPA 与 MySQL 存储，测试使用 H2 和隔离 MySQL。Vue 3、Element Plus、Axios 和 fetch 构成 Web 端。
- `backend/src/main/resources/application.properties` 定义默认参数。从 backend 启动时，外部 `backend/config/application.properties` 已被 Git 忽略。核查只判断字段是否存在，未覆盖旧凭据。该文件原有 SiliconFlow 凭据和六个 Dify 工作流凭据，未发现 Chat App 的独立密钥。存在配置无法证明凭据仍有效。
- 原 `service/AiChatService.java` 通过 Java HttpClient 对 `https://api.siliconflow.cn/v1/chat/completions` 发起 Bearer 鉴权的 OpenAI 兼容请求。`ai.api-key`、`ai.base-url`、`ai.model` 可配置。公开默认模型为 `Pro/moonshotai/Kimi-K2.6`。读取 choices 的 message 或 SSE delta。无法仅凭默认值确定线上实际模型、可用额度或账户状态。
- 原 `service/DifyGatewayService.java` 默认基址 `http://localhost/v1`。Chat App 以 `/chat-messages` 阻塞请求发送 inputs、query、user、response_mode，在 query 中分隔系统要求和问题，读取 answer。工作流以独立应用凭据调用 `/workflows/run`，读取 data.outputs 中的 result、text、answer、output、json 或首个有效项。附件先传 `/files/upload`，再使用 upload_file_id。
- 本机存在 `D:/Dify/dify/docker`。仓库没有足以还原全部六个已发布工作流的 DSL。未打开 Dify 控制台、查询其数据库或访问真实服务。流程节点、内部提示词、LLM、知识库、文件变量是否必填、容器实时状态和线上结果未验证。现场应导出脱敏 DSL 再核对。

## 原调用入口

所有路径以 `/api` 开头。业务服务位于 service 目录，控制器位于 controller 目录。

| Web 入口 | 原始接口与控制器 | 原路径和副作用 |
|---|---|---|
| StudentAiAssistantView | POST /ai/chat 和 /ai/chat/stream，AiChatController | AiChatService 优先已配聊天应用，否则直连。返回 reply 或分片，未创建成绩 |
| GraphDraft | POST /ai/knowledge-graph-draft，AiController | AiKnowledgeGraphService 调 AiChatService，优先专用工作流。返回草稿，再由教师另行保存 |
| TeacherCourseCatalogView | POST /ai/course-catalog-draft，AiController | AiCourseCatalogService 调 AiChatService。服务仅返回草稿，原页面收到响应就追加目录 |
| AiPaperDialog | POST /papers/ai-generate，ExamPaperController | AiPaperGenerateService 选题后写试卷及题目关系，发布需另行操作 |
| ExistingRecommendation、StudentGradesView | POST /teacher/grades/student-recommendations、/grades/student-recommendations，TeacherGradeController、GradeController | AiLearningRecommendationService 组合成绩、作业和资料，原建议未作可靠分用户复用 |
| TeacherTaskSubmissionsView | POST /exam-attempts/{id}/ai-grade，QuestionController | AiExamGradingService 返回逐题建议。原页面会直接改本地评分 |
| 同一批改页 | POST /submissions/{id}/ai-grade，TaskController | AiHomeworkGradingService 处理正文、上传文件和工作流响应。原页面会直接改本地评分 |

## 六个工作流契约

每项均有对应 Java 调用、独立配置槽和 system_prompt。下表中配置名需加 `dify.` 前缀。六项均通过本机 HTTP 契约测试，真实 Dify 调用共 0 次。

| 配置名 | 输入 | 主要返回字段 |
|---|---|---|
| knowledge-graph-workflow-key | course_context | nodes、edges |
| course-catalog-workflow-key | catalog_context | nodes，每项含 code、parentCode、title、nodeType、knowledgePoints |
| paper-generate-workflow-key | paper_context | paperTitle、durationMinutes、questions |
| learning-recommendation-workflow-key | recommendation_context | summary、priority、weakPoints、resources、tasks、actions |
| exam-grading-workflow-key | grading_context | questions、overallComment |
| homework-grading-workflow-key | homework_context，图片用 homework_file，文档用 homework_file_word | score、comment、analysis、improvements，满分由平台取值 |

## 风险与处理

| 优先级 | 原状 | 本阶段处理 |
|---|---|---|
| P0 | 学生聊天流失败自动回退普通聊天，带 question 路由可能自动发送 | 删除自动补发。路由只预填。进入、切换和刷新只读取数据 |
| P0 | 推荐上下文读取底层成绩和个人资料，存在带入未发布分数及身份信息的风险 | 复用 GradebookService.studentRelease、KnowledgeMasteryService 和 VideoInsights，限制为一人一班，资源按可见性筛选 |
| P0 | 批改超分自动截成满分，教师编辑内容可能被覆盖，历史题库可能改变 | 无效建议整份拒绝。优先读取考试快照。建议分与教师输入分开，采用和保存分两步 |
| P1 | 原选题会略过重复或无效题，事务包含网络等待 | 先筛候选再校验全卷，短事务内重新读权属、标签并保存 |
| P1 | 旧通用接口写入占位结果，实际资源识别依赖标题匹配 | /ai/review、/ai/recommendations、/ai/knowledge-extract 权限核对后返回业务码 501，不再插入假成功。TeacherResourcesView 明示按标题匹配 |
| P1 | 日志、错误原文和未处理富文本有泄漏风险，Axios 默认 30 秒短于工作流 | 统一错误、纯文本渲染和生成请求专用超时。保留 /ai/results/{id} 查询旧结果，禁止以通用入口读取新建议 |

本次接手版本的成绩页已经由按钮触发生成。未发现启动、健康检查或定时任务需要调用模型。新版本用单独的 GET 查询已有建议，测试覆盖刷新与跨用户读取。
