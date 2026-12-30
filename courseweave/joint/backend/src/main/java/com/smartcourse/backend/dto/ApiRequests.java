package com.smartcourse.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public final class ApiRequests {

    private ApiRequests() {
    }

    public record SendVerificationCodeRequest(
            @Schema(description = "邮箱", example = "student001@example.com") String email,
            @Schema(description = "验证码用途：REGISTER 或 RESET_PASSWORD", example = "REGISTER") String purpose
    ) {
    }
    public record LoginRequest(
            @Schema(description = "账号", example = "teacher001") String username,
            @Schema(description = "密码", example = "<LOCAL_PASSWORD>") String password
    ) {
    }

    public record RegisterRequest(
            @Schema(description = "用户类型：TEACHER 或 STUDENT", example = "STUDENT") String userType,
            @Schema(description = "学校", example = "文栖大学") String school,
            @Schema(description = "学号，学生注册必填", example = "student001") String studentNo,
            @Schema(description = "教师工号，教师注册可填", example = "teacher001") String teacherNo,
            @Schema(description = "邮箱", example = "student001@example.com") String email,
            @Schema(description = "邮箱验证码", example = "482910") String code,
            @Schema(description = "密码", example = "<LOCAL_PASSWORD>") String password,
            @Schema(description = "确认密码", example = "<LOCAL_PASSWORD>") String confirmPassword,
            @Schema(description = "真实姓名，可选；未传时使用学号/工号作为展示名", example = "张三") String realName
    ) {
    }

    public record CreateClassRequest(
            @Schema(description = "教师用户 ID", example = "1") Long teacherId,
            @Schema(description = "班级名称", example = "Python 智慧课程 1 班") String className,
            @Schema(description = "学期", example = "2026 春季") String semester,
            @Schema(description = "课程名称", example = "Python 程序设计") String courseName,
            @Schema(description = "课程编号", example = "A0806151010") String courseCode,
            @Schema(description = "院系", example = "软件工程系") String department,
            @Schema(description = "学分", example = "3") Integer credit,
            @Schema(description = "学时", example = "48") Integer hours,
            @Schema(description = "考核方式", example = "考查") String examType,
            @Schema(description = "授课教师", example = "王老师") String teacher,
            @Schema(description = "先修课程", example = "程序设计基础") String prerequisite,
            @Schema(description = "教材", example = "Python编程与数据分析基础") String textbook,
            @Schema(description = "课程简介", example = "本课程介绍 Python 基础语法") String courseDescription,
            @Schema(description = "课程封面地址") String coverUrl,
            @Schema(description = "开始日期", example = "2026-03-01") LocalDate startDate,
            @Schema(description = "结束日期", example = "2026-07-01") LocalDate endDate
    ) {
    }

    public record AddClassStudentRequest(
            @Schema(description = "学生用户 ID，已注册学生可传", example = "2") Long studentId,
            @Schema(description = "基础学生库 ID，未注册学生从基础库加入时传", example = "1") Long foundationStudentId
    ) {
    }

    public record JoinClassRequest(
            @Schema(description = "班级邀请码", example = "A1B2C3") String inviteCode
    ) {
    }

    public record CreateQaQuestionRequest(
            @Schema(description = "班级 ID", example = "1") Long classId,
            @Schema(description = "问题标题", example = "循环变量问题") String title,
            @Schema(description = "问题内容", example = "for 循环里 i 的作用域怎么理解？") String content
    ) {
    }

    public record CreateQaMessageRequest(
            @Schema(description = "消息内容", example = "可以先画变量变化表。") String content
    ) {
    }

    public record CreateQaMeetingRequest(
            @Schema(description = "会议主题", example = "循环变量问题答疑") String topic,
            @Schema(description = "会议说明", example = "围绕循环变量和作用域做一次说明") String description,
            @Schema(description = "预约时间", example = "2026-06-26T10:00:00") LocalDateTime scheduledAt
    ) {
    }

    public record UpdateQaStatusRequest(
            @Schema(description = "状态", example = "COMPLETED") String status
    ) {
    }

    public record CreateResourceRequest(
            @Schema(description = "班级 ID", example = "1") Long classId,
            @Schema(description = "上传人 ID", example = "1") Long uploaderId,
            @Schema(description = "资源标题", example = "Python 列表基础") String resourceTitle,
            @Schema(description = "资源类型：VIDEO、PDF、PPT、DOC、LINK", example = "VIDEO") String resourceType,
            @Schema(description = "文件访问地址", example = "https://example.com/python-list.mp4") String fileUrl,
            @Schema(description = "文件名", example = "python-list.mp4") String fileName,
            @Schema(description = "文件大小，单位字节", example = "1048576") Long fileSize,
            @Schema(description = "文件 MIME 类型", example = "video/mp4") String mimeType,
            @Schema(description = "视频时长，单位秒", example = "600") Integer durationSeconds,
            @Schema(description = "关联知识点 ID 列表") List<Long> knowledgeNodeIds,
            @Schema(description = "是否允许下载", example = "true") Boolean downloadEnabled
    ) {
    }

    public record CreateVideoLogRequest(
            @Schema(description = "资源 ID", example = "1") Long resourceId,
            @Schema(description = "学生用户 ID", example = "2") Long studentId,
            @Schema(description = "播放开始秒数", example = "0") Integer playStartSecond,
            @Schema(description = "播放结束秒数", example = "120") Integer playEndSecond,
            @Schema(description = "本次观看秒数", example = "120") Integer watchedSeconds,
            @Schema(description = "行为类型：PLAY、PAUSE、SEEK、END", example = "PLAY") String actionType,
            @Schema(description = "客户端会话 ID", example = "session-001") String clientSessionId
    ) {
    }

    public record CreateTaskRequest(
            @Schema(description = "班级 ID", example = "1") Long classId,
            @Schema(description = "课程目录节点 ID") Long catalogNodeId,
            @Schema(description = "创建人 ID", example = "1") Long creatorId,
            @Schema(description = "任务标题", example = "完成 Python 函数练习") String taskTitle,
            @Schema(description = "任务类型：HOMEWORK、EXAM、READING、VIDEO", example = "HOMEWORK") String taskType,
            @Schema(description = "任务说明") String description,
            @Schema(description = "关联资源 ID 列表") List<Long> resourceIds,
            @Schema(description = "关联知识点 ID 列表") List<Long> knowledgeNodeIds,
            @Schema(description = "关联试卷 ID，测验任务使用") Long paperId,
            @Schema(description = "开始时间", example = "2026-06-22T09:00:00") LocalDateTime startAt,
            @Schema(description = "截止时间", example = "2026-06-30T23:59:59") LocalDateTime deadlineAt,
            @Schema(description = "提交方式：TEXT、FILE、BOTH、ONLINE", example = "BOTH") String submitMethod,
            @Schema(description = "总分", example = "100") BigDecimal totalScore,
            @Schema(description = "成绩构成项，如平时成绩/课程考核") String scoreComponent,
            @Schema(description = "是否允许迟交", example = "true") Boolean allowLateSubmit,
            @Schema(description = "状态：DRAFT、PUBLISHED、CLOSED", example = "PUBLISHED") String status,
            Integer videoThreshold,
            java.util.Map<String,Object> gradingRubric
    ) {
        public CreateTaskRequest(Long classId, Long catalogNodeId, Long creatorId, String taskTitle, String taskType, String description, List<Long> resourceIds, List<Long> knowledgeNodeIds, Long paperId, LocalDateTime startAt, LocalDateTime deadlineAt, String submitMethod, BigDecimal totalScore, String scoreComponent, Boolean allowLateSubmit, String status, Integer videoThreshold) {
            this(classId, catalogNodeId, creatorId, taskTitle, taskType, description, resourceIds, knowledgeNodeIds, paperId, startAt, deadlineAt, submitMethod, totalScore, scoreComponent, allowLateSubmit, status, videoThreshold, null);
        }
        public CreateTaskRequest(Long classId, Long catalogNodeId, Long creatorId, String taskTitle, String taskType, String description, List<Long> resourceIds, List<Long> knowledgeNodeIds, Long paperId, LocalDateTime startAt, LocalDateTime deadlineAt, String submitMethod, BigDecimal totalScore, String scoreComponent, Boolean allowLateSubmit, String status) {
            this(classId, catalogNodeId, creatorId, taskTitle, taskType, description, resourceIds, knowledgeNodeIds, paperId, startAt, deadlineAt, submitMethod, totalScore, scoreComponent, allowLateSubmit, status,null);
        }
    }

    public record SubmitTaskRequest(
            @Schema(description = "学生用户 ID", example = "2") Long studentId,
            @Schema(description = "提交文本") String submitText,
            @Schema(description = "提交文件地址") String submitFileUrl,
            @Schema(description = "提交文件名") String submitFileName
    ) {
    }

    public record GradeSubmissionRequest(
            @Schema(description = "得分", example = "92") BigDecimal score,
            @Schema(description = "教师评语", example = "整体完成较好，注意边界条件。") String teacherComment,
            @Schema(description = "批改教师 ID", example = "1") Long gradedBy
    ) {
    }

    public record CreateQuestionRequest(
            @Schema(description = "班级 ID", example = "1") Long classId,
            @Schema(description = "课程目录节点 ID") Long catalogNodeId,
            @Schema(description = "题型：SINGLE、MULTIPLE、JUDGE、FILL、SHORT、CODING", example = "SINGLE") String questionType,
            @Schema(description = "题干", example = "Python 中用于定义函数的关键字是？") String stem,
            @Schema(description = "选项，仅选择题需要，格式如 [\"A. def\", \"B. function\", \"C. class\", \"D. lambda\"]") List<String> options,
            @Schema(description = "标准答案，单选填 \"A\"，多选填 \"AB\"，填空填具体值", example = "A") String answer,
            @Schema(description = "解析") String analysis,
            @Schema(description = "难度：EASY、MEDIUM、HARD", example = "EASY") String difficulty,
            @Schema(description = "分值", example = "5") BigDecimal score,
            @Schema(description = "编程题语言", example = "python") String codingLanguage,
            @Schema(description = "编程题测试用例 JSON", example = "[{\"input\":\"1\",\"expected\":\"2\"}]") String testCases,
            @Schema(description = "关联知识点 ID 列表") List<Long> knowledgeNodeIds,
            @Schema(description = "创建人 ID", example = "1") Long createdBy
    ) {
    }

    public record GeneratePaperRequest(
            @Schema(description = "班级 ID", example = "1") Long classId,
            @Schema(description = "试卷标题", example = "Python 基础测验") String paperTitle,
            @Schema(description = "组卷方式：RANDOM、KNOWLEDGE_BASED、DIFFICULTY_BALANCED", example = "RANDOM") String generateType,
            @Schema(description = "总分", example = "100") BigDecimal totalScore,
            @Schema(description = "考试时长，单位分钟", example = "60") Integer durationMinutes,
            @Schema(description = "单选题数量", example = "10") Integer singleCount,
            @Schema(description = "多选题数量", example = "5") Integer multipleCount,
            @Schema(description = "填空题数量", example = "5") Integer fillCount,
            @Schema(description = "简答题数量", example = "2") Integer shortCount,
            @Schema(description = "编程题数量", example = "1") Integer codingCount,
            @Schema(description = "关联知识点 ID 列表") List<Long> knowledgeNodeIds,
            @Schema(description = "简单题占比", example = "0.4") BigDecimal easyRatio,
            @Schema(description = "中等题占比", example = "0.4") BigDecimal mediumRatio,
            @Schema(description = "困难题占比", example = "0.2") BigDecimal hardRatio,
            @Schema(description = "创建人 ID", example = "1") Long createdBy
    ) {
    }

    public record SubmitExamRequest(
            @Schema(description = "任务 ID", example = "1") Long taskId,
            @Schema(description = "学生用户 ID", example = "2") Long studentId,
            @Schema(description = "答题内容") List<ExamAnswer> answers
    ) {
    }

    public record ExamAnswer(
            @Schema(description = "题目 ID", example = "1") Long questionId,
            @Schema(description = "学生答案，单选填 \"A\"，多选填 \"AB\"，填空/简答填文本", example = "A") String answer
    ) {
    }

    public record CreateKnowledgeNodeRequest(
            @Schema(description = "所属课程 ID", example = "1") Long courseId,
            @Schema(description = "所属课程目录节点 ID") Long catalogNodeId,
            @Schema(description = "知识点名称", example = "列表") String nodeName,
            @Schema(description = "知识点编码", example = "PY-LIST") String nodeCode,
            @Schema(description = "知识点描述") String description,
            @Schema(description = "难度：EASY、MEDIUM、HARD", example = "EASY") String difficulty,
            @Schema(description = "层级", example = "1") Integer level,
            @Schema(description = "父知识点 ID") Long parentId
    ) {
    }

    public record CreateKnowledgeEdgeRequest(
            @Schema(description = "起始知识点 ID", example = "1") Long sourceNodeId,
            @Schema(description = "目标知识点 ID", example = "2") Long targetNodeId,
            @Schema(description = "关系类型：PREREQUISITE、RELATED、CONTAINS", example = "PREREQUISITE") String relationType,
            @Schema(description = "关系权重", example = "1") BigDecimal weight
    ) {
    }

    public record KnowledgeExtractRequest(
            @Schema(description = "资源 ID", example = "1") Long resourceId
    ) {
    }

    public record RecommendationRequest(
            @Schema(description = "班级 ID", example = "1") Long classId,
            @Schema(description = "学生用户 ID", example = "2") Long studentId
    ) {
    }

    public record AiReviewRequest(
            @Schema(description = "目标类型：SUBMISSION、EXAM_ATTEMPT", example = "SUBMISSION") String targetType,
            @Schema(description = "目标 ID", example = "1") Long targetId
    ) {
    }

    public record ChangePasswordRequest(
            @Schema(description = "当前密码", example = "<LOCAL_PASSWORD>") String oldPassword,
            @Schema(description = "新密码", example = "<LOCAL_PASSWORD>") String newPassword,
            @Schema(description = "确认新密码", example = "<LOCAL_PASSWORD>") String confirmPassword
    ) {
    }

    public record ResetPasswordRequest(
            @Schema(description = "邮箱", example = "student001@example.com") String email,
            @Schema(description = "邮箱验证码", example = "482910") String code,
            @Schema(description = "新密码", example = "<LOCAL_PASSWORD>") String password,
            @Schema(description = "确认新密码", example = "<LOCAL_PASSWORD>") String confirmPassword
    ) {
    }
    public record UpdateProfileRequest(
            @Schema(description = "真实姓名") String realName,
            @Schema(description = "邮箱") String email,
            @Schema(description = "邮箱验证码，仅更换邮箱时必填") String emailCode,
            @Schema(description = "头像地址") String avatarUrl,
            @Schema(description = "学校") String school,
            @Schema(description = "院系，教师可填") String department,
            @Schema(description = "职称/年级，教师可填") String title
    ) {
    }

    public record UpdateTeacherStudentRequest(
            @Schema(description = "姓名") String name,
            @Schema(description = "邮箱") String email,
            @Schema(description = "学校") String school,
            @Schema(description = "学院") String college,
            @Schema(description = "专业") String major
    ) {
    }

    public record CreateTeacherStudentRequest(
            @Schema(description = "姓名", example = "张三") String name,
            @Schema(description = "学号", example = "20240001") String studentNo,
            @Schema(description = "邮箱", example = "student@example.com") String email,
            @Schema(description = "学校", example = "东北大学") String school,
            @Schema(description = "学院", example = "软件学院") String college,
            @Schema(description = "专业", example = "软件工程") String major,
            @Schema(description = "班级 ID，可选；传入后自动加入班级") Long classId,
            @Schema(description = "初始密码可选，缺省时系统安全生成并仅返回一次") String password
    ) {
    }

    public record UpdateClassRequest(
            @Schema(description = "班级名称") String className,
            @Schema(description = "学期") String semester,
            @Schema(description = "课程名称") String courseName,
            @Schema(description = "课程编号") String courseCode,
            @Schema(description = "院系") String department,
            @Schema(description = "学分") Integer credit,
            @Schema(description = "学时") Integer hours,
            @Schema(description = "考核方式") String examType,
            @Schema(description = "授课教师") String teacher,
            @Schema(description = "先修课程") String prerequisite,
            @Schema(description = "教材") String textbook,
            @Schema(description = "课程简介") String courseDescription,
            @Schema(description = "课程封面地址") String coverUrl,
            @Schema(description = "课程目录节点") List<Map<String, Object>> catalogNodes,
            @Schema(description = "开始日期") LocalDate startDate,
            @Schema(description = "结束日期") LocalDate endDate
    ) {
    }

    public record UpdateResourceRequest(
            @Schema(description = "资源标题") String resourceTitle,
            @Schema(description = "资源类型") String resourceType,
            @Schema(description = "所属课程目录节点 ID，空表示整门课程共享") Long catalogNodeId,
            @Schema(description = "文件访问地址") String fileUrl,
            @Schema(description = "文件名") String fileName,
            @Schema(description = "文件大小") Long fileSize,
            @Schema(description = "文件 MIME 类型") String mimeType,
            @Schema(description = "视频时长") Integer durationSeconds,
            @Schema(description = "关联知识点 ID 列表") List<Long> knowledgeNodeIds,
            @Schema(description = "是否允许下载") Boolean downloadEnabled
    ) {
    }

    public record UpdateTaskRequest(
            @Schema(description = "课程目录节点 ID") Long catalogNodeId,
            @Schema(description = "任务标题") String taskTitle,
            @Schema(description = "任务类型") String taskType,
            @Schema(description = "任务说明") String description,
            @Schema(description = "关联资源 ID 列表") List<Long> resourceIds,
            @Schema(description = "关联知识点 ID 列表") List<Long> knowledgeNodeIds,
            @Schema(description = "关联试卷 ID，测验任务使用") Long paperId,
            @Schema(description = "开始时间") LocalDateTime startAt,
            @Schema(description = "截止时间") LocalDateTime deadlineAt,
            @Schema(description = "提交方式") String submitMethod,
            @Schema(description = "总分") BigDecimal totalScore,
            @Schema(description = "成绩构成项，如平时成绩/课程考核") String scoreComponent,
            @Schema(description = "是否允许迟交") Boolean allowLateSubmit,
            @Schema(description = "状态") String status,
            java.util.Map<String,Object> gradingRubric
    ) {
        public UpdateTaskRequest(Long catalogNodeId, String taskTitle, String taskType, String description, List<Long> resourceIds, List<Long> knowledgeNodeIds, Long paperId, LocalDateTime startAt, LocalDateTime deadlineAt, String submitMethod, BigDecimal totalScore, String scoreComponent, Boolean allowLateSubmit, String status) {
            this(catalogNodeId, taskTitle, taskType, description, resourceIds, knowledgeNodeIds, paperId, startAt, deadlineAt, submitMethod, totalScore, scoreComponent, allowLateSubmit, status, null);
        }
    }

    public record UpdateQuestionRequest(
            @Schema(description = "课程目录节点 ID") Long catalogNodeId,
            @Schema(description = "题型") String questionType,
            @Schema(description = "题干") String stem,
            @Schema(description = "选项") List<String> options,
            @Schema(description = "标准答案") String answer,
            @Schema(description = "解析") String analysis,
            @Schema(description = "难度") String difficulty,
            @Schema(description = "分值") BigDecimal score,
            @Schema(description = "编程题语言") String codingLanguage,
            @Schema(description = "编程题测试用例 JSON") String testCases,
            @Schema(description = "关联知识点 ID 列表") List<Long> knowledgeNodeIds
    ) {
    }

    public record UpdateKnowledgeNodeRequest(
            @Schema(description = "所属课程 ID") Long courseId,
            @Schema(description = "所属课程目录节点 ID") Long catalogNodeId,
            @Schema(description = "知识点名称") String nodeName,
            @Schema(description = "知识点编码") String nodeCode,
            @Schema(description = "描述") String description,
            @Schema(description = "难度") String difficulty,
            @Schema(description = "层级") Integer level,
            @Schema(description = "父知识点 ID") Long parentId
    ) {
    }

    public record UpdateKnowledgeEdgeRequest(
            @Schema(description = "关系类型") String relationType,
            @Schema(description = "关系权重") BigDecimal weight
    ) {
    }

    public record CreatePaperRequest(
            @Schema(description = "班级 ID", example = "1") Long classId,
            @Schema(description = "试卷标题", example = "Python 基础测验") String paperTitle,
            @Schema(description = "总分", example = "100") BigDecimal totalScore,
            @Schema(description = "考试时长，单位分钟", example = "60") Integer durationMinutes,
            @Schema(description = "组卷方式：MANUAL、RANDOM", example = "MANUAL") String generateType,
            @Schema(description = "选中的题目列表") List<PaperQuestionItem> questions,
            @Schema(description = "创建人 ID", example = "1") Long createdBy
    ) {
    }

    public record PaperQuestionItem(
            @Schema(description = "题目 ID", example = "1") Long id,
            @Schema(description = "题目分值", example = "5") BigDecimal questionScore,
            @Schema(description = "排序", example = "1") Integer sortOrder
    ) {
    }

    public record FileUploadResponse(
            @Schema(description = "文件访问路径", example = "/uploads/2026/06/abc123.jpg") String fileUrl,
            @Schema(description = "原始文件名", example = "avatar.jpg") String fileName,
            @Schema(description = "文件大小（字节）", example = "102400") Long fileSize,
            @Schema(description = "MIME 类型", example = "image/jpeg") String mimeType
    ) {
    }
}
