# TASK-04 成绩与学情数据接口

## 接入约定

服务根路径由部署确定。沿用项目登录接口取得当前用户令牌，发送 `Authorization: Bearer <登录令牌>`。写操作使用 `Content-Type: application/json`。只读接口不结算任务、不触发批改或写成绩。下文使用隔离样本编号，响应示例仅列相关字段。完整类型可参照 [成绩簿](../../frontend/src/api/gradebook.ts)、[发布与更正](../../frontend/src/api/gradeActions.ts)、[学情](../../frontend/src/api/mastery.ts)。

|子项目二需要的数据|推荐接口与范围|
|---|---|
|本班学生阶段成绩、最终成绩、构成、班级概览、分布与趋势|GET /api/gradebook，按班循环分页，读取 students、stats、trend|
|一次任务或一个学生的多个任务|同一接口增加 taskId 或 studentId，或两者一起传入|
|作业评语、逐题得分、题目及所考知识点|GET /api/gradebook/record，按需读取|
|各章、节点、覆盖率、薄弱点、个人图谱|[学情接口说明](知识点分析接口.md) 中的 GET /api/mastery|
|学生 × 知识点、节点下学生与错题、章节及节点导出|[热力图、下钻与导出](知识点分析接口.md)|
|发布预检、缺考处理、正式发布、复核、审计、旧批改与发布入口|[发布与更正](发布与更正接口.md)|
|已有 /grades、/teacher/grades 的统计、配置、CSV 和学生摘要|[兼容接口](原有学生成绩接口.md)|

主键使用 long。跨系统请保留教学班 ID，在班内用 studentId、taskId、knowledgeNodeId 连接，避免按姓名、课程名称聚合。学号是字符串，可能以零起始。时间使用服务端本地日期时间（教学时区为北京时间）。百分比为 0 至 100 的 JSON 数字。空分数或空比率表示没有可用分母，0 为实测零。查询学生端数据请使用学生本人的会话或服务端授权的教师会话，禁止将教师响应整体透传至学生客户端。无新增跨班服务账号。

业务响应为 `{"code":200,"message":"success","data":{}}`。必须检查业务码，业务异常可随 HTTP 200 返回。400 参数、分页或权重无效，401 未登录或令牌失效，403 班级、学生、任务或角色无权，404 目标不存在，409 尚未发布、版本冲突或业务状态不允许。缺参数、请求体不可解析等也可能直接返回 HTTP 400。异常示例为 `{"code":409,"message":"成绩暂未发布"}`。500 为服务异常，不能按有效空数据展示。导出失败也应先检查响应类型和业务码。

## 1　综合、单次、个人、权重与统计

**GET /api/gradebook?classId=700&page=1&pageSize=20**

教师仅可读所授教学班。学生只能读本人，服务端校验当前成员身份。教师的单任务页面会展示待发布的预览分，个人阶段成绩只用正式分。学生端无他人行、未发分数和待发评语，tasks 为空。学生趋势限本人已发布的任务及对应班级匿名汇总。

|查询参数|类型与约束|含义|
|---|---|---|
|classId|long，必填|教学班|
|studentId|long，可省|本班学生，学生省略时取本人|
|taskId|long，可省|限定具体任务，统计、区间、排序按任务百分制|
|taskType|字符串，可省|精确匹配任务类型，如 EXAM、HOMEWORK、QUIZ、VIDEO|
|keyword|字符串，教师可用|学号或姓名包含匹配|
|status|字符串，可省|PUBLISHED 匹配所有已发布，UNPUBLISHED 匹配未发布，其他按下述状态精确匹配|
|minScore、maxScore|数值，教师可用|含两端，最小值不得大于最大值，未指定任务时按阶段成绩|
|sort|字符串，可省|asc 或 desc 按分数排序，空分在后。默认按学号和学生 ID|
|page、pageSize|正整数，可省|默认 1、20，每页上限 1000。超出范围的页返回空行|

任务类型、状态筛选选择存在相应任务明细的学生。综合成绩保持整班课程权重口径。stats 先按筛选计算，再分页。tasks 为教师的全班任务目录，trend 为按任务时间排序的趋势，可按类型筛选，均不随学生分页改变。无有效成绩时 count 为 0，均值和比率为空，分段人数为 0。

```json
{
  "code": 200, "message": "success",
  "data": {
    "classId":700,"className":"Python 数据分析 01 班","semester":"2026-2027-1",
    "version":0,"total":30,"page":1,"pageSize":20,
    "weights":[{"label":"作业","value":30,"taskCount":4},{"label":"测验","value":20,"taskCount":2},{"label":"考试","value":50,"taskCount":1}],
    "stats":{"size":30,"count":30,"average":68.86},
    "students":[{"studentId":700001,"studentNo":"07000001","name":"郭雨泽","stageScore":64.10,"finalScore":null,"completedWeight":100,"publishedCount":5}]
  }
}
```

- weights 与 defaults 为生效和可恢复的组成列表。version 为当前班配置版本，taskCount 为关联任务数。服务端按实际任务重算。completedWeight 为已有有效计分的组成权重，达到 100 仍可能有同一组成内的任务未核算，应以 finalScore 是否为空判断完成。
- students 为学生行。components 中每项包含 label、value、taskCount、completed 及原始 score、totalScore、percent、contribution。record 为筛选命中的一条任务记录，单任务建议始终传 taskId。records 为指定学生或本人符合筛选的记录数组，班级总表不展开全班明细。
- stats 包含 size（名单人数）、count（有效样本）、average、highest、lowest、median、deviation（总体标准差）、passRate、excellentRate、pending、ready（待批和待发条目数）。distribution 每段含 label、min、max、count、rate，左闭右开，最后一段含 100。
- tasks 每项有 taskId、taskTitle、taskType、component、totalScore、published、startAt、deadlineAt、paperId、expected、submitted、pending、graded、released 及平均、极值、及格率和优秀率。trend 每项含 taskId、taskTitle、taskType、date、average、passRate、excellentRate 和个人 score（可空）。
- 单次查询示例为 `GET /api/gradebook?classId=601&taskId=57&sort=desc`。个人查询示例为 `GET /api/gradebook?classId=601&studentId=42003`。学生用 `GET /api/gradebook?classId=601`。

## 2　本人或本班学生反馈

**GET /api/gradebook/record?classId=601&taskId=57&studentId=42003**

classId、taskId 必填，教师必须指定 studentId，学生可省略。三者为 long。学生访问未发布任务返回 409。班外学生或任务返回 403。

```json
{"code":200,"message":"success","data":{
  "taskId":57,"taskType":"EXAM","published":true,"status":"CORRECTED",
  "score":48,"totalScore":100,"percent":48,
  "questions":[{"questionId":312,"questionType":"SHORT","score":8,"maxScore":40,"knowledgeNodeIds":[46]}]
}}
```

任务明细共有字段含 taskTitle、component、counted（是否正式计分）、sourceId、gradeId、submittedAt、gradedAt、publishedAt、correctedAt，缺少的值可为空。作业按权限带 text、comment、knowledgeNodeNames。考试 questions 另含 stem、options、answer（该生提交的答案）、comment、correct、knowledgeNodeNames。无评语时不补写。无可核实的历史逐题证据时 questions 为空，不反推题分。前端不得将空题分显示为零。

状态有 UPCOMING 未开始、NOT_SUBMITTED 未交、IN_PROGRESS 作答中、PENDING 待批改、READY 已批待发布、PUBLISHED 已发布、CORRECTED 已更正、ABSENT 缺考、MISSING 到期未交、EXEMPT 免计、UNKNOWN 无法核实。是否正式发布看 published，缺考和未交还要结合 score、counted 判断处理方式。

## 3　修改本班权重

**PUT /api/gradebook/weights?classId=701**，仅本班管理教师，classId 必填。先 GET 获取 version 与 weights，恢复默认时提交 defaults。

```json
{"version":0,"weights":[{"label":"作业","value":30},{"label":"测验","value":20},{"label":"考试","value":50}]}
```

version 为必填整数。weights 有 1 至 80 项，label 去除首尾空白后非空、不重复、至多 80 字，value 为 0 至 100 的数，最多两位小数，合计须为 100。已有任务使用的组成须保留，可设为 0。成功返回第 1 节的整班首页及递增版本。错误合计返回 400，版本过时返回 409，应重新读取并由用户确认变更。修改同步保存前后配置和操作者，不改原始任务成绩。

## 4　教师导出

**GET /api/gradebook/export?classId=700**，权限限定本班教师。参数同第 1 节，按全部匹配结果导出，不截取当前页。响应为 XLSX 二进制，文件名取 Content-Disposition 的 filename* 并按 UTF-8 解码。无匹配行时仅表头。综合表含各组成百分制、阶段、完成权重、最终和核算状态。以下两种明细含原始得分、满分、百分制、状态、发布与计入标志、时间和评语。

- 单次任务使用 `GET /api/gradebook/export?classId=601&taskId=57`。
- 学生个人使用 `GET /api/gradebook/export?classId=601&studentId=42003`。
- 章节和知识点表使用 [学情导出](知识点分析接口.md)。学生下载个人成绩沿用 [个人 CSV](原有学生成绩接口.md)。

分数去重、缺考策略、阈值和重算示例见 [计算规则](TASK-04-成绩计算规则.md)。
