# Dify 工作流接入

当前联合版默认使用 [课程 GPT 服务](../教学AI.md)。学校已有 Dify 时按[教学助手配置](../windows/README.md)选用一个工作流。以下为历史资料。

## Python 单课程新版 · 上游历史记录

[七个可视化流程](python-gemini/index.html) · [新版 DSL 与运行说明](python-gemini/README.md)

七个新版应用已独立发布并通过鉴权，旧版课程应用已从本机工作室删除。新版通过 Dify 原生 HTTP 请求节点调用 Gemini。后端已验证七条绑定，虚构报告一次真实批改得到 46.50/50。简答题 1.3 已修复分段响应被存为附件的问题，同一虚构题目经 Java 后端实测得到 10/10，工作流耗时 4.30 秒。七个场景均有真实调用通过记录。下方保留 TASK-07 旧版方案及历史核查范围。

## TASK-07 原版

本项目可以完全关闭 AI。Dify 需要独立部署。已有实例请先确认 Docker 上下文、原 .env、数据库备份和卷挂载。在已配置好的 Dify docker 目录运行 docker compose ps，已有停止的容器可用 docker compose start。仅在全新、配置无误的环境按 Dify 发行版说明执行 docker compose up -d。不要清空卷或覆盖旧应用。默认入口 http://localhost/apps，服务端地址 http://localhost/v1。TASK-08 初次验收时未连通工作空间。

聊天绑定 SMART_COURSE_DIFY_APP_KEY，调用 /chat-messages。工作流绑定以 SMART_COURSE_DIFY_ 开头的下列变量，调用 /workflows/run。后端 AI_PROVIDER=DIFY，全局 AI_ENABLED 不能为 false。各应用密钥不可互换。

| 场景 | 变量后缀 | 主要输入 |
|---|---|---|
| 知识图谱 | KNOWLEDGE_GRAPH_WORKFLOW_KEY | course_context |
| 课程目录 | COURSE_CATALOG_WORKFLOW_KEY | catalog_context |
| 试卷生成 | PAPER_GENERATE_WORKFLOW_KEY | paper_context |
| 学习建议 | LEARNING_RECOMMENDATION_WORKFLOW_KEY | recommendation_context |
| 简答题 | EXAM_GRADING_WORKFLOW_KEY | grading_context |
| 报告 | HOMEWORK_GRADING_WORKFLOW_KEY | homework_context |

随附两份批改 DSL，格式 0.4.0。登录工作空间后选择从 DSL 新建，逐份导入，核对模型供应商插件与模型权限。检查开始节点中的场景字符串和 system_prompt，报告还兼容可选 homework_file、homework_file_word。工作区在 Java 解析正文。每条流程使用一个 LLM 节点，检查后将 JSON 字符串输出到 result。后端再次验证题号、分值、证据和维度。在获得模型调用授权前不要运行。发布后把密钥放入后端私有配置。重启后由教师显式选择生成，复核后单独发布。

其他四条旧工作流和聊天应用保留 Java 适配与变量契约。未取得其在线导出文件，不把本地说明当作线上实例。失败时关闭 AI，保留人工评分。需要回退时恢复原配置和原应用绑定，不删除数据。
