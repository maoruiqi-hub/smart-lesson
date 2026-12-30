# 智能批改与反馈 API · TASK-07

## 对接约定

沿用已有登录票据，HTTP 头使用 `Authorization: Bearer <登录票据>`。写请求使用 `Content-Type: application/json`，文件上传除外。不在 Web 配置模型凭据。下文 `T` 代表 `/api/grading/tasks/{tid}`，`I` 代表 `T/items/{id}`。路径中的 tid、id、event 均为正整数 Long。作业 id 取 TaskSubmission.id，考试取 ExamAttempt.id，均不是学生 ID。教师只能访问其管理班级，服务端会核对任务、在班学生、试卷和提交状态。

普通响应为 `{"code":200,"message":"success","data":...}`。无数据成功响应可能省略 data。既要检查 HTTP 状态也要检查业务 code，某些业务错误会返回 HTTP 200。时间为本地 ISO 日期时间字符串，分数及百分比为 JSON 数字。分页或可选字段可能为空。如下示例中的编号和版本为演示值，不适用于直接写入。所有 GET 均不生成建议。

## 从任务到反馈

1. 教师创建 HOMEWORK 时可在 `POST /api/tasks` 增加 gradingRubric，对应更新为 `PUT /api/tasks/{tid}`。使用原任务满分 totalScore、知识点 knowledgeNodeIds 和任务描述。未配置的旧任务按普通报告模板读取，初始版本为 0。
2. 学生通过 `POST /api/files/upload` 上传 multipart/form-data 的 file 字段，取得 fileUrl、fileName。调用 `POST /api/tasks/{tid}/submissions`，传本人 studentId、submitText、submitFileUrl、submitFileName。纯文字可省略文件字段。替换文件需重传，不能填他人文件地址。考试走现有开始、交卷接口，客观题不进入模型请求。
3. 教师通过 `GET /api/tasks/{tid}/submissions` 取得作业提交 ID，或从考试答卷列表、`GET T/stats` 获取 id。读详情 → 显式请求生成 → 再读详情取得最新 revision → 人工修改或暂存 → 确认。确认只写任务提交或答卷，必须单独发布。
4. 学生通过 `GET T/feedback` 查看发布结果。服务端从登录身份取本人，不接受 studentId 切换身份。

## 评分标准

|方法及路径|权限|请求|响应 data|
|---|---|---|---|
|GET /api/grading/templates|教师|无|模板名到四项整数权重的映射|
|GET T/rubric|任课教师|无|Rubric|
|PUT T/rubric|任课教师|完整 Rubric，含读取的 version|保存后的 Rubric，version 更新|

```json
{
  "template":"普通实验报告","enabled":true,"version":0,
  "weights":{"R":30,"L":25,"K":30,"I":15},
  "knowledgeNodeIds":[],"requirements":"比较清洗前后的统计结果",
  "reference":"","deductions":"","points":{}
}
```

template 为不超过 40 字的名称，enabled 为布尔值，version 为 Long。weights 的 4 个整数各在 0 到 100 之间，合计 100。knowledgeNodeIds 为最多 24 个不重复的有效课程节点，留空沿用作业范围。requirements、reference、deductions 必填字符串，各最多 2500 字，可留空。points 为题号映射，考试示例 `{"312":[{"name":"说明返回结果","maxScore":3},{"name":"演示调用","maxScore":2}]}`。每题 1 至 12 个点，名称唯一且最多 80 字，各满分为正数，至多两位小数，合计须与该题满分一致。留空对象允许模型整理要点。已发布成绩后不得修改评分标准。

## 查询与生成

|方法及路径|教师用途|请求与返回|
|---|---|---|
|GET I|查看状态、原文、当前建议、教师暂存和历史|无请求体，返回 Desk|
|POST I/generate|生成或复用|请求体 `{}`，可传查询参数 force=true 显式重算。返回 Advice。默认优先复用，同一提交正在生成时返回 409|
|GET I/history/{event}|读取本提交的单个历史版本|event 来自 history[].id。返回当时 rubric、promptVersion，按类型附 value、meter、review、weighted 或 errorCode|
|GET /api/submissions/{submissionId}/ai-grade|兼容读取作业建议|没有有效结果时为 `{}`|
|POST /api/submissions/{submissionId}/ai-grade|兼容生成作业建议|可选查询参数 regenerate=true。响应保留 score、comment、analysis、improvements|
|GET /api/exam-attempts/{attemptId}/ai-grade|兼容读取考试建议|未生成时为空对象|
|POST /api/exam-attempts/{attemptId}/ai-grade|兼容生成考试建议|可选 regenerate=true。保留 questions 和 overallComment|

生成 POST 可等待单次模型请求完成。客户端建议超时 195 秒，超时后先查详情，禁止自动重发。模型由服务器按 TASK-06 选取，禁止客户端指定任意地址或密钥。教师通过 Dify 兼容开关访问旧解析器时，旧协议只具备旧字段，四维工作区使用新版 `I`。

```json
{
  "code":200,"message":"success",
  "data":{
    "state":"SUGGESTED","revision":"示例版本，提交时原样回传接口返回值",
    "scope":"提交正文及附件可提取文字 · 3 处","warning":"",
    "blocks":[{"location":"PDF 第 1 页","text":"先对订单编号去重。"}],
    "suggestion":{"suggestionId":15,"gradingType":"REPORT","maxScore":50,"score":41.5,"suggestedScore":41.5},
    "history":[{"id":15,"time":"2026-12-28T10:00:00","state":"SUGGESTED","current":true,"teacherId":1}]
  }
}
```

上例节选。Desk 另含完整 rubric，及可选 draft、confirmed。revision 是不透明字符串，与 Rubric.version、考试 examRevision 不同，每次写入后重新获取。history 取最近 40 条，current 表示原提交、分析条件与当前版本相符。warning 非空表示自动评分暂停。blocks 只包含当前提交的原文。状态有 PENDING、PARSING、GENERATING、SUGGESTED、FAILED、STALE、REJECTED、CONFIRMED、PUBLISHED。暂存通过 draft 和历史中的 DRAFT 识别。可用的旧建议可能与新失败事件并存。

### ReportAdvice 返回字段

|字段|类型|含义|
|---|---|---|
|suggestionId、rubricVersion|Long|建议事件及评分标准版本|
|gradingType、analysisScope|String|REPORT 和分析范围|
|score、suggestedScore、maxScore|Decimal|后端重算的建议分与任务满分|
|dimensions|Dimension[]|每项 dimensionCode、dimensionName、reason、strengths、issues、evidence、location、improvement 均为字符串，score、contribution 为数字，weight 为整数百分比|
|knowledgePoints|Coverage[]|knowledgeNodeId 为 Long，knowledgeNodeName、coverageStatus、correctness、evidence、location、suggestion 为字符串|
|strengths、issues、improvements、reviewFlags|String[]|优点、不足、建议、待复核提示|
|comment、overallComment、analysis|String|综合评语及分析|
|reweighted|Boolean，可选|当前量规版本与生成时不同且仍可复用|

coverageStatus 为 CORRECT、PARTIAL、ERROR、MISSING 或 UNCERTAIN。每个回答必须可关联当前知识点，证据必须能匹配实际原文。四维总分为 `Σ(维度分 × 权重整数 × 任务满分) / 10000`，最后四舍五入到两位。完整例子见 [评分规则](TASK-07-四维评分规则.md)。

### ExamAdvice 返回字段

gradingType 为 EXAM，另含 suggestionId、overallComment 和 questions。逐题返回 questionId、score、maxScore、comment、analysis、basis、missingPoints、improvements、reviewFlags、gradingPoints。末三个分析列表由字符串组成。basis 区分教师指定、模型整理和空答规则。下面是一道题的示例。

```json
{
  "questionId":312,"score":3,"maxScore":5,"basis":"教师评分要点",
  "comment":"已说明函数的作用，请举例验证。","analysis":"需要核对调用过程。",
  "missingPoints":["调用示例"],"improvements":["增加一组测试数据。"],"reviewFlags":[],
  "gradingPoints":[
    {"name":"说明返回结果","maxScore":3,"score":3,"reason":"写出了返回值","evidence":"返回均值","issue":"无"},
    {"name":"演示调用","maxScore":2,"score":0,"reason":"未作说明","evidence":"","issue":"缺少示例"}
  ]
}
```

仅评阅主观题，真空答由 Java 确定为零。题号、题数、各点分值和引用必须合法，逐点合计决定建议分。缺失答题字段不能当作空答。

## 复核、确认、发布与更正

以下操作限任课教师，均使用 POST。成功时普通响应无 data。请求结构为 Review。

|路径|含义|
|---|---|
|I/draft|保存教师复核草稿，不改成绩。Web 作业使用此接口，考试暂存继续使用原考试接口|
|I/rejected|拒绝本条建议，携带当前 revision、suggestionId、share=false，历史保留|
|I/confirmed|核实提交版本后确认，未发布前可重开调整。作业调用原 gradeSubmission，考试调用 ExamSessionService.grade。原建议记录不变|

```json
{
 "revision":"从最近一次详情读取","suggestionId":15,
 "dimensions":{"R":95,"L":80,"K":85,"I":70},
 "score":43,"comment":"结果正确，建议补充边界测试。",
 "adjustment":"另计对照实验得分","share":true
}
```

revision 为必填字符串，share 为必填布尔值。suggestionId 为 Long，可省略以纯人工批改。dimensions 可省略或完整提交 4 个百分制数字。score 是教师最终分，确认作业时必填，范围为 0 至任务满分。comment 最长 2000 字。adjustment 最长 500 字，最终分与加权值不同必须填写，仅供教师查看。share=true 公开教师确认的四维评分，若同时引用当前建议，还公开教师审阅通过的理由、覆盖和改进建议。只采纳评语时可省略 dimensions 并传 share=false。

考试确认使用以下结构，examRevision 为当前答卷 saveRevision 整数，answers 仅传主观题，每道题的 questionId 为 Long、score 为数字、comment 为可选字符串。合计由原考试服务计算。

```json
{"revision":"详情版本","suggestionId":18,"share":true,"examRevision":1,
 "answers":[{"questionId":312,"score":4,"comment":"请补充调用示例。"}]}
```

|方法及路径|权限与请求|响应|
|---|---|---|
|PUT /api/exam-attempts/{attemptId}/grade|教师，answers、revision、finish=false 暂存|答卷，含新版 saveRevision|
|GET /api/teacher/grades/publication?taskIds=1|教师，Long 列表|待发布预览，核对缺交、批改与截止状态|
|POST /api/teacher/grades/publication|教师，`{"taskIds":[1],"missingPolicy":"EXEMPT"}`|发布预览列表。缺交策略为 ZERO 记零或 EXEMPT 免计，按 TASK-04 校验|
|GET /api/teacher/grades/review?taskId=1&studentId=2|教师|更正所需 version、成绩与历史|
|POST /api/teacher/grades/review|教师，taskId、studentId、version、reason、score、comment，按题更正另传 questionId|更正后的复核记录|

## 批量与班级反馈

批次仅供教师操作。服务端单工作线程，限制每批 1 至 50 个不同提交。保持 TASK-06 的调用限额及串行间隔。仅生成，不确认或发布。

|方法及路径|请求|返回 data|
|---|---|---|
|POST T/batch/preview|`{"ids":[11,12]}`|token 字符串、selected、reused、calls、errors 计数及 items。预检会读文件，不发模型请求|
|POST T/batch/start|相同顺序的 ids 数组及预检 token|复查后的计划。提交或量规变动会返回 409，需重新预检|
|GET T/batch|无|最近批次 state、items，每项含 id、state、revision。无批次返回空对象|
|POST T/batch/cancel|`{}`|停止尚未开始的项，已发请求可能完成，已保存结果保留|
|GET T/stats|无|submitted、suggested、confirmed、pending 计数，averages 四维均分，weak 覆盖不足次数，items 列出 id、name、number、status、score、comment、suggested、confirmed、dimensions|
|GET T/export|无|XLSX 文件流，仅含已确认或已发布的成绩、维度及教师评语，不含未审核建议|

批次状态为 RUNNING、DONE、CANCELLED、INTERRUPTED。单项可为 REUSED、CONFIRMED、INVALID、DISABLED、QUEUED、LOCAL、GENERATING、SUGGESTED、FAILED、STALE、CANCELLED。完成不保证所有单项成功。重启后未完成任务不自动恢复扣费，请重新预检剩余项。

## 学生本人反馈

`GET T/feedback` 限学生本人，复用 TASK-04 的已发布成绩详情。无请求体。示例为节选。

```json
{"code":200,"message":"success","data":{
 "published":true,"taskId":1,"taskType":"HOMEWORK","taskTitle":"数据清洗报告",
 "score":43,"totalScore":50,"weighted":41.5,"comment":"请补充边界测试。",
 "dimensions":[{"dimensionName":"内容相关性","score":90,"weight":30,"reason":"覆盖清洗步骤","improvement":"增加对照表"}],
 "coverage":[{"knowledgeNodeId":46,"name":"函数定义与调用","status":"部分覆盖","suggestion":"尝试封装处理过程"}],
 "resources":[{"asset":"RESOURCE:70001","title":"函数定义与返回值","video":true,"start":0,"end":57,"node":"函数定义与调用"}]
}}
```

学生反馈可包含 chapter、submittedAt、gradedAt、publishedAt、correctedAt、text、questions、strengths、issues、improvements。只有确认并公开时才返回扩展明细。考试沿用已公开 questions，附加 points 仅含 questionId、序号名称、score、maxScore，教师改分导致分点之和不一致时隐藏分点。禁止将此接口用于取参考答案。资源标识只来自可访问的课程资源或视频，start、end 以秒计，可省略。

## 错误处理

|业务码|处理方式|
|---|---|
|400|核对参数、评分范围、权重与调整说明|
|401 / 403 / 404|重新登录或核对班级、学生、任务与资源权限，不尝试绕过|
|409|状态冲突、未发布或版本失效，先重查详情，保留教师本地输入供对照|
|422|材料不完整、附件异常或模型安全拦截，改用人工核对|
|429|已达限额，停止批次并等待，不自动切换供应商|
|502 / 503 / 504|结果校验失败、服务不可用或超时，保留已确认成绩，查询最新历史后决定是否人工批改|

示例 `{"code":409,"message":"成绩暂未发布"}`。不得从上游完整错误中提取信息呈现给学生。不得在日志中记录 Authorization、密钥、完整学生文本和模型原始回复。
