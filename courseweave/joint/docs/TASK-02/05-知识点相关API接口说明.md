# TASK-02 知识点相关 API 接口说明

接口路径以服务根目录为起点。下面的数值 ID 只用于说明请求结构，调用时须来自当前环境的课程、章节、知识点、题目、试卷和教学班查询结果。示例响应不代表业务库实际数量。

## 1. 身份与返回约定

所有下列接口均需通过平台登录校验。Web 端使用现有请求封装，教师身份、创建人、上传人由服务端确认。请求体中的用户编号不能授予访问权限。

| 身份 | 可用范围 |
| --- | --- |
| 课程维护教师 | `GET /api/course` 返回 `canEdit=true`。可维护公共课程、章节、知识点、关系，执行课程知识体系初始化 |
| 普通教师 | 可查看公共图谱的已确认和停用节点，选择有效节点，查询本人有权访问的业务关联。不能修改公共图谱或读取其他教师的私有内容 |
| 学生 | 需在有效、开放的教学班中才能读取图谱。仅可见已发布章节的已确认节点及可见节点间的边。图谱统计为空对象，禁止访问教师题库、试卷覆盖及反向关联明细。学习资源和任务按教学班及发布范围控制 |

公共维护权限只影响公共数据。维护教师查看业务统计和明细时仍受本人业务范围限制。已删除的节点不会出现在可见节点中。

通常以 JSON 提交和返回，文件上传使用 `multipart/form-data`。成功响应含 `code=200`、`message="success"` 和 `data`，成功删除时可省略 `data`。下文“返回”均指 `data`。业务异常可能使用 HTTP 200 并在响应体中携带错误码，客户端要同时检查 HTTP 状态与 `code`。例如正式题目缺少关联时，返回如下内容。

```json
{"code":400,"message":"请至少关联一个知识点。"}
```

## 2. 课程、目录与初始化

| 方法和路径 | 请求 | 返回与限制 |
| --- | --- | --- |
| GET `/api/course` | 无参数 | `id`、`courseId`、`courseName`、`courseCode`、`revision`、`canEdit`、`catalogNodes[]` 等。学生只接收已发布目录 |
| GET `/api/knowledge/courses` | 教师 | 包含当前课程对象的数组，保留原入口 |
| PUT `/api/course/chapters` | 维护教师提交 `revision` 与完整 `nodes[]`，目录项含 `id,parentId,title,code,published` | 返回更新后的课程。按数组顺序保存。省略已有章节意味着尝试移除，存在引用时拒绝。修改一个知识点的所属章节应使用下表的章节关联接口 |
| POST `/api/knowledge/drafts` | 维护教师在空图谱中提交 `courseId`、`catalogNodeId` 和 `draft`。draft 含 nodes 与 edges，结构与草稿返回一致 | 编码到数据库 ID 的映射。节点统一保存为 DRAFT。校验关系、父编码和章节，任一错误整批回滚，不访问外部服务 |
| POST `/api/knowledge/initialize` | 维护教师显式调用，无请求体 | `addedNodes`、`addedEdges`、`version`。同版本重复执行时两个新增数为 0。章节缺失、重名或清单与既有编码冲突时返回 409 |

章节来自 `catalogNodes`，其中 `id` 用作知识点的 `catalogNodeId`。目录草稿内新增章节可以有仅用于本次提交的负编号，持久化后必须使用返回的数据库 ID。知识点关联接口只接受正式 ID。

## 3. 图谱查询与教学关联

| 方法和路径 | 参数 | 返回 |
| --- | --- | --- |
| GET `/api/knowledge/graph` | 可选 `courseId`，传入时须等于当前课程 | `nodes[]`、`edges[]`、`counts`。两端均可见的边才会返回 |
| GET `/api/knowledge/nodes` | 可组合 `catalogNodeId`、`keyword`、`status`、`difficulty` | 节点数组。关键词匹配名称或编码，忽略大小写。列表按编码排序 |
| GET `/api/knowledge/nodes/{nodeId}` | 路径参数为知识点 ID | 单个可见节点。找不到或当前身份不可见时返回 404 |
| GET `/api/knowledge/nodes/{nodeId}/associations` | 仅教师，按需获取 | `questions[]`、`resources[]`、`tasks[]`、`papers[]`。每项含 `id,title,kind,classId`，课程级对象的 `classId` 可为空 |

例如 `GET /api/knowledge/nodes?catalogNodeId=13&keyword=for&status=CONFIRMED` 用于选择器。节点字段包括 `id,courseId,catalogNodeId,nodeName,nodeCode,description,difficulty,level,parentId,sourceType,status`。节点的父子、前置、后续及相关关系由 `graph.edges` 的起点、终点和类型确定。

图谱的 `counts` 按节点 ID 索引。若节点 ID 是 81，读取 `data.counts["81"]` 可得四类计数。教师查看草稿时不计正式统计，关联明细为空。反向查询只返回授权对象的引用，不含解答、学生个人信息或答卷内容。以下为明细结构示例。

```json
{
  "questions": [{"id": 301, "title": "循环练习", "kind": "QUESTION", "classId": null}],
  "resources": [
    {"id": 44, "title": "循环讲义", "kind": "RESOURCE", "classId": 7},
    {"id": 44, "title": "循环演示", "kind": "VIDEO", "classId": 7}
  ],
  "tasks": [{"id": 25, "title": "随堂练习", "kind": "TASK", "classId": 7}],
  "papers": [{"id": 96, "title": "章节测验", "kind": "PAPER", "classId": null}]
}
```

普通资源与独立视频使用不同数据表，跳转时须结合 `kind` 和 `id`。按知识点跳转业务列表可传 `knowledgeNodeIds=81`。同卷多题引用同一节点只计一份试卷，同一任务直接与间接命中只计一次。

## 4. 节点和关系维护

以下写入均要求课程维护教师身份。

| 方法和路径 | 参数与语义 | 返回 |
| --- | --- | --- |
| POST `/api/knowledge/nodes` | 节点表单。名称必填，已确认节点必须有有效章节。省略 `courseId` 使用当前课程，省略编码由后端分配 | 已保存的节点，使用其 `id` 建立业务关联 |
| PUT `/api/knowledge/nodes/{nodeId}` | 局部更新。可单独提交 `{"status":"DISABLED"}` 停用，或提交 `{"status":"CONFIRMED"}` 确认 | 更新后的节点，ID 保持不变 |
| PUT `/api/knowledge/nodes/{nodeId}/chapter` | `{"previousId":13,"catalogNodeId":14}`。原章节为空时传 `previousId:null`。当前值与原值不符时返回 409。已确认节点不得解除章节 | 更新后的节点 |
| DELETE `/api/knowledge/nodes/{nodeId}` | 无请求体。存在历史或当前业务引用时返回 409，提示停用。无引用时逻辑删除并清理关系 | 无数据 |
| POST `/api/knowledge/edges` | `sourceNodeId,targetNodeId,relationType`，可选 `weight` | 边对象，含 `id`、两端 ID、类型、权重和来源 |
| PUT `/api/knowledge/edges/{edgeId}` | 可提交 `relationType`、`weight`。更换端点需通过关系删除与新增完成 | 更新后的边 |
| DELETE `/api/knowledge/edges/{edgeId}` | 边的数据库 ID | 无数据 |

新增节点请求示例使用 `POST /api/knowledge/nodes`。

```json
{
  "catalogNodeId": 14,
  "nodeName": "带条件的列表推导式",
  "description": "用条件筛选可迭代对象中的元素，并将符合条件的结果组成新列表。",
  "difficulty": "进阶",
  "status": "CONFIRMED",
  "parentId": 79,
  "prerequisiteIds": [81, 82],
  "relatedIds": [83]
}
```

- 名称最多 128 个字符，说明最多 4000 个字符。编码最长 64 个字符，首字符为字母或数字，可含点、下划线和连字符。同课程有效编码和同章节规范化名称均检查重复。
- 难度使用入门、基础、进阶、综合。状态为 `DRAFT`、`CONFIRMED`、`DISABLED`。新增默认已确认、基础难度。层级由服务端根据父节点计算。
- 更新时省略 `parentId` 保留原父节点，显式 `null` 解除父节点。省略 `prerequisiteIds` 或 `relatedIds` 时保持对应关系，显式数组替换相应集合，空数组清除。前置数组表示指向当前节点的前置知识点。
- `POST /api/knowledge/edges` 的典型请求为 `{"sourceNodeId":81,"targetNodeId":84,"relationType":"PREREQUISITE","weight":1}`。前置关系从前置指向后续，`CONTAINS` 从父指向子，`RELATED` 双向解释且按 ID 排序只存一条。权重默认 1，允许 0 至 999.99。
- 自关联、重复、跨课程、无效端点、停用节点新增关系或包含与前置各自形成环路时会被拒绝。节点表单已经创建的关系无需再次调用新增边接口。

## 5. 题库

全部接口限教师本人授权范围。每个正式题目至少关联一个有效节点。所有题型适用同一规则，教师可跨章节选择。

| 方法和路径 | 请求与返回 |
| --- | --- |
| GET `/api/questions` | 支持 `page`、`pageSize`、`classId`、`questionType`、`difficulty`、`keyword`、`catalogNodeId`、`knowledgeNodeIds`、`match`、`unlinked`。分页默认第 1 页、每页 10 题，返回 `records,page,pageSize,total` |
| GET `/api/questions/{questionId}` | 返回单个题目及知识点回显字段 |
| POST `/api/questions` | 提交题型、题干、难度、分数、有效知识点和题型对应字段，返回已保存题目 |
| PUT `/api/questions/{questionId}` | 可单独更新题干、答案、分值或知识点等，返回更新后题目 |
| PUT `/api/questions/knowledge/batch` | `{"questionIds":[301,302],"knowledgeNodeIds":[81,82]}`。整批校验后只追加缺少的关联，返回 `{"updatedCount":2}`，数值为实际发生变化的题目数 |
| DELETE `/api/questions/{questionId}` | 逻辑删除题目，无数据 |

创建单选题的请求示例使用 `POST /api/questions`。

```json
{
  "questionType": "SINGLE",
  "stem": "表达式 [i for i in range(3) if i > 0] 的值是什么？",
  "options": ["A. [1, 2]", "B. [0, 1, 2]"],
  "answer": "A",
  "difficulty": "EASY",
  "score": 5,
  "catalogNodeId": 14,
  "knowledgeNodeIds": [81, 82, 84]
}
```

题目回显包含 `knowledgeNodeIds`、同序的 `knowledgeNodeNames`、`validKnowledgeNodeIds` 和 `invalidKnowledgeNodeIds`。选项及答案的读取字段沿用 `optionsJson`、`answerJson`。题目难度与知识点难度各自独立。

| 使用场景 | 请求示例 |
| --- | --- |
| 同时包含两个知识点 | `GET /api/questions?knowledgeNodeIds=81,82&match=all&page=1&pageSize=20` |
| 包含任一知识点 | `GET /api/questions?knowledgeNodeIds=81,82`，默认 `match=any` |
| 定位未关联有效节点的旧题 | `GET /api/questions?unlinked=true`，也会命中仅有停用或无效关联的题目 |
| 只修改分数 | `PUT /api/questions/301` 提交 `{"score":7}`，保留已有知识点 |
| 将关联换成两个节点 | `PUT /api/questions/301` 提交 `{"knowledgeNodeIds":[81,84]}`。重复 ID 去重，正式题目提交空数组返回 400 |

## 6. 试卷和覆盖统计

教师只能查询和使用本人有权访问的试卷与题目。建卷时保存每题有效知识点快照，不接受客户端自报的快照替代数据库关联。

| 方法和路径 | 请求与返回 |
| --- | --- |
| GET `/api/papers` | 可选 `classId`、`knowledgeNodeIds`，匹配任一。返回试卷数组，试卷和 `questions[]` 中均有 `knowledgeNodeIds`、`validKnowledgeNodeIds` 和 `hasSnapshot` |
| POST `/api/papers` | 手动组卷。按 `questions[]` 顺序保存，每题提交 `id` 和卷内 `questionScore`，同一题不能重复。返回试卷实体 |
| POST `/api/exam-papers/generate` | 既有普通组卷入口。提交 `paperTitle,generateType,durationMinutes` 和可选知识点、题型数、难度比例等规则。现有流程从合格候选中最多取 10 题，题型数和比例尚未作为完整约束实现 |
| POST `/api/papers/ai-generate` | 原有智能组卷入口，沿用 `paperTitle,totalScore,durationMinutes,questionTypeCounts,difficultyRatios,knowledgeNodeIds` 等字段。依赖外部服务，禁止用于本阶段真实模型验收 |
| GET `/api/papers/{id}/coverage` | 单份试卷覆盖信息，按小题计算题量和分值，按节点分别统计关联题数 |
| DELETE `/api/papers/{id}` | 逻辑删除。有关联任务时返回 409 |

例如 `POST /api/papers` 提交 `{"paperTitle":"章节测验","durationMinutes":30,"questions":[{"id":301,"questionScore":7},{"id":302,"questionScore":6}]}`。以下为覆盖查询返回的 `data` 结构示例。

```json
{
  "paperId": 96,
  "questionCount": 2,
  "totalScore": 13,
  "knowledgeCount": 2,
  "chapterIds": [13, 14],
  "unlinkedQuestionCount": 0,
  "hasSnapshot": true,
  "nodes": [
    {"id":81,"nodeName":"for循环","catalogNodeId":13,"questionCount":2,"status":"CONFIRMED"},
    {"id":84,"nodeName":"列表推导式","catalogNodeId":14,"questionCount":1,"status":"CONFIRMED"}
  ],
  "questions": [
    {"questionId":301,"questionScore":7,"sortOrder":1,"knowledgeNodeIds":[81,84],"validKnowledgeNodeIds":[81,84],"hasSnapshot":true},
    {"questionId":302,"questionScore":6,"sortOrder":2,"knowledgeNodeIds":[81],"validKnowledgeNodeIds":[81],"hasSnapshot":true}
  ]
}
```

旧卷小题缺少快照时按当前题库预览，并标记 `hasSnapshot=false`。停用节点保留在历史覆盖中，有效 ID 列表和未关联题数按当前状态判定。新发布考试要求每题有完整且仍有效的快照。

## 7. 资源、独立视频与任务

资源和任务的列表返回 `records,page,pageSize,total`。当前实现沿用旧接口行为，返回筛选后的整个集合并回显分页参数，客户端不要按页重复拼接。独立视频列表直接返回数组。三个模块都可用 `knowledgeNodeIds=81,84` 匹配任一节点。

| 方法和路径 | 参数与返回 |
| --- | --- |
| POST `/api/resources` 或 `/api/resources/upload` | 教师上传文件。表单必填 `file,classId,resourceTitle,resourceType`，可选 `catalogNodeId,durationSeconds,downloadEnabled,knowledgeNodeIds`。返回资源 |
| GET `/api/resources`、GET `/api/resources/{resourceId}` | 列表可附 `classId,resourceType,keyword,knowledgeNodeIds,page,pageSize`。教师查询本人授权范围，学生按有效教学班、已发布章节和任务授权读取 |
| PUT 或 DELETE `/api/resources/{resourceId}` | 本人管理的资源。更新示例 `{"resourceTitle":"循环讲义","knowledgeNodeIds":[81,84]}`，返回资源。替换文件需通过上传流程 |
| POST `/api/videos/upload` | 教师上传独立视频，表单必填 `file,classId,title`，可选 `description,chapterTitle,durationSeconds,sortOrder,knowledgeNodeIds`。返回视频 |
| GET `/api/videos`、GET `/api/videos/{videoId}` | 可按 `classId,knowledgeNodeIds` 查询列表。教师须为上传人，学生按教学班读取 |
| PUT 或 DELETE `/api/videos/{videoId}` | 上传教师编辑或删除。编辑可提交 `{"title":"循环演示","knowledgeNodeIds":[81]}`，返回视频 |
| GET `/api/tasks`、GET `/api/tasks/{taskId}` | 列表可附 `classId,taskType,status,keyword,knowledgeNodeIds,page,pageSize`。知识点按任务直接关联和试卷间接关联并集筛选，响应中的任务字段仍表示直接关联 |
| POST `/api/tasks`、PUT `/api/tasks/{taskId}` | 教师创建或编辑本人管理班级的任务，返回任务。考试任务须指定可用的 `paperId`，非考试任务不能关联试卷。有答卷后不得换卷 |
| GET `/api/tasks/{taskId}/exam-paper` | 按任务权限查卷，含卷内分值、各题快照标记和 ID。学生仅在成绩已发布且本人有答卷时获得答案解析 |
| DELETE `/api/tasks/{taskId}` | 教师删除本人管理的任务 |

上传表单用同名字段重复传值，例如分别追加 `knowledgeNodeIds=81` 与 `knowledgeNodeIds=84`。JSON 编辑请求使用数字数组。资源、视频和任务的读取字段为 `knowledgeNodeIdsJson`，内容是 JSON 字符串或空值。省略编辑请求的知识点字段保留原关联，显式 `[]` 清空可选关联。已停用节点只可保留原引用。

普通作业的请求示例使用 `POST /api/tasks`。

```json
{
  "classId": 7,
  "taskType": "HOMEWORK",
  "taskTitle": "循环练习",
  "submitMethod": "TEXT",
  "totalScore": 10,
  "resourceIds": [44],
  "knowledgeNodeIds": [81, 84],
  "status": "PUBLISHED"
}
```

视频或阅读任务可由页面根据已选资源提供默认节点，教师确认后提交。新考试可提交 `{"classId":7,"taskType":"EXAM","taskTitle":"章节测验","paperId":96,"submitMethod":"ONLINE","totalScore":13,"status":"PUBLISHED"}`。未提交知识点数组时按快照汇总去重，手动数组优先。草稿发布或换卷时重新校验，已有直接关联不会因改标题而重新推导。

## 8. 既有 AI 入口和错误处理

教师可见原有 `POST /api/ai/knowledge-graph-draft`，请求字段为 `courseId`，返回草稿 `nodes,edges`。草稿中的编码只用于描述候选结构。选择暂存章节后调用普通业务接口 `POST /api/knowledge/drafts` 获取真实 ID，仍需维护教师逐项确认。`POST /api/ai/knowledge-extract` 接收 `resourceId`，当前为待处理占位结果，不能据此认定已生成正式知识点。上述接口无需参与课程初始化。

| 码值 | 典型情形 | 客户端处理 |
| --- | --- | --- |
| 200 | 操作成功 | 使用返回的正式 ID，保存后刷新关联数据 |
| 400 | 无效章节、节点、状态、难度、权重、空题目关联、重复选题、无效快照 | 显示服务端提示，保留表单并更正输入 |
| 401 | 未登录或登录失效 | 重新登录后加载当前账号的图谱 |
| 403 | 不是维护教师、学生请求教师数据、跨教师或教学班访问 | 停止写入，按当前权限显示可用功能 |
| 404 | 节点、边、试卷、资源或任务不存在或不可见 | 重新读取可见范围 |
| 405 | HTTP 方法与路径不匹配 | 核对接口路径和请求方法 |
| 409 | 编码、同章节名称、重复关系、循环、父节点冲突、引用保护、目录版本过期、章节已移动 | 刷新后核对冲突。已有引用时优先停用 |
| 5001 | 题目不存在或当前教师不可访问 | 刷新本人题库 |
| 5003 | 自动组卷合格候选不足、任务没有可用试卷 | 补充有效关联或重新选择试卷 |
| 500 | 服务异常、无法读取初始化清单或外部服务未配置等 | 保留错误状态，不能回退到虚构节点或显示成功 |

接口定义见 `backend/src/main/java/com/smartcourse/backend/controller/` 下的 `KnowledgeController`、`CourseController`、`QuestionController`、`ExamPaperController`、`ResourceController`、`VideoController` 和 `TaskController`。具体关联口径见 [知识图谱数据结构及关联说明](02-知识图谱数据结构及关联说明.md)。

## 9. 版本与题库统计

教师课程信息的 `knowledgeVersion` 对应课程基础清单版本。未初始化时为空或缺省，完成本次初始化后为 1。Web 确认初始化后刷新图谱，服务再次收到同版本请求也不会重建。

题库列表 `usageCount` 统计授权范围内已发布的任务引用数，未发布的试卷不计为任务。`answeredCount` 为具有正误结果或可判定小题得分的记录数。没有判分依据时省略 `successRate`，Web 显示“—”。该字段不能直接用作知识点掌握率。
