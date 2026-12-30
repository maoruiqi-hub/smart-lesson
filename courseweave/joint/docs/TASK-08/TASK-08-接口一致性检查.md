# TASK-08 接口一致性检查

## 核对范围
主应用运行时 /v3/api-docs 从最初 201 个操作增加到 205 个，最终为 167 条路径、221 个 schema。按方法和路径与最终解压启动实例逐项比较，差集为空。接口索引 205 行。覆盖默认 Spring 配置，不含可选 Kingbase profile。所有 $ref 均能在文件内解析。前端 29 个 API 模块按方法和直接字符串、模板路径解析，154 个可识别方法和路径均匹配。按变量拼装的路径不计入这个数量，另参考请求包装测试、浏览器网络记录和源码。并非全部端点都实际写入过测试数据。

## 发现及处置
- 后端多个 Java 嵌套同名记录曾共享 Filter、Review 和 Stats，导致成绩筛选和复核请求文档串用。启用 springdoc.use-fqn，@ParameterObject 展开 ModelAttribute。成绩簿实际接收 classId、keyword 等 11 个查询参数，视频明细展开 15 个参数。会话令牌从错误的 JWT 描述修正为 Session token。
- 旧包装声明 /api/courses/outline/import，页面实际通过 POST /api/ai/course-catalog-draft 提交 courseId 和 file。旧包装无调用者，清理后保留真实页面导入，更新两组不访问网络的测试。未真实调用生成。
- 交付 OpenAPI 保留运行时路径和方法，补充动态 Map 的典型规则结构、CSV 目标班级、评分标准、认证豁免和下载类型。POST /api/ai/review、/api/ai/recommendations、/api/ai/knowledge-extract 为兼容旧路由，明确返回 501，不可用作正式业务入口。
- 浏览器发 Authorization Bearer，服务端从认证上下文校验。过滤层 HTTP 403 与业务层 HTTP 200、code 403 都要处理。未发布反馈业务 409，关闭生成业务 503，视频导出漏传 type 时 400，补传 videos 后成功。部分动态字段只在相应任务类型或公开标记下返回。

## 子项目二
GET /api/teacher/insights/classes/{classId} 返回班级、课程、学期、有效人数、分布、趋势、章节、知识点和等级人数。追加 /students/{studentId} 只返回授权成员已发布成绩及知识点证据。/videos 只读视频汇总。/association 以 examId 和 metric 取统计、分组和排除原因。实际验证有视频的旧隔离库和无视频的新演示库。后者 30 人有效成绩均值 68.86，学生 700001 发布记录 5 条，视频为空，不生成假数据。无身份、外班教师、学生角色、目标班无此成员分别验证拒绝。未开放新的机器账号或匿名查询。

## Dify 核查
本机目录 D:/Dify/dify/docker 可见，Compose 指向 1.15.0，PostgreSQL 数据目录仍存在。已安全拉起 Docker Desktop 引擎检查，当时上下文未列出容器。http://localhost/apps 未连通，/v1 不能作为已运行证据。未执行初始化、删卷、拉新栈或在线导入。实际在线版本、已配置的模型、工作空间、旧聊天应用及六个工作流是否存在、草稿和发布状态、实际调用历史均未证实。

聊天走 /chat-messages。六个业务路由走 /workflows/run，变量依次为 course_context、catalog_context、paper_context、recommendation_context、grading_context、homework_context。考试与作业 DSL 位于 delivery/dify，格式 0.4.0。简答 8 节点 7 连线，报告 10 节点 9 连线。检查起始变量、分支、单个 LLM、结果检查、result 字符串输出，并本地执行代码节点样本。没有把静态格式核对当成真实导入。四条旧工作流及聊天未获得在线导出，交付保留适配器和接入说明。

## 检查入口
正式说明见 [接口文档](../API接口文档.md)、[子项目二](../子项目二数据对接说明.md) 和 [机器清单](../../delivery/openapi.json)。正文包含响应片段、计分公式、字段说明、错误码、无数据处理和调用示例。公开文档中的凭证均为占位符。
