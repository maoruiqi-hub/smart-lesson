# TASK-08 原始任务书逐项验收表

验收环境为独立测试库和新建空库。模型建议截图来自本地协议模拟，正文、成绩和权限沿用真实服务。测试证据按同一模块复用，截图用于说明入口与显示效果，数值和权限以测试报告为准。

已通过 58 项，修复后通过 15 项，部分通过 7 项，环境限制未验证 1 项，用户明确排除 1 项。

|编号|原始要求|功能|教师入口|学生入口|后端接口|前端模块|后端实现|数据来源|测试方法|预期结果|实际结果|证据|状态|分类|
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
|01|整个 Web 系统保持 Python 单课程体系|课程与教学班|课程建设 / 班级管理|课程学习|GET /api/course、/api/classes|courses / classes|PythonCourseService|course、teaching_class|PythonCourseIntegrationTest，跨班调用|全局课程唯一，教学班可多选|单门 Python，基础库 course=1|[截图](screenshots/02-Python课程.png)|已通过|A|
|02|多教学班切换正确|课程与教学班|课程建设 / 班级管理|课程学习|GET /api/course、/api/classes|courses / classes|PythonCourseService|course、teaching_class|PythonCourseIntegrationTest，跨班调用|切换后数据与当前班级匹配|700、701 分别查询，演示 02 班可展示空态|[截图](screenshots/02b-课程章节.png)|已通过|A|
|03|不同教师之间的数据权限正确|成员与权限|学生管理|我的教学班|GET /api/teacher/insights/classes/{classId}|classes / teacherStudents|ClassAccess、SessionTokens|class_student、会话|TeachingIsolationTest、GradeScopeIntegrationTest 与越权请求|非任课教师拒绝|异班教师获取概览或关联被拒，业务码 403|[截图](screenshots/11-教师成绩管理.png)|修复后通过|A|
|04|不同教学班的数据相互隔离|成员与权限|学生管理|我的教学班|GET /api/teacher/insights/classes/{classId}|classes / teacherStudents|ClassAccess、SessionTokens|class_student、会话|TeachingIsolationTest、GradeScopeIntegrationTest 与越权请求|同一学生跨班记录独立|同教师不同班与跨班成员按范围隔离|[截图](screenshots/11-教师成绩管理.png)|已通过|A|
|05|不同学生的数据相互隔离|成员与权限|学生管理|我的教学班|GET /api/teacher/insights/classes/{classId}|classes / teacherStudents|ClassAccess、SessionTokens|class_student、会话|TeachingIsolationTest、GradeScopeIntegrationTest 与越权请求|拒绝代查及代交|学生不能访问教师接口，个人范围与附件隔离用例通过|[截图](screenshots/11-教师成绩管理.png)|修复后通过|A|
|06|知识图谱使用统一数据库来源|知识图谱|知识图谱|课程学习|GET /api/knowledge/graph|knowledge|KnowledgeGraphService|knowledge_node、knowledge_edge|KnowledgeGraphIntegrationTest 与节点检索|前后端节点标识一致|同源 128 个有效节点，基础库 255 条关系|[截图](screenshots/03-知识图谱.png)|已通过|A|
|07|知识点支持真实管理|知识图谱|知识图谱|课程学习|GET /api/knowledge/graph|knowledge|KnowledgeGraphService|knowledge_node、knowledge_edge|KnowledgeGraphIntegrationTest 与节点检索|新增修改后回读|节点管理集成测试及页面检索通过|[截图](screenshots/04-知识点检索.png)|已通过|A|
|08|知识点关系正确|知识图谱|知识图谱|课程学习|GET /api/knowledge/graph|knowledge|KnowledgeGraphService|knowledge_node、knowledge_edge|KnowledgeGraphIntegrationTest 与节点检索|合法引用且防止循环|图谱关系校验及下钻测试通过|[截图](screenshots/03-知识图谱.png)|已通过|A|
|09|正式可用题目全部具有有效知识点关联|题库|题库组卷|考试答题|GET /api/questions|questions|KnowledgeBindingService、QuestionBankService|question、question_knowledge|QuestionBankIntegrationTest，实测单题闭环|无有效标签不得入卷|基础 300、演示 306 题无失联。旧库 1 道个人题待补充，已排除|[截图](screenshots/06-题目知识点关联.png)|已通过|A|
|10|题库支持真实增删改查|题库|题库组卷|考试答题|POST /api/questions|questions|KnowledgeBindingService、QuestionBankService|question、question_knowledge|QuestionBankIntegrationTest，实测单题闭环|持久化并可移除|新增题 316，更新为 6 分，删除后再导入|[截图](screenshots/05-题库管理.png)|已通过|A|
|11|题库支持多条件筛选|题库|题库组卷|考试答题|GET /api/questions|questions|KnowledgeBindingService、QuestionBankService|question、question_knowledge|QuestionBankIntegrationTest，实测单题闭环|条件按交集命中|题型、难度、关键字与节点组合命中 1 条|[截图](screenshots/05-题库管理.png)|已通过|A|
|12|题库导入及导出可用|题库|题库组卷|考试答题|POST /api/questions/import|questions|KnowledgeBindingService、QuestionBankService|question、question_knowledge|QuestionBankIntegrationTest，实测单题闭环|预检无写入，确认可回读|单题导出 2 行，预检 1 合法、0 写入，确认导入 1|[截图](screenshots/05-题库管理.png)|已通过|A|
|13|手动组卷正常|组卷|题库组卷 / 手动或自动|—|POST /api/papers|papers / paperRules|PaperSelection、PaperEditingService|exam_paper、试题篮|PaperEditingIntegrationTest，逐项核对配额|题号与分值按选择保存|手工 2 题、10 分，成功保存并发布|[截图](screenshots/08-试卷预览.png)|已通过|A|
|14|根据规则自动组卷正常|组卷|题库组卷 / 手动或自动|—|POST /api/papers/generation|papers / paperRules|PaperSelection、PaperEditingService|exam_paper、试题篮|PaperEditingIntegrationTest，逐项核对配额|输出不重复的可解方案|规则求解 20 道无重复题|[截图](screenshots/07-自动组卷策略.png)|已通过|A|
|15|组卷结果满足题型及分值约束|组卷|题库组卷 / 手动或自动|—|POST /api/papers/generation|papers / paperRules|PaperSelection、PaperEditingService|exam_paper、试题篮|PaperEditingIntegrationTest，逐项核对配额|20 题、100 分及难度约束|8/4/4/2/2 题，难度 6/10/4，共 100 分|[截图](screenshots/07-自动组卷策略.png)|已通过|A|
|16|能够一键发布考试|考试发布|试卷列表 / 发布考试|学习任务|POST /api/papers/{paperId}/publish|examSessions|ExamSessionService|exam_publication|发布隔离试卷|生成班级任务与考试快照|发布任务 71243、71246，学生可见|[截图](screenshots/09-考试发布.png)|已通过|A|
|17|学生能够正常提交答卷|在线考试|任务中心|学习任务 / 考试|POST /api/student/exams/{taskId}/submit|examSessions|ExamSessionService|exam_attempt、发布快照|ExamFlowIntegrationTest，保存重入交卷|重进可恢复，提交后封卷|任务 71246 恢复两条已保存答案后成功交卷|[截图](screenshots/10c-学生交卷完成.png)|已通过|A|
|18|考试进行期间不会泄露标准答案|在线考试|任务中心|学习任务 / 考试|POST /api/student/exams/{taskId}/start|examSessions|ExamSessionService|exam_attempt、发布快照|ExamFlowIntegrationTest，保存重入交卷|无参考答案或解析|作答题目只有题面、选项与分值等，未下发答案解析|[截图](screenshots/10-学生在线考试.png)|已通过|A|
|19|客观题评分正确|在线考试|任务中心|学习任务 / 考试|POST /api/student/exams/{taskId}/submit|examSessions|ExamSessionService|exam_attempt、发布快照|ExamFlowIntegrationTest，保存重入交卷|选 B 得满分|B 项客观题实得 5/5，数据库确认|[截图](screenshots/22-简答题逐项评分.png)|已通过|A|
|20|主观题支持教师批改|主观题|任务中心 / 批改|成绩反馈|PUT /api/exam-attempts/{attemptId}/grade|exams / grading|ExamMarking、GradingDesk|exam_attempt|Edge 教师复核|教师确认主观成绩|教师复核简答 3/5，总分 8/10|[截图](screenshots/22b-教师得分点复核.png)|已通过|A|
|21|成绩管理使用真实数据库数据|成绩管理|成绩分析 / 学生成绩|成绩反馈|GET /api/gradebook|gradebook|GradebookService、GradeMath|grade_item、班级权重|GradeMathTest，计算复核|无固定回填|演示库 150 条成绩来自底层任务|[截图](screenshots/11-教师成绩管理.png)|已通过|A|
|22|成绩权重计算正确|成绩管理|成绩分析 / 学生成绩|成绩反馈|GET /api/gradebook|gradebook|GradebookService、GradeMath|grade_item、班级权重|GradeMathTest，计算复核|手算与后端一致|实算 63.18，与导出一致|[截图](screenshots/11-教师成绩管理.png)|已通过|A|
|23|真实零分与缺失成绩能够区分|成绩管理|成绩分析 / 学生成绩|成绩反馈|GET /api/gradebook|gradebook|GradebookService、GradeMath|grade_item、班级权重|GradeMathTest，计算复核|0 计入，缺失不补零|8 条真实零分，缺项最终分为空|[截图](screenshots/11-教师成绩管理.png)|已通过|A|
|24|成绩发布操作真实有效|发布边界|成绩分析 / 任务成绩|成绩反馈|POST /api/teacher/grades/publication|gradeActions / grading|GradePublicationService、GradeFeedback|grade_item、task_submission|发布前后读个人反馈、与教师记录对照|发布动作可回读|考试与报告均经教师确认再发布|[截图](screenshots/25a-已发布反馈.png)|已通过|A|
|25|未发布成绩不会提前暴露|发布边界|成绩分析 / 任务成绩|成绩反馈|POST /api/teacher/grades/publication|gradeActions / grading|GradePublicationService、GradeFeedback|grade_item、task_submission|发布前后读个人反馈、与教师记录对照|确认不等同于公开|发布前读取本人反馈返回业务码 409|[截图](screenshots/25a-已发布反馈.png)|已通过|A|
|26|教师与学生成绩一致|发布边界|成绩分析 / 任务成绩|成绩反馈|POST /api/teacher/grades/publication|gradeActions / grading|GradePublicationService、GradeFeedback|grade_item、task_submission|发布前后读个人反馈、与教师记录对照|师生单项分值一致|学生端考试 8、报告 42.25，与教师一致|[截图](screenshots/25a-已发布反馈.png)|已通过|A|
|27|成绩导出结果正确|导出|成绩分析 / 导出|—|GET /api/gradebook/export|gradebook|GradeWorkbook、GradeMath|成绩簿工作簿|openpyxl 重开及单元格核对|行数与分值匹配|成绩簿 31 行，阶段成绩 63.18，最终成绩空|[截图](screenshots/11-教师成绩管理.png)|已通过|A|
|28|成绩分布和趋势分析正确|分布趋势|成绩分析 / 班级分析|成绩反馈|GET /api/gradebook|gradebook|GradeWorkbook、GradeMath|GradeMath、trend|成绩簿接口与班级图表|无数据不造趋势|分段与趋势显示正常，边界和空数组单测通过|[截图](screenshots/12-班级成绩分析.png)|已通过|A|
|29|个人知识点掌握度计算正确|知识点掌握度|成绩分析 / 知识点分析|成绩反馈|GET /api/mastery|mastery|KnowledgeMasteryService、MasteryMath|已发布答卷与节点证据|MasteryMathTest，复算与浏览器走查|按满分加权|4/5 与 6/15 合并 50%，节点 8 个体 8/8|[截图](screenshots/15-个人成绩下钻.png)|已通过|A|
|30|班级知识点掌握度计算正确|知识点掌握度|成绩分析 / 知识点分析|成绩反馈|GET /api/mastery|mastery|KnowledgeMasteryService、MasteryMath|已发布答卷与节点证据|MasteryMathTest，复算与浏览器走查|仅对有效记分学生计算|节点 8 有效 29 人，合计 176/232 为 75.86%|[截图](screenshots/13-掌握度热力图.png)|已通过|A|
|31|知识图谱能够显示掌握情况|知识点掌握度|成绩分析 / 知识点分析|成绩反馈|GET /api/mastery|mastery|KnowledgeMasteryService、MasteryMath|已发布答卷与节点证据|MasteryMathTest，复算与浏览器走查|节点有掌握等级|掌握图谱按班级着色|[截图](screenshots/14b-班级掌握图谱.png)|已通过|A|
|32|支持知识点到学生和题目的下钻|知识点掌握度|成绩分析 / 知识点分析|成绩反馈|GET /api/mastery/nodes/{nodeId}|mastery|KnowledgeMasteryService、MasteryMath|已发布答卷与节点证据|MasteryMathTest，复算与浏览器走查|能按节点定位证据|节点关联和证据下钻，班级范围受控|[截图](screenshots/13-掌握度热力图.png)|已通过|A|
|33|知识点热力图使用真实数据|知识点掌握度|成绩分析 / 知识点分析|成绩反馈|GET /api/mastery/heatmap|mastery|KnowledgeMasteryService、MasteryMath|已发布答卷与节点证据|MasteryMathTest，复算与浏览器走查|缺数据和低分不同色|矩阵呈现真实零分和未考核|[截图](screenshots/13-掌握度热力图.png)|已通过|A|
|34|视频资源能够正常播放|播放与热力图|视频学习|课程学习 / 视频|GET /api/video-study/detail|videoStudy|VideoStudyService、VideoInsights、VideoMath|video_span、video_study_session|VideoMathTest，播放、跳转与服务器回执|能解码与正常暂停|教学样本 105 秒，Edge 解码就绪|[截图](screenshots/17d-学生视频播放.png)|已通过|A|
|35|视频观看记录真实保存|播放与热力图|视频学习|课程学习 / 视频|POST /api/video-study/events|videoStudy|VideoStudyService、VideoInsights、VideoMath|video_span、video_study_session|VideoMathTest，播放、跳转与服务器回执|服务端接受有效区间|事件保存业务码 200|[截图](screenshots/17a-视频观看时间轴热力图.png)|已通过|A|
|36|拖动视频进度不会被误计为完成|播放与热力图|视频学习|课程学习 / 视频|POST /api/video-study/events|videoStudy|VideoStudyService、VideoInsights、VideoMath|video_span、video_study_session|VideoMathTest，播放、跳转与服务器回执|跳过片段无观看记录|从约 6 秒拖到 69 秒，覆盖从 5.99% 到 9.44%|[截图](screenshots/17a-视频观看时间轴热力图.png)|已通过|A|
|37|视频完成率计算正确|播放与热力图|视频学习|课程学习 / 视频|GET /api/video-study/detail|videoStudy|VideoStudyService、VideoInsights、VideoMath|video_span、video_study_session|VideoMathTest，播放、跳转与服务器回执|完成除以应学|样本 13/30 完成，43.33%|[截图](screenshots/17a-视频观看时间轴热力图.png)|已通过|A|
|38|视频学习热力图正确显示|播放与热力图|视频学习|课程学习 / 视频|GET /api/video-study/detail|videoStudy|VideoStudyService、VideoInsights、VideoMath|video_span、video_study_session|VideoMathTest，播放、跳转与服务器回执|统计与播放区间一致|覆盖与重复视图正常|[截图](screenshots/17a-视频观看时间轴热力图.png)|已通过|A|
|39|支持点击热力图片段定位视频|播放与热力图|视频学习|课程学习 / 视频|GET /api/video-study/detail|videoStudy|VideoStudyService、VideoInsights、VideoMath|video_span、video_study_session|VideoMathTest，播放、跳转与服务器回执|跳至桶起点|点击第 4 片段跳至 30 秒|[截图](screenshots/17b-点击热力图定位视频.png)|已通过|A|
|40|视频学习行为与考试成绩关联分析有效|视频关联|视频学习 / 学习行为与成绩|个人报告|GET /api/video-study/analysis|videoStudy|VideoCorrelation|考前播放、考试任务|比较考试 19 和单样本考试|输出有效样本、排除原因及统计量|考试 19 有效 29 人，Pearson 约 0.0841|[截图](screenshots/18b-考试匹配与相关性.png)|已通过|A|
|41|关联分析能够正确处理样本不足|视频关联|视频学习 / 学习行为与成绩|个人报告|GET /api/video-study/analysis|videoStudy|VideoCorrelation|考前播放、考试任务|比较考试 19 和单样本考试|不计算误导性相关系数|单样本明确不判断相关性|[截图](screenshots/18-学习行为关联.png)|已通过|A|
|42|统一 AI 服务架构存在|模型路由|任务中心 / 智能批改|AI 助理|POST /api/ai/chat|ai / grading|AiScene、AiRouter|AiRouter、AiScene、DSL|静态协议、本机 Mock、历史记录|按配置选择单一服务|四类可选模式经 AiRouter 调度|[记录](TASK-08-前后端测试报告.md)|已通过|A|
|43|Gemini 配置保持可用或明确当前实际状态|模型路由|任务中心 / 智能批改|AI 助理|POST /api/ai/chat|ai / grading|AiScene、AiRouter|AiRouter、AiScene、DSL|静态协议、本机 Mock、历史记录|如实区分历史成败|历史 Gemini 简答通过，真实报告 502，本次禁用|[记录](TASK-08-前后端测试报告.md)|部分通过|C|
|44|原有 Dify 调用能力保留|模型路由|任务中心 / 智能批改|AI 助理|POST /api/ai/chat|ai / grading|AiScene、AiRouter|AiRouter、AiScene、DSL|静态协议、本机 Mock、历史记录|保留六场景和聊天适配|保留聊天和六条工作流路由，本地协议通过|[记录](TASK-08-前后端测试报告.md)|部分通过|B|
|45|Dify 工作流状态经过核查|模型路由|任务中心 / 智能批改|AI 助理|POST /api/ai/chat|ai / grading|AiScene、AiRouter|AiRouter、AiScene、DSL|静态协议、本机 Mock、历史记录|能获取画布及发布状态|两份 DSL 检查通过，工作空间无法访问|[记录](TASK-08-前后端测试报告.md)|环境限制未验证|F|
|46|简答题能够生成结构化评分建议|简答题建议|答卷复核|已发布反馈|POST /api/exam-attempts/{attemptId}/ai-grade|tasks / grading|AiDocuments、GradingEngine、GradingDesk|题目快照、ai_result|Mock 与教师复核|题号分点一致|本地简答题分点建议 3/5，历史另一题 7/10|[截图](screenshots/22-简答题逐项评分.png)|已通过|A|
|47|支持真实 PDF 内容读取|文件解析|作业批改|作业提交|GET /api/grading/tasks/{tid}/items/{id}|tasks / grading|AiDocuments、GradingEngine、GradingDesk|附件字节与正文块|GradingRulesTest、本地上传与解析|按页解析实际内容|实际 PDF 两页文本解析通过|[截图](screenshots/19-PDF报告原件.png)|已通过|A|
|48|支持真实 Word 内容读取|文件解析|作业批改|作业提交|GET /api/grading/tasks/{tid}/items/{id}|tasks / grading|AiDocuments、GradingEngine、GradingDesk|附件字节与正文块|GradingRulesTest、本地上传与解析|能识别正文和表格|真实 DOC、DOCX 解析，DOCX 表格可定位|[截图](screenshots/20-Word报告正文预览.png)|已通过|A|
|49|支持报告四维评分|报告批改|评分标准 / 批改工作区|已发布反馈|POST /api/grading/tasks/{tid}/items/{id}/generate|tasks / grading|AiDocuments、GradingEngine、GradingDesk|解析正文、ai_result、知识点关联|Mock 返回建议，核对原文及教师调整|分别返回四个维度及依据|本地四维结构完整，线上报告未证实|[截图](screenshots/21c-四维评分结果.png)|部分通过|C|
|50|支持教师调整评分权重|报告批改|评分标准 / 批改工作区|已发布反馈|PUT /api/grading/tasks/{tid}/rubric|tasks / grading|AiDocuments、GradingEngine、GradingDesk|解析正文、ai_result、知识点关联|Mock 返回建议，核对原文及教师调整|权重变更后重新计算|权重合计约束测试，历史改权重不重复生成|[截图](screenshots/21c-四维评分结果.png)|已通过|A|
|51|四维评分加权计算准确|报告批改|评分标准 / 批改工作区|已发布反馈|POST /api/grading/tasks/{tid}/items/{id}/generate|tasks / grading|AiDocuments、GradingEngine、GradingDesk|解析正文、ai_result、知识点关联|Mock 返回建议，核对原文及教师调整|百分制 83，50 分制 41.5|90、80、85、70 按 30/25/30/15 得 83，折 41.50|[截图](screenshots/21c-四维评分结果.png)|已通过|A|
|52|支持具体评分依据|报告批改|评分标准 / 批改工作区|已发布反馈|POST /api/grading/tasks/{tid}/items/{id}/generate|tasks / grading|AiDocuments、GradingEngine、GradingDesk|解析正文、ai_result、知识点关联|Mock 返回建议，核对原文及教师调整|定位原文并验证引用|本地建议可定位评分依据，线上证据质量未验证|[截图](screenshots/21b-评分依据与原文定位.png)|部分通过|C|
|53|支持个性化改进建议|报告批改|评分标准 / 批改工作区|已发布反馈|POST /api/grading/tasks/{tid}/items/{id}/generate|tasks / grading|AiDocuments、GradingEngine、GradingDesk|解析正文、ai_result、知识点关联|Mock 返回建议，核对原文及教师调整|建议针对实际提交|反馈结构及公开范围通过，线上文本质量未验证|[截图](screenshots/25b-学生四维评分.png)|部分通过|C|
|54|支持关联真实学习资源|报告批改|评分标准 / 批改工作区|已发布反馈|GET /api/grading/tasks/{tid}/feedback|tasks / grading|AiDocuments、GradingEngine、GradingDesk|解析正文、ai_result、知识点关联|Mock 返回建议，核对原文及教师调整|点击资源可以打开|关联资源可打开实际播放器|[截图](screenshots/25d-视频片段定位.png)|已通过|A|
|55|教师能够人工复核|教师复核|任务中心 / 复核|成绩反馈|POST /api/grading/tasks/{tid}/items/{id}/{action}|grading|GradingDesk、GradeFeedback|复核事件与成绩表|暂存、确认、发布前回读|可修改并保存|教师将相关性从 90 调到 95，确认 42.25|[截图](screenshots/23b-教师确认成绩.png)|已通过|A|
|56|AI 不会自动发布正式成绩|教师复核|任务中心 / 复核|成绩反馈|POST /api/grading/tasks/{tid}/items/{id}/{action}|grading|GradingDesk、GradeFeedback|复核事件与成绩表|暂存、确认、发布前回读|学习者不得提前看到建议|确认后仍需另行发布|[截图](screenshots/23b-教师确认成绩.png)|已通过|A|
|57|学生端可以查看本人已发布反馈|个人反馈|批改工作区|成绩反馈|GET /api/grading/tasks/{tid}/feedback|grading|GradingDesk、GradeFeedback|已发布成绩及教师授权内容|学生本人登录，核对返回结构|仅本人和已公开内容|教师同意公开后本人收到四维明细|[截图](screenshots/25b-学生四维评分.png)|已通过|A|
|58|学生端可以查看本人学习报告|个人报告|成绩分析|学习报告|GET /api/student/report|student|StudentController|学生任务与成绩|Edge 与解压版 API|有真实进度和得分|报告任务、学习及成绩来自本人班级|[截图](screenshots/26-个人学习报告.png)|已通过|A|
|59|普通页面不会自动消耗 AI 额度|运行成本与数据|日常页面|日常页面|GET /api/student/report|ai / grading|AiRouter|请求记录、AiRouter、真实测试库|禁用服务回读及源码检索|不隐式发起生成|普通页面仅查数据，模型受本地地址或关闭模式约束|[记录](TASK-08-前后端测试报告.md)|修复后通过|A|
|60|本阶段未额外调用真实 AI 模型|运行成本与数据|日常页面|日常页面|—|ai / grading|AiRouter|请求记录、AiRouter、真实测试库|禁用服务回读及源码检索|外部请求次数为 0|本阶段外部真实模型调用 0 次|[记录](TASK-08-前后端测试报告.md)|已通过|A|
|61|系统没有正式业务模拟数据兜底|运行成本与数据|日常页面|日常页面|GET /api/gradebook|各页面实际调用|SecurityConfig、ClassAccess|请求记录、AiRouter、真实测试库|禁用服务回读及源码检索|未实现路径显式失败|未发现核心链路正式统计用随机或假数据回填，旧 501 明示|[截图](screenshots/12-班级成绩分析.png)|已通过|A|
|62|教师端页面整体风格统一|页面质量|教学工作台等|学习概览等|GET /api/teacher/dashboard/overview|各页面实际调用|SecurityConfig、ClassAccess|Web 生产构建与隔离数据|Edge 走查和布局度量|主辅页面样式一致|教师答疑和共享组件统一|[截图](screenshots/01-教师工作台.png)|修复后通过|A|
|63|学生端页面整体风格统一|页面质量|教学工作台等|学习概览等|GET /api/teacher/dashboard/overview|各页面实际调用|SecurityConfig、ClassAccess|Web 生产构建与隔离数据|Edge 走查和布局度量|页面无外链破图|学生工作台与任务、答疑、资源统一|[截图](screenshots/24a-学生工作台.png)|修复后通过|A|
|64|页面没有明显 AI 模板化设计|页面质量|教学工作台等|学习概览等|GET /api/teacher/dashboard/overview|各页面实际调用|SecurityConfig、ClassAccess|Web 生产构建与隔离数据|Edge 走查和布局度量|操作与数据优先|抽查页减少渐变、过大圆角及空图|[截图](screenshots/27-学生答疑.png)|修复后通过|A|
|65|常见电脑分辨率下页面正常|页面质量|教学工作台等|学习概览等|GET /api/teacher/dashboard/overview|各页面实际调用|SecurityConfig、ClassAccess|Web 生产构建与隔离数据|Edge 走查和布局度量|页面宽度适配目标视窗|三种目标尺寸各抽测四个页面，无文档横向溢出|[截图](screenshots/班级分析1366.png)|修复后通过|A|
|66|主要业务不存在明显控制台报错|运行与权限|管理端|学生端|GET /api/teacher/insights/classes/{classId}|各页面实际调用|SecurityConfig、ClassAccess|拦截器、课程归属校验|跨身份调用及运行记录|无破图或脚本错误|修复外链空图，最终各批浏览器脚本无记录异常|[记录](TASK-08-前后端测试报告.md)|修复后通过|A|
|67|主要 API 不存在未处理的异常|运行与权限|管理端|学生端|GET /api/teacher/insights/classes/{classId}|各页面实际调用|SecurityConfig、ClassAccess|拦截器、课程归属校验|跨身份调用及运行记录|复测不出现 5xx|初测 JDBC 套接字异常，接入连接池后两轮验证无 500|[记录](TASK-08-前后端测试报告.md)|修复后通过|A|
|68|身份认证和权限检查合理|运行与权限|管理端|学生端|GET /api/teacher/insights/classes/{classId}|各页面实际调用|SecurityConfig、ClassAccess|拦截器、课程归属校验|跨身份调用及运行记录|按角色与班级授权|主库鉴权及可选兼容模块测试通过，Kingbase 实例未联调|[记录](TASK-08-前后端测试报告.md)|修复后通过|A|
|69|前端构建完成验证|回归验证|Web 教师端|Web 学生端|—|Web 测试与构建|Spring Boot、H2|构建、单元测试、浏览器记录|解压版重建，原工程浏览器交互|锁文件安装成功，产物可用|锁文件安装 325 包、生产构建通过|[记录](TASK-08-前后端测试报告.md)|已通过|A|
|70|后端编译完成验证|回归验证|Web 教师端|Web 学生端|—|Web 测试与构建|Spring Boot、H2|构建、单元测试、浏览器记录|解压版重建，原工程浏览器交互|编译和打包退出 0|JDK 21 编译并打包通过|[记录](TASK-08-前后端测试报告.md)|已通过|A|
|71|自动化测试完成实际执行|回归验证|Web 教师端|Web 学生端|—|Web 测试与构建|Spring Boot、H2|构建、单元测试、浏览器记录|解压版重建，原工程浏览器交互|无失败，无人为跳过|567 + 245 通过，失败及跳过均 0|[记录](TASK-08-前后端测试报告.md)|已通过|A|
|72|主要业务完成浏览器联调|回归验证|Web 教师端|Web 学生端|—|Web 测试与构建|Spring Boot、H2|构建、单元测试、浏览器记录|解压版重建，原工程浏览器交互|真实导航与交卷操作|主要业务 56 个检查点，另有复测，见测试报告|[截图](screenshots/10b-学生交卷确认.png)|已通过|A|
|73|智能批改和反馈 API 具有正式文档|接口交付|授权查询|成绩反馈|GET /api/grading/tasks/{tid}/feedback|调用契约|InsightsController、GradingController|运行时 OpenAPI、接口映射|主配置操作集合比对、联调|提供规则、示例及错误处理|AI 及反馈详见第十五、十六、十八章|[记录](TASK-08-接口一致性检查.md)|已通过|A|
|74|成绩及学情分析接口满足子项目二对接需要|接口交付|授权查询|成绩反馈|GET /api/teacher/insights/classes/{classId}|调用契约|InsightsController、GradingController|运行时 OpenAPI、接口映射|主配置操作集合比对、联调|最小化且鉴权保护|4 个聚合与明细接口实测，额外拒绝越权|[记录](TASK-08-接口一致性检查.md)|修复后通过|A|
|75|API 文档与实际接口一致|接口交付|授权查询|成绩反馈|GET /v3/api-docs|调用契约|InsightsController、GradingController|运行时 OpenAPI、接口映射|主配置操作集合比对、联调|索引、实际路径及方法一致|运行时 205 操作与索引比对，未对每个分支发请求|[记录](TASK-08-接口一致性检查.md)|修复后通过|A|
|76|项目部署与运行说明完整|交付与安全|—|—|—|交付副本|工程完整性|独立交付目录|解压检查、扫描、初始化及启动|新环境可按说明操作|部署说明含 PowerShell 启动、关闭 AI 及排障|[记录](TASK-08-最终交付清单.md)|修复后通过|A|
|77|数据库初始化和迁移说明完整|交付与安全|—|—|—|交付副本|工程完整性|独立交付目录|解压检查、扫描、初始化及启动|新库可用，旧库可控回滚|空库双模式初始化通过，旧版本全量迁移未重放|[记录](TASK-08-最终交付清单.md)|部分通过|F|
|78|交付包不包含真实 API Key|交付与安全|—|—|—|交付副本|工程完整性|独立交付目录|解压检查、扫描、初始化及启动|无私有密钥材料|源码包、脱敏配置和正式文件未发现真实 Key|[记录](TASK-08-最终交付清单.md)|修复后通过|A|
|79|交付包不包含真实密码及敏感学生数据|交付与安全|—|—|—|交付副本|工程完整性|独立交付目录|解压检查、扫描、初始化及启动|无原账号或明文凭据|未纳入真实账号口令、用户库备份与原附件|[记录](TASK-08-最终交付清单.md)|修复后通过|A|
|80|最终源码压缩包经过实际检查|交付与安全|—|—|—|交付副本|工程完整性|独立交付目录|解压检查、扫描、初始化及启动|可重建及实际启动|真实 ZIP 已解压、构建、初始化和登录，缺 RAR 工具|[记录](TASK-08-最终交付清单.md)|部分通过|F|
|81|鸿蒙端没有任何本阶段修改|边界确认|—|—|—|交付副本|工程完整性|基线摘要及交付清单|文件摘要与包内清单|路径与内容摘要不变|452 个文件的路径与内容摘要一致|[记录](TASK-08-最终交付清单.md)|已通过|A|
|82|未制作用户明确排除的演示视频|边界确认|—|—|—|交付副本|工程完整性|基线摘要及交付清单|文件摘要与包内清单|不制作或打包演示视频|未录制或制作视频，未装入 MP4|[记录](TASK-08-最终交付清单.md)|用户明确排除|—|

分类按本条验收范围判定。A 已实测，B 有外部依赖或限制，C 主链部分闭环，D 仅占位，E 缺失，F 受环境限制。旧通用 501 路由归 D，不作为核心业务功能计入通过数。前端模块名相对 frontend/src/api，后端名称可在 Spring Boot 源码内按类名定位。
