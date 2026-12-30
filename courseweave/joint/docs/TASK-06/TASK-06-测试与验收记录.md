# TASK-06 测试与验收记录

2026 年 12 月 28 日，本机 Windows，JDK 21 执行 Maven Wrapper，目标 Java 17。Web 使用现有 node_modules。单测使用 H2 和 HTTP 回环服务器，应用回归使用已核对数据目录的 MySQL 8.0.41 隔离实例。未导入真实班级，未改动业务数据库。

## 真实请求台账

| 项目 | 实测结果 |
|---|---|
| 发送程序 | backend/scripts/Gemini.ps1 的 Once 模式 → 测试目录 GeminiSmoke.main → 正式 DirectModelClient.generate |
| 目标 | Google 官方 generativelanguage.googleapis.com，gemini-3.1-flash-lite，非流式 generateContent |
| 唯一输入 | 请只回复 OK。 |
| 参数 | 单轮、空系统提示、无工具、无附件，MINIMAL，maxOutputTokens 64，超时 40 秒 |
| 授权与 HTTP | 通过。HTTP 200，耗时 2959 ms，解析到非空短文本 |
| 严格回显检查 | **未通过**。去除首尾空白后未与 OK 完全相等。测试只记录布尔值，没有保存返回原文，无法确定具体差异。没有再次请求 |
| 用量 | 输入 6，候选输出 2，合计 8 Token。思考用量与实际费用未提供，不能据此判断是否免费 |
| 次数 | Gemini 1，重试 0，真实 Dify 0，真实 SiliconFlow 0，真实文件上传 0，其他真实业务生成 0 |

执行顺序为本地构建与模拟验证、四环境与浏览器回归、确认凭据和启动器、关闭隔离环境、仅一次 Once。执行前创建本地一次性标志，禁用连接和方法重试、重定向、代理与供应商切换。连通性和指定文本一致性分别判定。**禁止为本阶段再次调用真实 API。**

所有七类实际教学场景均使用本机模拟返回。云端流式、JSON Schema 实际遵循情况、评分质量、真实 Dify 应用、SiliconFlow、复杂图表、OCR 与真实多模态文件尚未验证。任何新增真实验证都需另行授权和预算。

## 构建与测试

```powershell
Set-Location backend
.\mvnw.cmd -o test-compile
.\mvnw.cmd -o "-Dtest=Ai*Test,ControllerBranchCoverageTest,PlatformServiceControllerTest,Dify*Test" test
.\mvnw.cmd -o package
.\scripts\Gemini.ps1 -Mode Check
Set-Location ../frontend
node node_modules/vue-tsc/bin/vue-tsc.js -b
npm.cmd run build
npm.cmd run test
```

首次解析 PDFBox、POI 新依赖时使用联网 Maven，依赖就绪后离线构建。Check 不发请求。唯一一次真实运行另由 `.\scripts\Gemini.ps1 -Mode Once` 执行，不在上面的可重复测试步骤内。

| 验证 | 最终结果 |
|---|---|
| Maven package | BUILD SUCCESS，528 项，失败 0，异常 0，跳过 0 |
| DirectModelClientTest | 40 项，通过。真实 Java HttpClient 访问 127.0.0.1 动态端口，检查请求路径、JSON、附件与流 |
| Vue 类型检查和生产构建 | 两项退出码均为 0 |
| Vitest | 25 个文件，239 项通过。测试环境有 jsdom 跨文档导航提示，无失败 |
| Edge 无头浏览器 | 1366×768、1536×864、1920×1080。检查教师批改、学生建议与聊天，另查 1366 的目录预览。最终检查未发现 JS、请求或页面横向溢出问题 |

接手时已有大量未提交工作，按阶段起始文件摘要识别本次变更。中间失败包括原测试仍注入旧网关、超分测试期望自动截断、无效图谱样例、API 包装层超时参数变化和成绩页模拟请求按顺序匹配。改为分别断言异常与合法输出、按 URL 和参数模拟成绩请求。保留旧图谱根节点缺省 parentCode 的兼容性。回归脚本早期遗漏 marked、使用错误数据库列名及跨班预期码，修正后全部重跑。无已知未解决的构建或自动测试失败。

## 50 项本地核对

这里的通过表示所列本地证据满足相应检查。模型响应由模拟服务产生，不代表线上业务质量。协议之外的权限、发布、成绩和页面测试使用隔离应用。测试类位于 `backend/src/test/java/com/smartcourse/backend`，前端测试位于 `frontend/tests`。

| 核查项 | 状态 | 证据与范围 |
|---|---|---|
| 01. Gemini API 请求结构正确。 | 已通过 | DirectModelClientTest.requestAndUsage 检查请求体、鉴权头、指令和业务输入分离 |
| 02. Gemini API 使用正确的模型名称。 | 已通过 | requestAndUsage 检查模型路径，perSceneAndDailyCap 检查覆盖值和参数兼容 |
| 03. 正确加载本地密钥。 | 已通过 | MockEnvironment 使用本地模拟凭据，实际 Windows 用户变量 Check 通过 |
| 04. 缺失密钥时后端仍可以启动。 | 已通过 | 18092 进程清空凭据后启动成功，普通教学请求通过 |
| 05. Gemini 普通文本响应解析。 | 已通过 | requestAndUsage 合并多个文本片段并过滤思考片段 |
| 06. Gemini 流式响应解析。 | 已通过 | splitChinese 检查流路径、分片和结束信号 |
| 07. Gemini 结构化 JSON 输出解析。 | 已通过 | requestAndUsage 验证嵌套 JSON Schema，业务服务测试验证 JSON 解析。未使用真实模型验证结构化生成 |
| 08. 中文流式文本分片处理。 | 已通过 | splitChinese 与 aiSafety.test.ts 按 UTF-8 字节拆分后正确拼接 |
| 09. JSON 缺少必要字段。 | 已通过 | invalidScore 空对象，图谱、目录和批改必填字段校验 |
| 10. 模型返回空内容。 | 已通过 | invalidContent 缺少候选或无正文时拒绝 |
| 11. 模型返回截断内容。 | 已通过 | invalidContent 拒绝 MAX_TOKENS 和损坏 JSON |
| 12. 模型返回非法评分。 | 已通过 | invalidScore 拒绝字符串、重复键和多余小数 |
| 13. 模型返回负分。 | 已通过 | invalidScore 负分被拒绝 |
| 14. 模型返回超过满分的成绩。 | 已通过 | 两项批改服务测试先拒绝超分再验证合法分数 |
| 15. 模型返回不存在的题目 ID。 | 已通过 | paperMustRejectInvalidRows 未知 ID 被拒绝 |
| 16. 模型返回重复题目 ID。 | 已通过 | paperMustRejectInvalidRows 重复 ID 被拒绝 |
| 17. 模型返回不存在的教学资源 ID。 | 已通过 | unknownIds 禁止候选范围外的资源 |
| 18. 模型返回不存在的知识点 ID。 | 已通过 | unknownIds 和 graphCannotLoopOrReferenceUnknownNode 拒绝虚构节点与循环关系 |
| 19. Gemini 请求超时。 | 已通过 | timeout 使用延迟本机 HTTP 服务并断言只发一次 |
| 20. HTTP 401。 | 已通过 | safeError 断言认证失败不透传凭据 |
| 21. HTTP 403。 | 已通过 | safeError 断言权限错误不触发第二次请求 |
| 22. HTTP 429。 | 已通过 | safeError 断言限额错误 |
| 23. HTTP 500。 | 已通过 | safeError 上游故障 |
| 24. HTTP 503。 | 已通过 | safeError 服务不可用 |
| 25. Dify 聊天接口兼容。 | 已通过 | difyContract 的 CHAT 分支验证 chat-messages 与 blocking |
| 26. Dify 六类工作流变量兼容。 | 已通过 | difyContract 六个参数化分支及七类业务隔离环境验证 |
| 27. Dify 文件上传接口兼容。 | 已通过 | multipart 验证 files/upload、表单文件和上传编号，作业测试覆盖两种变量 |
| 28. SiliconFlow 原有请求格式兼容。 | 已通过 | switchProviderAndDisable、AiChatServiceTest 覆盖 Bearer、messages、SSE |
| 29. Provider 按业务切换。 | 已通过 | switchProviderAndDisable 聊天单独选路，考试仍保持全局配置 |
| 30. DISABLED 模式正常运行。 | 已通过 | 18091 模式校验及 switchProviderAndDisable |
| 31. 创建作业批改建议不会自动写入正式成绩。 | 已通过 | 隔离样本提交 4 生成建议 4 分，原分 56.50 未改变 |
| 32. 生成主观题建议不会自动发布成绩。 | 已通过 | 答卷 1478 生成前后状态、客观分及答题 JSON 一致 |
| 33. 查看成绩页面不会自动调用模型。 | 已通过 | StudentGradesView 挂载只 GET，浏览器统计生成 POST |
| 34. 刷新页面不会重复计费。 | 已通过 | 学生端刷新后无新增 POST，已生成建议从 GET 恢复 |
| 35. 重复点击生成按钮不会产生多个并发请求。 | 已通过 | concurrentAndRate 同一流请求只发一次，按钮有 busy 守卫 |
| 36. 后端错误日志不会泄露 Key。 | 已通过 | safeError 使用日志捕获器检查合成凭据及输入未出现 |
| 37. 前端接口不会返回 Key。 | 已通过 | safeError 检查异常，GlobalExceptionHandler 只返回业务提示，构建和日志实扫 |
| 38. 不同教师之间 AI 业务数据隔离。 | 已通过 | 隔离教师访问他班作业和答卷均返回业务码 404 |
| 39. 不同学生之间 AI 推荐数据隔离。 | 已通过 | 学生跨人查询返回 403，savedReadAndExplicitRegeneration 验证缓存隔离 |
| 40. AI 关闭时规则组卷仍然正常。 | 已通过 | 18091 规则选题成功，不依赖提供方 |
| 41. AI 关闭时人工批改仍然正常。 | 已通过 | 18091 人工评主观题 4 分，卷面合计 9 分 |
| 42. AI 关闭时成绩和视频分析仍然正常。 | 已通过 | 18091 发布、掌握度、视频及导出通过 |
| 43. PDF 本地提取基础能力。 | 已通过 | documents 本地创建 PDF 并读取正文 |
| 44. DOCX 本地提取基础能力。 | 已通过 | documents 用真实 DOCX 提取正文，普通 Word 未发送原文件 |
| 45. 不合法附件处理。 | 已通过 | documents 拒绝伪 PDF 与非本人路径，作业测试使用真实临时图片与 Word |
| 46. 请求取消、SSE 关闭和线程清理。 | 已通过 | cancelAndRemove 取消等待线程后可再调用，aiSafety 测试 AbortSignal，浏览器收到正常结束 |
| 47. 原有业务 DTO 返回结构兼容。 | 已通过 | 历史业务测试和隔离 HTTP 对照返回结构，新增 analysisScope 为可选字段 |
| 48. 用户调用次数限制。 | 已通过 | concurrentAndRate 和 perSceneAndDailyCap 验证分钟及每日上限 |
| 49. Token 使用量解析。 | 已通过 | requestAndUsage 解析输入、候选与合计，缺少思考用量保持 null |
| 50. 同一份有效批改建议可以合理复用。 | 已通过 | savedReadAndExplicitRegeneration 和答卷 1478 重复 POST 复用同一结果 |

## 普通教学回归

测试应用仅监听 127.0.0.1，均从 classpath 加载配置，清空真实模型环境变量。18090 指向本机 18869 工作流样本，18091 禁用，18092 指定 Gemini 且无凭据，18093 指向无人监听的 18868 模拟 Dify 未启动。四个模式分别对聊天得到成功、未启用、未配置和不可连接。后三种均为业务码 503。隔离流程中的本机工作流样本服务器累计收到 26 个请求，含调试与复验，分布为对话 7、图谱 2、目录 3、组卷 2、推荐 6、主观题 4、作业 2。JUnit 独立动态端口的协议样本另计，以上均非真实供应商。

| 项目 | 本机 Mock | 关闭 | 缺 Gemini 凭据 | Dify 不可用 |
|---|---|---|---|---|
| 1. 教师登录。 | 通过 | 通过 | 通过 | 通过 |
| 2. 学生登录。 | 通过 | 通过 | 通过 | 通过 |
| 3. Python 课程首页。 | 通过 | 通过 | 通过 | 通过 |
| 4. 教学班切换。 | 通过 | 通过 | 通过 | 通过 |
| 5. 课程目录管理。 | 通过 | 通过 | 通过 | 通过 |
| 6. 知识图谱查询。 | 通过 | 通过 | 通过 | 通过 |
| 7. 知识点管理。 | 通过 | 通过 | 通过 | 通过 |
| 8. 题库查询。 | 通过 | 通过 | 通过 | 通过 |
| 9. 手动组卷。 | 通过 | 通过 | 通过 | 通过 |
| 10. 规则自动组卷。 | 通过 | 通过 | 通过 | 通过 |
| 11. 考试发布。 | 通过 | 通过 | 通过 | 通过 |
| 12. 学生考试及提交。 | 通过 | 通过 | 通过 | 通过 |
| 13. 客观题自动判分。 | 通过 | 通过 | 通过 | 通过 |
| 14. 教师人工批改。 | 通过 | 通过 | 通过 | 通过 |
| 15. 成绩发布。 | 通过 | 通过 | 通过 | 通过 |
| 16. 学生成绩查询。 | 通过 | 通过 | 通过 | 通过 |
| 17. 知识点掌握度分析。 | 通过 | 通过 | 通过 | 通过 |
| 18. 视频学习记录。 | 通过 | 通过 | 通过 | 通过 |
| 19. 视频热力图。 | 通过 | 通过 | 通过 | 通过 |
| 20. 学习行为与成绩关联分析。 | 通过 | 通过 | 通过 | 通过 |
| 21. 成绩导出。 | 通过 | 通过 | 通过 | 通过 |
| 22. 视频学习数据导出。 | 通过 | 通过 | 通过 | 通过 |

最终四组独立试卷 ID 为 16、17、18、19，对应考试任务 71230 至 71233，答卷 1478 至 1481。每份卷面 10 分，客观题自动得 5 分，教师明确给主观题 4 分，合计 9 分。仅在隔离库对这四个样本设置已过截止时间，再经原成绩发布接口执行，未提交人员按 EXEMPT 处理。核验学生端读取、视频有效事件、热力图时间桶、关联分析样本及两类 XLSX 文件头。班级切换核验不同 classId 返回相应教学班。课程目录和知识点管理核验目录读取、草稿预览与取消、图查询和节点关联，未在四个模式逐一增删正式课程结构。

## 浏览器证据

- [教师辅助评分](screenshots/teacher-1536.png) 首次打开教师打分框为空。采用后为 3 分，教师改为 4 分，再生成仍为 4 分。
- [大纲预览](screenshots/catalog-1366.png) 上传本地测试大纲，生成一次后取消。PUT 目录写入为 0。
- [学生已有建议](screenshots/advice-1536.png) 主动生成一次，后续页面挂载复用。
- [学生课程答疑](screenshots/chat-1366.png) 带问题路由只预填，点击发送后才有一笔聊天 POST。刷新后未新增 POST。

截图为隔离演示数据和固定样例回复。浏览器阻断外网，未将学生、考试、课程资料发送至 Google。

## 密钥与清理

对 Git 工作区差异、暂存差异、Git 已跟踪文件、新增源码与文档、编译目录、前端 dist、解包 JAR 和本阶段日志做当前密钥内存匹配，命中数 0。GeminiSmoke 不在正式 JAR 内。没有将真实密钥写入前端、源码、脚本、截图或报告。验证只覆盖本次密钥及指定位置，不能替代全历史凭据审计。实验应用、回环工作流和隔离 MySQL 已停止。隔离测试数据只在忽略的 target 目录中。
