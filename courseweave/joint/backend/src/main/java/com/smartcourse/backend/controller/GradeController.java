package com.smartcourse.backend.controller;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.service.ClassAccess;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.common.PageResult;
import com.smartcourse.backend.entity.GradeItem;
import com.smartcourse.backend.entity.StudentProfile;
import com.smartcourse.backend.entity.TeachingClass;
import com.smartcourse.backend.entity.User;
import com.smartcourse.backend.repository.StudentProfileRepository;
import com.smartcourse.backend.repository.TeachingClassRepository;
import com.smartcourse.backend.repository.UserRepository;
import com.smartcourse.backend.service.AiLearningRecommendationService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import com.smartcourse.backend.service.GradebookService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/grades")
public class GradeController {

    private final ClassAccess access;

    private void checkStudent(Long classId, Long studentId) {
        if (studentId == null) throw new BusinessException(400, "请选择学生");
        access.read(classId);
        if (!access.isTeacher() && !studentId.equals(access.studentId())) {
            throw new BusinessException(403, "仅可查询本人的成绩");
        }
        access.studentIn(classId, studentId);
    }

    private final GradebookService gradebook;
    private final TeachingClassRepository teachingClassRepository;
    private final UserRepository userRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final AiLearningRecommendationService aiLearningRecommendationService;

    public GradeController(
            GradebookService gradebook,
            TeachingClassRepository teachingClassRepository,
            UserRepository userRepository,
            StudentProfileRepository studentProfileRepository,
            AiLearningRecommendationService aiLearningRecommendationService,
            ClassAccess access
    ) {
        this.access = access;
        this.gradebook = gradebook;
        this.teachingClassRepository = teachingClassRepository;
        this.userRepository = userRepository;
        this.studentProfileRepository = studentProfileRepository;
        this.aiLearningRecommendationService = aiLearningRecommendationService;
    }

    @GetMapping
    public ApiResponse<PageResult<GradeItem>> listGrades(
            @RequestParam Long classId,
            @RequestParam Long studentId,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "10") Integer pageSize
    ) {
        checkStudent(classId, studentId);
        if (page == null || page < 1 || pageSize == null || pageSize < 1 || pageSize > 1000)
            throw new BusinessException(400, "分页参数无效");
        List<GradeItem> records = gradebook.studentRelease(classId, studentId).records();
        var slice = records.stream().skip((long) (page - 1) * pageSize).limit(pageSize).toList();
        return ApiResponse.success(new PageResult<>(slice, page, pageSize, (long) records.size()));
    }

    @GetMapping("/summary")
    public ApiResponse<Map<String, Object>> summary(@RequestParam Long classId) {
        return ApiResponse.success(gradebook.releasedSummary(classId));
    }

    @GetMapping(value = "/export", produces = "text/csv;charset=UTF-8")
    public ResponseEntity<byte[]> exportStudentGrades(
            @RequestParam Long classId,
            @RequestParam Long studentId
    ) {
        checkStudent(classId, studentId);
        TeachingClass teachingClass = teachingClassRepository.findById(classId).orElse(null);
        User student = userRepository.findByIdAndDeletedFalse(studentId).orElse(null);
        StudentProfile profile = studentProfileRepository.findByUserIdAndDeletedFalse(studentId).orElse(null);
        var released = gradebook.studentRelease(classId, studentId);
        List<GradeItem> records = released.records();
        var scores = released.scores();

        List<List<String>> rows = new ArrayList<>();
        rows.add(List.of("学生姓名", student == null ? "" : nullToEmpty(student.getRealName())));
        rows.add(List.of("学号", profile == null ? (student == null ? "" : nullToEmpty(student.getUsername())) : nullToEmpty(profile.getStudentNo())));
        rows.add(List.of("班级", teachingClass == null ? "" : nullToEmpty(teachingClass.getClassName())));
        rows.add(List.of("学期", teachingClass == null ? "" : nullToEmpty(teachingClass.getSemester())));
        rows.add(List.of("阶段成绩（百分制）", decimalText(scores.stageScore())));
        rows.add(List.of("最终综合成绩", decimalText(scores.finalScore())));
        rows.add(List.of("已完成权重（%）", decimalText(scores.completedWeight())));
        for (var part : scores.components()) {
            rows.add(List.of(part.label(), "权重（%）", decimalText(part.value()), "组成得分率（%）", decimalText(part.percent())));
        }
        rows.add(List.of("成绩数量", String.valueOf(records.size())));
        rows.add(List.of());
        rows.add(List.of("任务", "来源", "得分", "满分", "得分率", "状态", "评分时间", "发布时间", "更正时间"));
        for (GradeItem grade : records) {
            rows.add(List.of(
                    nullToEmpty(grade.getTaskTitle()),
                    nullToEmpty(grade.getSourceType()),
                    decimalText(grade.getScore()),
                    decimalText(grade.getTotalScore()),
                    percentText(grade.getScore(), grade.getTotalScore()),
                    status(grade),
                    time(grade.getGradedAt()),
                    time(grade.getPublishedAt()),
                    time(grade.getCorrectedAt())
            ));
        }
        return csvResponse("student-grades.csv", rows);
    }
    @org.springframework.web.bind.annotation.GetMapping("/student-recommendations")
    public ApiResponse<Map<String,Object>> savedGenerateStudentRecommendation(@org.springframework.web.bind.annotation.RequestParam Long classId, @org.springframework.web.bind.annotation.RequestParam Long studentId){
        return generateStudentRecommendation(Map.of("classId",classId,"studentId",studentId));
    }

    @PostMapping("/student-recommendations")
    public ApiResponse<Map<String, Object>> generateStudentRecommendation(@RequestBody Map<String, Object> body) {
        Long classId = RequestMaps.longValue(body, "classId");
        Long studentId = RequestMaps.longValue(body, "studentId");
        checkStudent(classId, studentId);
        return ApiResponse.success(aiLearningRecommendationService.generateRecommendation(classId, studentId));
    }

    private ResponseEntity<byte[]> csvResponse(String filename, List<List<String>> rows) {
        StringBuilder builder = new StringBuilder("\uFEFF");
        for (List<String> row : rows) {
            builder.append(row.stream().map(this::csvEscape).collect(java.util.stream.Collectors.joining(","))).append("\r\n");
        }
        byte[] body = builder.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename, java.nio.charset.StandardCharsets.UTF_8).build().toString())
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(body);
    }

    private String csvEscape(String value) {
        String safe = value == null ? "" : value;
        if (!safe.stripLeading().isEmpty() && "=+-@".indexOf(safe.stripLeading().charAt(0)) >= 0)
            safe = "'" + safe;
        if (safe.contains(",") || safe.contains("\"") || safe.contains("\n") || safe.contains("\r")) {
            return "\"" + safe.replace("\"", "\"\"") + "\"";
        }
        return safe;
    }

    private static String time(java.time.LocalDateTime value) {
        return value == null ? "" : value.toString().replace('T', ' ');
    }

    private static String status(GradeItem grade) {
        if ("EXEMPT".equals(grade.getOutcome())) return "免计入";
        if (grade.getCorrectedAt() != null) return "已更正";
        if ("ABSENT".equals(grade.getOutcome())) return "缺考";
        if ("MISSING".equals(grade.getOutcome())) return "未提交";
        return "已发布";
    }

    private String decimalText(BigDecimal value) {
        return value == null ? "" : value.stripTrailingZeros().toPlainString();
    }

    private String percentText(BigDecimal score, BigDecimal totalScore) {
        if (score == null || totalScore == null || totalScore.compareTo(BigDecimal.ZERO) <= 0) {
            return "";
        }
        return score.multiply(BigDecimal.valueOf(100)).divide(totalScore, 2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + "%";
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
