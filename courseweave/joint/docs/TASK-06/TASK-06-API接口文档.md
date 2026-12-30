# TASK-06 Web 与后端 AI 接口

所有接口使用平台登录令牌。客户端请求后端，禁止携带供应商密钥。路径以 `/api` 开始。除 multipart 和 SSE 外，正文采用 JSON。沿用 `ApiResponse` 的 code、message、data，成功 code 为 200。平台业务错误可能仍使用 HTTP 200，客户端须检查业务码。正式 API 与是否启用 Gemini 无关。

## 对话

| 方法和路径 | 请求 | 响应 |
|---|---|---|
| POST /api/ai/chat | 必填非空 message，可选 context | data.reply 为纯文本 |
| POST /api/ai/chat/stream | 同上，fetch POST 加登录头 | text/event-stream，message 事件逐段拼接，done 携带 [DONE]，error 表示失败 |

适用于已登录用户。课程答疑限制上下文，不接收用户指定的模型、工具或地址。Vue 只发送必要的最近对话，遇到错误不补发普通请求，路由问题只预填。停止按钮或卸载页面将中止流。

```json
{"message":"为什么列表可以修改而元组不行？","context":"刚学完 Python 序列"}
```

```text
event:message
data:列表可以原地修改。

event:done
data:[DONE]

```

## 教师备课与组卷

| 方法和路径 | 权限和请求 | data 与持久化 |
|---|---|---|
| POST /api/ai/knowledge-graph-draft | 课程编辑教师，JSON courseId 为当前 Python 课程 | nodes 每个含 name、code、description、difficulty、level、parentCode，edges 每个含 sourceCode、targetCode、relationType、weight。返回预览，保存草稿另走 POST /api/knowledge/drafts |
| POST /api/ai/course-catalog-draft | 课程编辑教师，multipart/form-data 传 courseId 与 file。DOC、DOCX、PDF、TXT、MD 必须可提取正文 | nodes 每个含 title、nodeType、code、parentCode、knowledgePoints。父级为 null 的章从 1 开始，节形如 1.1。预览确认后由 PUT /api/course/chapters 追加，取消不保存 |
| POST /api/papers/ai-generate | 教师。paperTitle、durationMinutes、totalScore、questionTypeCounts、difficultyRatios、knowledgeNodeIds，可选 classId。创建者从登录身份取值 | 返回已保存的 ExamPaper，含 id、paperTitle、durationMinutes、totalScore、generateType 等。无效结果不落库。发布另走 POST /api/papers/{id}/publish |

组卷时知识点使用当前课程的有效节点 ID，空数组表示不限定。题量为非负整数，比例之和为 1。候选题必须可用，分值最多两位小数。模型只返回候选 questionId 和 questionScore。教师指定的时长优先。手动 POST /api/papers、规则 POST /api/papers/generation 仍独立可用。

```json
{
  "paperTitle":"Python 基础练习",
  "durationMinutes":45,
  "totalScore":10,
  "questionTypeCounts":{"single":1,"short":1},
  "difficultyRatios":{"easy":0.5,"medium":0.5,"hard":0},
  "knowledgeNodeIds":[]
}
```

## 推荐和批改

下列四条路径都提供 **GET 只读** 和 **POST 生成**。GET 未找到同版本结果返回空对象。POST 未指定 regenerate 时优先复用，显式加 `?regenerate=true` 表示重新生成，有可能收费。即使 GET 携带 regenerate 也不会生成。切换教学班或目标人物须丢弃旧请求结果。

| 路径 | 参数和权限 | data |
|---|---|---|
| /api/grades/student-recommendations | 学生只能看自己，班级成员校验。GET 查询串传 classId、studentId，POST 用同名 JSON 字段 | 学习推荐 |
| /api/teacher/grades/student-recommendations | 教师必须管理班级且目标学生属于该班。参数同上 | 学习推荐，按调用人独立保存 |
| /api/submissions/{submissionId}/ai-grade | 管理作业所在班级的教师。POST 传空对象，文件只取原提交记录 | score、maxScore、comment、analysis、improvements、analysisScope |
| /api/exam-attempts/{attemptId}/ai-grade | 管理考试所在班级的教师。已交卷、试卷和任务匹配，POST 传空对象 | questions 为 questionId、score、maxScore、comment、analysis 的数组，另有 overallComment。只返回主观题 |

推荐保留 summary、priority、weakPoints、resources、tasks、actions。资源含 resourceId、title、type、reason，任务含 taskId、title、reason。仅发送统一成绩服务中的已发布数据。关联对象按本班和可见目录校验。AI 建议不含供应商信息。

示例作业建议中的分数只表示建议，maxScore 来自任务本身。

```json
{"code":200,"message":"success","data":{"score":4,"maxScore":5,"comment":"给出了正确的返回值。","analysis":"缺少空列表处理。","improvements":["添加边界测试。"],"analysisScope":"提交正文"}}
```

教师点击采用建议分仅改本地编辑框。正式写入仍由 PUT /api/submissions/{submissionId}/grade 或 PUT /api/exam-attempts/{attemptId}/grade 完成。成绩发布沿用 TASK-04 的 POST /api/teacher/grades/publication。学生成绩、掌握度、视频分析仍通过 /api/gradebook、/api/mastery、/api/video-study 读取，均无需模型。

## 旧接口及错误

旧 POST /api/ai/knowledge-extract、/api/ai/recommendations、/api/ai/review 保留原 resourceId、classId/studentId、targetType/targetId 入口，鉴权后返回 501。GET /api/ai/results/{resultId} 保留旧结果权限检查，不能读取新 ADVICE_ 记录。前端资源编辑改为本地标题匹配，教师可手动补充知识点。

| 业务码或事件 | 建议处理 |
|---|---|
| 400、401、403、404 | 检查输入、登录、课程和教学班权限。部分无权对象按不存在处理 |
| 409 | 记录状态不允许处理或相同操作进行中，先查看最新结果 |
| 422 | 附件或安全检查失败，请人工查看 |
| 429 | 触及本地限流或上游额度，稍后手动重试 |
| 499、SSE error | 已取消或中断，保留原有编辑内容 |
| 501 | 旧占位入口，使用上表专用接口 |
| 502、503、504 | 上游返回异常、服务关闭或配置缺失、网络不通或超时。继续人工处理。上游 401 不会作为平台登录过期返回 |
