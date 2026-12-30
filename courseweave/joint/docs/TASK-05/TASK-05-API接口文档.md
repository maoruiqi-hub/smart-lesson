# 视频学习 API

面向 Web 和其他需要学情数据的子项目。后端入口为 VideoStudyController，统一前缀 `/api/video-study`。使用项目既有 Bearer 登录认证。所有查询必须提供 classId，学生只读本人，教师仅管理有权教学班。学生身份来自登录态。不得从 URL 里的 userId 推断权限。分析和 Excel 仅教师可用。查询均为只读。

JSON 请求使用 application/json。正常响应为 `{"code":200,"message":"success","data":...}`。下文仅列 data 或其中主要字段，省略个人标识和长数组。客户端同时检查 HTTP 状态与业务 code。400 表示参数、时间、倍速、资源类型或区间无效，401 表示登录异常，403 表示班级、账号、任务、会话、成绩状态或资源权限不符，409 表示版本冲突、会话关闭、重复标注或不允许手工提交。更新前刷新可获得新版本。无分母、无合适成绩和不可计算的值为 null，列表无记录为 []。时长、位置默认秒，含 Ms 的字段为毫秒，绝对时间戳为 Unix 毫秒，任务日期为北京时间，百分比范围 0 至 100。

## 公共参数

|查询字段|类型|用途|
|---|---|---|
|classId|long 必填|当前教学班，所有接口均需提供|
|asset|string|RESOURCE:70001 或 VIDEO:70001，详情必填。写操作放正文|
|taskId|long|选定视频任务，查询与任务时段求交。省略按资源统计|
|studentId|long|教师下钻到班内某人，学生不能指定别人，关联分析不接受|
|since、until|long|可选起止时间戳，含开始不含结束。默认从可用记录起至现在，分析上限另受开考时间约束|
|chapterId、nodeId|long|当前课程章节、TASK-02 知识点，按视频关系筛选|

资源 Asset 包含 key、title、url、revision、duration、chapterId、chapter、nodes、markers、tasks。nodes 元素为 id、name。tasks 含 id、title、threshold、start、deadline、monitored、status。monitored 说明是否由后端按覆盖自动提交。

进度 Progress 包含 covered 去重覆盖、content 累计内容、repeated 重复内容、seconds 实际有效播放、percent 覆盖百分比、complete 达标、sessions 有效会话数、reviews 复习会话数、first 和 last 现实时间、farthest 最远媒体位置，以及 watched、gaps、repeatedRanges 三组 {start,end} 区间。无记录时秒数为 0，首次和末次时间为 0。未知时长无覆盖百分比。

## 1. GET /api/video-study

学生查个人视频列表、最近视频与报告，教师查资源、章节、趋势和可分析考试。支持公共查询字段。例 `?classId=700`。

```json
{"classId":700,"people":30,"active":29,"assigned":12,"meanCompletion":26.67,"meanCoverage":50.5,"meanSeconds":404.79,"completed":96,"legacyRows":3}
```

另有 videos、chapters、trend、exams。教师整班概览还返回 outstanding，每条含 person、count 未完成视频数、coverage 未达标视频加权覆盖率、remaining 剩余内容秒数、last 最近学习时间戳、deadline 最早截止日期。只统计已布置、时长有效的未达标资源。个人、学生视角返回空数组。videos 每项包括 asset、threshold、stats、mine、topics、latest。mine 只在个人视角返回。topics 的 coverage 为标注片段覆盖率，mastery 为考核掌握度，questions 为题数。章节包括视频数、布置数、内容覆盖率、完成率、总有效秒数和掌握度。trend 返回有学习记录的日期 day、seconds、students、sessions、completed，前端在选定日历范围补齐无活动日期。exams 为已发布且有开考时间的考试、测验，学生返回空数组。completed 为人和视频的达标组合数，不能作为完成人数。

## 2. GET /api/video-study/detail

例 `?classId=700&asset=RESOURCE:70001&step=10&page=1&pageSize=12`。学生看本人，教师可查看班级或加 studentId 下钻。支持公共字段和下表。无观看者也按有效名单生成行。

|字段|类型和用途|
|---|---|
|step|int 秒，可取 5、10、15、30、60。省略时按视频长度选择 10、30 或 60|
|page、pageSize|int，默认 1、12，每页最多 100|
|keyword|string，学生姓名或学号子串|
|status|string，DONE 达标、NEW 未开始、ACTIVE 学习中、LOW 覆盖低于 50%、INCOMPLETE 未达标|
|left、right|int 秒，矩阵显示范围，按相交片段筛选。时间轴返回全长供页面定位，时间轴导出按所选范围|

```json
{"video":{"threshold":90,"stats":{"expected":30,"started":24,"completed":13,"learning":11,"untouched":6,"completion":43.33,"average":59.87,"meanSeconds":59.34}},"total":30,"step":10,"timeline":[{"start":0,"end":10,"expected":30,"viewers":24,"covered":240,"rate":80,"content":330,"repeated":90,"reviewers":9,"average":8}]}
```

rows 每行含 person {id,name,number}、progress 和 cells。cells 结构同 timeline，分母为该学生一人。total 为筛选后的学生数，名单搜索不改变整班时间轴。个人视角另有 position 续播秒数、history 有效片段列表，含 student、session、start、end、began、ended，班级视角不返回个人 history。无效粒度和页码拒绝，时长超过一天不计算时间轴。

## 3. POST /api/video-study/sessions?classId=700

仅学生。正文 asset 和 revision 为必填字符串，从概览或详情获取。可选 taskId 为 long，studentId 无需传。示意值用尖括号，不能原样复用。

```json
{"asset":"RESOURCE:70006","revision":"<当前版本>","taskId":71223}
```

返回示例 `{"session":"<本次会话>","serverTime":1798390800000,"position":9.7,"progress":{"percent":49.49,"complete":false}}`。服务端检查任务引用和有效时长，会话绑定本人和教学班。断点按人、班、资源版本共享，进度另按任务计算，过期请重新打开。

## 4. POST /api/video-study/events?classId=700

仅会话本人。完整事件示意如下。began、ended 为按 serverTime 校正后的实际播放起止时间戳。fromMs、toMs 是媒体位置。positionMs 是退出、暂停或拖动后的断点，可与 toMs 不同。五个时间字段均为 long 毫秒。

```json
{"session":"<本次会话>","eventKey":"1","began":1798390800000,"ended":1798390803000,"fromMs":0,"toMs":6000,"speed":2,"positionMs":6000,"close":false}
```

session 为字符串，eventKey 为会话内 1 至 64 个字母、数字、下划线或短横线，重试必须保持相同。speed 为 double，支持 0.5、0.75、1、1.25、1.5、2。close 是布尔值，离开时置 true。断点事件要求两个时长都为零。单段最长 30 秒，其他校验见统计规则。不接收客户端自报完成率。

返回示例 `{"duplicate":false,"closed":false,"position":6,"progress":{"covered":6,"seconds":3,"percent":40,"complete":false}}`。重试相同事件返回 duplicate=true，不重复记账。收到成功响应再清除队首。有效片段可触发任务达标检查。

## 5. PUT /api/video-study/markers?classId=700

仅有权限的教师。新增示例 `{"asset":"RESOURCE:70003","revision":"<当前版本>","nodeId":37,"start":2,"end":10}`。start、end 是 double 秒，节点 long 必须已经关联到该视频。编辑同时传原标注 id。删除传 asset、revision、id、remove=true。禁止越界、无效版本、重复区间和跨班编辑。返回当前版本全部标注，例如 `[{"id":1,"nodeId":46,"name":"函数定义与调用","start":0,"end":57.75}]` 为另一资源的返回结构。最后一个删除后返回空数组。

## 6. GET /api/video-study/analysis

仅教师。例 `?classId=700&examId=21&metric=coverage`。examId 为必填 long，指独立考试的任务 ID。metric 为字符串，可取 coverage（默认）、completion、seconds、repeated、reviews、node、chapter。后两者分别必传 nodeId 或 chapterId。支持公共范围过滤，拒绝单人模式。seconds、repeated 的横轴 x 单位为分钟，points 中 seconds、repeated 仍为秒。

```json
{"examId":21,"metric":"coverage","total":30,"excluded":{"缺考或未交":1},"stats":{"pearson":0.0477438537140454,"spearman":0.03491675023284173,"slope":0.05299576661249178,"intercept":65.23181866810258,"meanX":59.39,"meanY":68.38,"medianCoverage":57.92,"medianScore":70,"message":"较弱正相关"}}
```

另含 exam、since、until 和 points。每点含 person、x、score、coverage、completion、seconds、repeated、reviews、questions。groups 和 quadrants 为覆盖率分组、中位数交叉分组。各组含 label、count、mean、median、passRate、seconds。分组依据、排除规则见关联说明。样本少于 10 或变量为常量时相关系数与拟合参数为空，显示 message。

## 7. GET /api/video-study/export

仅教师。例 `?classId=700&asset=RESOURCE:70001&type=students&status=INCOMPLETE`。必传字符串 type。videos 导出视频完成情况，支持标题 keyword。chapters 导出章节。students 和 timeline 必传 asset，使用详情筛选，学生名单导出全部命中行。analysis 必传 examId 并支持上述 metric。成功返回 XLSX 二进制流及 Content-Disposition 文件名，空数据保留表头。失败按 JSON 错误处理，不把错误响应保存为工作簿。

## 复用任务与成绩服务

`POST /api/tasks` 新增可选 videoThreshold，整数百分比 1 至 100。taskType=VIDEO、resourceIds 为非空通用视频资源 long 数组。沿用 classId、creatorId、taskTitle、status、catalogNodeId、knowledgeNodeIds、startAt、deadlineAt、totalScore、submitMethod 和 scoreComponent 等既有字段。例 `{"classId":700,"creatorId":41001,"taskTitle":"列表索引练习","taskType":"VIDEO","status":"PUBLISHED","resourceIds":[70006],"knowledgeNodeIds":[37],"videoThreshold":80,"totalScore":10,"submitMethod":"ONLINE","scoreComponent":"","allowLateSubmit":false}`。返回任务对象，含 id 和 videoThreshold。显式阈值任务不允许学生手工提交。教师通过 [TASK-04 发布接口](../TASK-04/发布与更正接口.md) 发布成绩。

学生首页、周概览、学习报告复用个人有效播放投影，继续学习可返回 asset 和 link，报告及周概览增补 studySeconds、weeklyStudySeconds，保留小时字段。旧日志接口供兼容，第三方新接入请采用上述七个接口。任何跨项目传输都应保留登录权限边界，按需使用班级汇总，不向学生转发教师名单、逐人明细或工作簿。
