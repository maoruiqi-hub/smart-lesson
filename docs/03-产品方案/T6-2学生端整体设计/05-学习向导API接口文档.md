# 学习向导 API 接口文档

学生 Web 端通过本平台的登录会话请求数据。Spring Boot 根据当前学生与课程读取两组服务，密钥仅保存在服务端。独立演示使用本地课程和成绩，无需教师端在线。外部接口的字段类型、必填项、响应样例和错误格式见 [OpenAPI 3.0.3](学习向导.openapi.json)。

## 调用约定

以下六项均为 GET，请求路径相对各自的服务根地址。根地址应带实际部署的上下文路径。配置令牌后以 `Authorization: Bearer <token>` 发送。标识使用字符串，时间用含时区的 ISO 8601，媒体时间用秒，百分数取 0 至 100。成功返回 `{"code":200,"data":...}`，空列表用 `[]`。成绩适配器也兼容无外层包装的 JSON。

| 数据方 | 服务端环境变量 | 说明 |
| --- | --- | --- |
| 子项目一 | `T62_CURRICULUM_URL`、`T62_CURRICULUM_TOKEN` | 根地址为空时使用本地课程服务 |
| 子项目三 | `GUIDE_ASSESSMENT_BASE_URL`、`GUIDE_ASSESSMENT_TOKEN`、`GUIDE_ASSESSMENT_MODE` | 模式可选 `local`、`auto`、`remote`。默认连接与读取超时分别为 2 秒、4 秒 |

## 子项目一提供课程结构、能力和资源

| 请求 | data 中需要提供的内容 | 学生端用途 |
| --- | --- | --- |
| `/api/knowledge-graph?courseCode=1` | `courseCode`、`graphVersion`、`nodes`、`edges`。节点含 `knowledgePointId`、`name`、`description`、`chapter`、`importance`、`lessonNo` | 按章节浏览，结合学生实际掌握度着色 |
| `/api/ability-map?courseCode=1` | `abilityPoints` 中给出 `abilityPointId` 和 `name`，`mappings` 用 `abilityPointId` 与 `knowledgePointId` 关联 | 由能力维度回到具体知识点。未评估点不按 0 分处理 |
| `/api/resources?courseCode=1` | 数组，每项给出 `resourceId`、`title` 和媒体字段 | 资源中心与上传资料入口 |
| `/api/courses/1/lessons` | 数组，每项给出 `lessonNo`、`lessonTitle` 和媒体字段 | 课时目录与课内视频入口 |

先修边的 `fromKnowledgePointId` 指向 `toKnowledgePointId`，`relationType` 填 `prerequisite`。例如索引 101 是列表切片 102 的先修点。掌握度为空表示未评估，低于 60 表示薄弱，60 至 84 为学习中，85 及以上为已掌握。

媒体字段包括 `resourceType`、`canOpen`、`durationSec`、`kpIds`、`contentKey`、`expiresAt` 和 `segments`。以下是视频片段对象，须满足 `0 ≤ startSec < endSec ≤ durationSec`。

```json
{"kpId":"102","title":"右边界","startSec":120,"endSec":150}
```

资源 701 与课时 8 可以共用 `contentKey`。列表合并展示同一媒体，进度按来源 `kind` 和 `id` 分开记录。本平台还需能按编号读取相应课时、资料与媒体文件。视频任务的时长、绑定和完成阈值由 `t62_study_material`、`t62_study_binding`、`t62_study_policy` 提供。

## 子项目三提供学生成绩和知识点得分

| 请求 | data 中需要提供的内容 | 学生端用途 |
| --- | --- | --- |
| `/api/v1/students/7701/results?courseCode=1` | `studentNo`、`courseCode`、`gradeVersion`、`results`、`nextCursor` | 正式成绩趋势、任务明细、评语与待处理记录 |
| `/api/v1/students/7701/knowledge-scores?courseCode=1` | 相同学生、课程与版本，以及 `kpScores` 数组。每项含 `kpId`、`name`、`scorePct`、`sampleCount`、`wrongCount`、`updatedAt` | 计算知识点得分缺口，解释推荐原因 |

单条任务成绩示例如下。

```json
{
  "taskNo": "492", "taskName": "切片的边界", "submissionId": "782",
  "attemptNo": 1, "revision": 2, "status": "graded", "published": true,
  "score": 11, "maxScore": 20, "scorePct": 55, "kpIds": ["102"],
  "gradedAt": "2026-12-16T14:00:00+08:00",
  "feedback": "右端下标本身不取，可以用 a[1:4] 验证。"
}
```

- 首次请求省略 `cursor`，后续取上一页 `nextCursor` 单次编码后请求。空值表示结束。跨页版本冲突、游标重复或第 50 页仍有下一页时，拒绝拼接本批数据。
- `published` 为布尔值 `true` 且 `status` 为 `graded` 或 `published` 才进入正式趋势。相同提交取最高 `revision`，同版本撤回优先。`withdrawn`、`revoked`、`superseded` 或 `withdrawn:true` 表示失效。有效记录按评分时间、提交次数、修订号选取。保留真实 0 分，不把待批改计成 0 分。
- 学号或课程不匹配时拒收对应数据。知识点版本冲突时保留可用任务成绩并提示同步异常。多知识点任务的总分不能直接当成每个点的得分。
- `local` 读取本地成绩。`auto` 在配置外部地址后优先读取外部服务，失败时先用注明时间的缓存，再用标有备用来源的本地记录。`remote` 无缓存时报告暂时无法同步。路径可分别通过 `GUIDE_ASSESSMENT_RESULTS_PATH` 和 `GUIDE_ASSESSMENT_KNOWLEDGE_SCORES_PATH` 替换，保留 `{studentNo}` 占位符。

## 本平台怎样生成学习建议

近 30 天知识点得分缺口占 40%，当前掌握度缺口占 30%，可提交的待办占相关任务比例的权重为 20%，近七天的资源行为占 10%。各项归一化后加权，缺失项退出分母。行为取片段回看次数除以 2 或材料访问次数除以 3 的最大值，上限为 1。排序还会考虑先修关系、刚完成的专项和跳过反馈。模型从真实候选中选择学习方法。模型不可用时保留规则建议，参考答案由题库提供。

下列路径统一加 `/practical-training/api/student`，使用当前学生的 Session。接口返回 HTTP 状态和业务 `code`，客户端需同时检查。401 表示需登录，403 表示无权读取，404 表示记录不存在，409 表示版本或重复提交内容冲突。

| 方法与路径 | 用法 |
| --- | --- |
| `GET /study?courseCode=1` | 学习记录、图谱、资源、任务、近期练习。`unavailable` 标记暂不可用的部分 |
| `GET /study/tasks?courseCode=1`、`GET /study/tasks/{taskNo}` | 本课可见任务和本人提交记录 |
| `GET /study/mistakes?courseCode=1` | 按题目来源回看个人错题 |
| `GET /guide/home?courseCode=1` | 返回 `progress`、`trend`、`taskCounts`、`urgentTasks`、`focus`、`sourceStatus` 和 `version` |
| `GET /guide/grades?courseCode=1&taskNo=492` | 读取成绩与评语，省略 `taskNo` 查看全课 |
| `POST /guide/refresh` | 传 `courseCode`、首页的 `version.key` 作为 `version`，以及 `actionId`。遇 409 重新读取首页 |
| `GET /guide/recommendations/{recId}` | 读取推荐进度与原建议。只更新当前课程和版本对应的建议 |
| `POST /guide/recommendations/{recId}/feedback` | 传本条建议的 `actionId`、可选 `stepId` 及 `event`。支持 `open`、`skip`、`helpful`、`unhelpful` |
| `POST /study/events/batch` | 一批 1 至 100 个事件。相同事件标识和内容重发仅计一次，内容不同返回 409 |
| `POST /drills` | 传 `courseCode`、`kpId`、`actionId` 和可选的 `recId`。绑定塔局时同时给出 `runId` 与 `nodeId`。题包有效期 30 分钟 |
| `POST /drills/{drillId}/submit` | 传 `actionId` 和三项 `answers`。每项含 `questionId`、`studentAnswer`，多选用数组，单选和填空用字符串 |
| `GET /drills/receipts/{attemptId}` | 只允许本人读取已批改的专项回执 |

以下播放事件记录在 1 倍速下观看 30 秒。复现时使用实际播放时间和新事件编号。

```json
{
  "courseCode":"1", "kind":"upload", "id":"701", "sessionId":"view-1",
  "events":[{"eventId":"span-1", "type":"play_span", "fromSec":120, "toSec":150,
             "rate":1, "activeMs":30000, "at":"2026-12-25T09:00:30+08:00"}]
}
```

每 30 秒为一个统计窗口，一次连续播放达到窗口的 80% 计一遍。回看数为遍数减一，最低为 0。有效时长取覆盖区间并集。看两遍 120 至 150 秒后，`uniqueSec` 为 30，`replayWindows` 中该段 `replays` 为 1。180 秒视频按 90% 完成时还需观看 132 秒未覆盖内容。

更多请求细节见[塔局接口](../T62-A-塔局接口.md)、[课程与行为接口](../T62-B-课程与行为接口.md)和[成绩与推荐接口](../T62-C-成绩与推荐接口.md)。六份外部响应已经过本地 HTTP 样例验证，其他组正式服务尚未联调。
