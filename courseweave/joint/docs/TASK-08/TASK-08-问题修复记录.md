# TASK-08 问题修复记录

按独立根因归并 18 项。01 至 12 及 18 已处理，13 至 17 保留限制。测试中的旧期望、构建错误、缺少 npm 缓存和 Word 目录空白页分别在关联事项中处理，不重复计数。

|编号|优先级与复现|根因和影响|修改位置|处理方式|回归结果|
|---|---|---|---|---|---|
|01|P1 子项目二希望按班和个人读取学情|原请求分散、包含面向教师的多余明细|controller/InsightsController.java|共用正式成绩、掌握度、视频和关联服务，新增四项只读投影|两套隔离数据均实际调用，未登录、非任课教师和学生被拒|
|02|P2 可选兼容模块旧票据容易预测|单独登录逻辑与主站鉴权不同|config/SecurityConfig、TicketAuthenticationFilter、kingbase/controller/KbUserController|缩小放行范围，登录发随机票据并验证|身份测试通过。实际 Kingbase 引擎未连接|
|03|P1 兼容任务接受请求体指定的身份和不合理分数|未严格校验教师归属、提交期、本人和分数|kingbase/controller/KbTaskController、PlatformServiceControllerTest|主站会话配合 ClassAccess 和分值校验。旧测试曾以 80 满分给 88 分|超分拒绝，78 分成功，关闭期提交拒绝|
|04|P2 批量建号使用相同口令|同一初始值容易造成串号|TeacherStudentController、TeacherStudentsView.vue、teacherStudents.ts|逐账号随机值，持久化编码，创建时仅一次展示，关闭清空|解压版两条新账号初始值不同，新账号可登录，列表无明文。没有强制首次改密，必须提醒用户修改|
|05|P2 两个模块的 Filter、Review、Stats 在文档里重名|同名嵌套类型合并，筛选条件显示错误|BackendApplication、GradebookController、VideoStudyController|使用全限定类型，显式展开查询参数|模式数从 199 到 221，成绩簿 11 个、视频明细 15 个查询参数，编译中漏导入和重复注解均已修复|
|06|P2 认证示例将令牌标成 JWT|客户端可能尝试错误解析，部分示例与短口令碰撞|OpenApiConfig、ApiRequests、旧文档、相关测试|改为会话票据、凭证占位符，测试验证码改用独立样例|运行服务与 OpenAPI 一致，交付明文凭证扫描无命中|
|07|P2 前端曾声明不存在的课程大纲路径|旧课程包装函数与页面真实调用不一致|frontend/src/api/courses.ts、apiCoreWrappers 与 apiExplicitExpansion 测试|清理无调用者的旧包装，保留页面实际导入入口，改测 courseId、文件、超时|154 个可静态识别的方法与路径组合全部匹配，Vitest 通过|
|08|P3 断网时空图损坏、头像外发标识|页面依赖外部图像服务|StudentQaView、StudentResourcesView、StudentTasksView、TeacherProfileView|本地空状态和姓名首字|离线走查，答疑空图正常|
|09|P3 主辅页面配色和信息密度跳变|蓝色渐变、阴影、资源类型直接显示枚举|TeacherQaView、学生答疑、资源、任务、StudentHomeView|收敛主色、边框、圆角和资源名|工作台与答疑浏览器复核|
|10|P3 宽表无法判断还有可滚动列|全局屏蔽滚动条，低高度页面留白较大|frontend/src/style.css|恢复滚动提示，分页换行，紧凑屏减少纵向留白|三个分辨率下四页复查无页面横向溢出|
|11|P1 新环境缺完整空库起点|阶段 SQL 依赖前一版本，不能直接用于空库|delivery/database、backend/config/application-defaults.properties.example|新库 DDL、课程数据与演示数据分离，凭证由本机输入，默认关闭模型|新建正式基础库和演示库均通过，非空拒绝。旧库未迁移|
|12|P4 源码交付依赖原配置及测试样本|原配置含本机私密信息，离线 npm 缓存不全|源码 ZIP、合成解析测试样本、部署说明|独立白名单打包，按锁文件安装，补齐说明和文档索引|新路径启动、登录、812 项自动化测试通过。调整 Word 目录间距消除空白页|
|13|P1 Gemini 实际报告响应|历史真实响应未通过 Java 校验|TASK-07 测试记录、GradingDesk|保留拒绝与人工流程，未绕开证据校验|Mock 通过。未复测真实供应商，不能承诺真实报告成功|
|14|P2 Dify 工作空间|本机引擎无可启动容器，仅见配置和现存数据|delivery/dify|离线校验两份 DSL 和旧路由协议，保护数据卷|在线画布、导入及发布状态未验证|
|15|P2 可选 Kingbase 与旧库迁移|无同版本运行实例和可安全重放的完整旧库链|database/migrations、Kingbase 兼容模块|提供迁移说明和回滚路径|H2 与 MySQL 新库已测，不外推到旧库或 Kingbase 实例|
|16|P4 未发现可信 RAR 写入程序|老师要求的扩展名不能由 ZIP 替代|delivery/源码.zip|按用户备用规则交付真实 ZIP|解压和校验通过，RAR 未生成|
|17|P4 全新演示库没有随包视频与原报告附件|自动审批拒绝复制内部媒体和原附件|README、database、解析测试夹具|使用隔离环境验收媒体与报告，交付仅保留合成单元测试文字，示例库不引用缺失资源|原环境播放、拖动和解析通过，新环境需自有媒体才能展示时间轴|
|18|P1 连续刷新时偶发 HTTP 500|主库配置使用无池数据源，每次操作建立新 JDBC 连接，日志 SQLState 08S01|kingbase/config/PrimaryDataSourceConfig.java|主库复用项目已引入的 HikariCP，绑定 spring.datasource.hikari，容器关闭时释放|同一浏览器脚本和新库回归见测试报告。未改 OS、MySQL 限制或可选 Kingbase 连接方式|

旧通用 AI 入口保留明确的 501 状态，未计为可用接口。隔离历史题 #1 没有可信绑定，现有待补充筛选及候选过滤有效，未猜测或写回知识点。这里属于核查边界，不按已修复问题重复统计。
