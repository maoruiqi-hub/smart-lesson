package com.smartcourse.backend.controller;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.service.ClassAccess;
import com.smartcourse.backend.service.GradebookService;
import com.smartcourse.backend.service.GradebookService.*;
import com.smartcourse.backend.service.GradeMath;
import com.smartcourse.backend.service.GradeWeights;
import com.smartcourse.backend.service.KnowledgeMasteryService;
import com.smartcourse.backend.service.PythonCourseService;
import org.springframework.transaction.annotation.Transactional;
import com.smartcourse.backend.entity.*;
import com.smartcourse.backend.repository.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "教师端-成绩分析")
@RestController
@RequestMapping("/api/teacher/grades")
public class TeacherGradeController {

    @Autowired private ClassAccess access;
    @Autowired private PythonCourseService courses;

    @Autowired private GradeWeights gradeWeights;
    @Autowired private jakarta.persistence.EntityManager em;
    private final TeachingClassRepository teachingClassRepository;
    private final LearningTaskRepository learningTaskRepository;
    private final com.smartcourse.backend.service.AiLearningRecommendationService aiLearningRecommendationService;
    private final GradebookService grades;
    private final KnowledgeMasteryService mastery;

    public TeacherGradeController(TeachingClassRepository classes, LearningTaskRepository tasks,
            com.smartcourse.backend.service.AiLearningRecommendationService ai, GradebookService grades,
            KnowledgeMasteryService mastery) {
        this.teachingClassRepository=classes;
        this.learningTaskRepository=tasks;
        this.aiLearningRecommendationService=ai;
        this.grades=grades;
        this.mastery=mastery;
    }

    private Book book(TeachingClass tc) {
        return grades.read(tc.getId(),Filter.all(),true);
    }

    private static Map<String,Object> fields(Object... values) {
        var row=new LinkedHashMap<String,Object>();
        for(int i=0;i<values.length;i+=2) row.put((String)values[i],values[i+1]);
        return row;
    }

    private static BigDecimal mean(List<BigDecimal> values) {
        return GradeMath.stats(values,values.size(),0,0).average();
    }

    private static Double number(BigDecimal value) {
        return value==null?null:value.doubleValue();
    }

    private static BigDecimal rate(long done,long total) {
        return GradeMath.out(GradeMath.ratio(BigDecimal.valueOf(done),BigDecimal.valueOf(total)));
    }

    private static boolean required(Entry e) {
        return !"EXEMPT".equals(e.status()) && !"UPCOMING".equals(e.status());
    }

    private static boolean completed(Entry e) {
        return required(e) && (e.submittedAt()!=null || "PUBLISHED".equals(e.status()) || "CORRECTED".equals(e.status()));
    }

    private static List<Entry> records(Student student) {
        return student.records()==null?List.of():student.records();
    }

    private static BigDecimal contribution(Student student) {
        if(student.stageScore()==null) return null;
        return GradeMath.out(student.components().stream().map(GradeMath.Component::contribution)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO,BigDecimal::add));
    }

    @Operation(summary = "获取班级成绩统计")
    @GetMapping("/class-stats")
    public ApiResponse<List<Map<String, Object>>> getClassStats(
            @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        Long teacherId = parseUserId(authorization);
        List<TeachingClass> classes = teacherClasses(teacherId);

        List<Map<String,Object>> rows=new ArrayList<>();
        for(var tc:classes) {
            Book b=book(tc);
            if(b.students().isEmpty()) continue;
            var records=b.students().stream().flatMap(s->records(s).stream()).toList();
            var stats=b.stats();
            rows.add(fields("id",tc.getId(),"name",tc.getClassName(),"courseName",courseNameOf(tc),
                    "semester",tc.getSemester(),"courseId",tc.getCourseId(),"studentCount",b.students().size(),
                    "taskCount",b.tasks().size(),"averageScore",number(stats.average()),"count",stats.count(),
                    "currentAverageScore",number(stats.average()),"passRate",stats.passRate(),
                    "contribution",mean(b.students().stream().map(TeacherGradeController::contribution).toList()),
                    "activeWeight",mean(b.students().stream().map(Student::completedWeight).toList()),
                    "completionRate",rate(records.stream().filter(TeacherGradeController::completed).count(),
                            records.stream().filter(TeacherGradeController::required).count())));
        }
        return ApiResponse.success(rows);
    }

    private Map<Long,List<Map<String,Object>>> abilities(Long classId) {
        var matrix=mastery.export(new KnowledgeMasteryService.Scope(classId,null,null),null,null,false);
        Map<Long,String> names=new HashMap<>();
        matrix.metrics().forEach(m->names.put(m.id(),m.name()));
        Map<Long,List<Map<String,Object>>> rows=new HashMap<>();
        for(var student:matrix.rows()) {
            List<Map<String,Object>> nodes=new ArrayList<>();
            student.cells().forEach((id,cell)->{
                if(cell.mastery()==null) return;
                int level=switch(cell.level()) { case "FLUENT"->4; case "GOOD"->3; case "BASIC"->2; default->1; };
                nodes.add(fields("id",id,"name",names.get(id),"mastery",cell.mastery(),"taskCount",cell.taskCount(),
                        "questionCount",cell.questionCount(),"level",level,"status",List.of("weak","watch","stable","strong").get(level-1),
                        "small",cell.small(),"relatedTasks",List.of()));
            });
            rows.put(student.student().id(),nodes);
        }
        return rows;
    }

    private static String risk(Student s,List<String> weak) {
        if(s.stageScore()==null) return "unknown";
        if(s.stageScore().compareTo(BigDecimal.valueOf(60))<0 || weak.size()>=2) return "risk";
        if(s.stageScore().compareTo(BigDecimal.valueOf(70))<0 || !weak.isEmpty()) return "watch";
        return "normal";
    }

    @Operation(summary = "获取学生成绩详情")
    @GetMapping("/student-stats")
    public ApiResponse<List<Map<String, Object>>> getStudentStats(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) Long classId
    ) {
        Long teacherId = parseUserId(authorization);
        List<TeachingClass> classes = teacherClasses(teacherId);

        if (classId != null) {
            classes = List.of(requireClass(classes, classId));
        }

        List<Map<String,Object>> result=new ArrayList<>();
        for(var tc:classes) {
            var b=book(tc);
            Map<Long,BigDecimal> averages=new HashMap<>();
            b.tasks().forEach(t->averages.put(t.taskId(),t.average()));
            var byStudent=abilities(tc.getId());
            String courseName=courseNameOf(tc);
            for(var s:b.students()) {
                var nodes=byStudent.getOrDefault(s.studentId(),List.of());
                var weak=nodes.stream().filter(n->"weak".equals(n.get("status")) && !Boolean.TRUE.equals(n.get("small"))).map(n->stringValue(n.get("name"))).toList();
                var rows=records(s);
                var done=rows.stream().filter(TeacherGradeController::completed).count();
                var total=rows.stream().filter(TeacherGradeController::required).count();
                var components=s.components().stream().map(part->fields("label",part.label(),"weight",part.value(),
                        "active",part.percent()!=null,"taskCount",part.taskCount(),"score",part.percent(),
                        "weightedScore",part.contribution(),"earned",part.score(),"possible",part.totalScore())).toList();
                var taskScores=new ArrayList<Map<String,Object>>();
                for(var e:rows) taskScores.add(fields("id",e.taskId(),"title",e.taskTitle(),"type",e.taskType(),
                        "score",e.percent(),"rawScore",e.score(),"totalScore",e.totalScore(),"status",e.status(),
                        "average",averages.get(e.taskId()),"gradedAt",e.gradedAt(),"published",e.published()));
                Collections.reverse(taskScores);
                result.add(fields("id",s.studentId(),"name",s.name(),"studentNo",s.studentNo(),"classId",tc.getId(),
                        "className",tc.getClassName(),"courseName",courseName,"semester",tc.getSemester(),
                        "averageScore",s.stageScore(),"currentScore",s.stageScore(),"stageScore",s.stageScore(),
                        "predictedScore",s.finalScore(),"finalScore",s.finalScore(),"contribution",contribution(s),
                        "activeWeight",s.completedWeight(),"completionRate",rate(done,total),"completedTasks",done,
                        "totalTasks",total,"componentScores",components,"taskScores",taskScores,
                        "abilityNodes",nodes,"weakPoints",weak,"risk",risk(s,weak)));
            }
        }
        return ApiResponse.success(result);
    }

    @Operation(summary = "导出教师端成绩报表")
    @GetMapping(value = "/export", produces = "text/csv;charset=UTF-8")
    public ResponseEntity<byte[]> exportTeacherGrades(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) String semester,
            @RequestParam(required = false) Long classId,
            @RequestParam(required = false) Long studentId
    ) {
        List<Map<String, Object>> stats = getStudentStats(authorization, classId).getData().stream()
                .filter(item -> semester == null || semester.isBlank() || semester.equals(item.get("semester")))
                .filter(item -> studentId == null || studentId.equals(item.get("id")))
                .toList();

        List<List<String>> rows = new ArrayList<>();
        rows.add(List.of("课程", "学期", "班级", "姓名", "学号", "阶段成绩", "最终综合成绩", "有效权重", "完成率", "完成任务", "任务总数", "风险", "薄弱点", "知识点掌握度", "任务成绩明细"));
        for (Map<String, Object> student : stats) {
            rows.add(List.of(
                    stringValue(student.get("courseName")),
                    stringValue(student.get("semester")),
                    stringValue(student.get("className")),
                    stringValue(student.get("name")),
                    stringValue(student.get("studentNo")),
                    stringValue(student.get("currentScore")),
                    stringValue(student.get("predictedScore")),
                    stringValue(student.get("activeWeight")),
                    student.get("completionRate")==null?"":stringValue(student.get("completionRate")) + "%",
                    stringValue(student.get("completedTasks")),
                    stringValue(student.get("totalTasks")),
                    riskLabel(stringValue(student.get("risk"))),
                    joinValues(student.get("weakPoints")),
                    abilitySummary(student.get("abilityNodes")),
                    taskScoreSummary(student.get("taskScores"))
            ));
        }
        return csvResponse("teacher-grade-report.csv", rows);
    }
    @org.springframework.web.bind.annotation.GetMapping("/student-recommendations")
    public ApiResponse<Map<String,Object>> savedGenerateStudentRecommendation(@org.springframework.web.bind.annotation.RequestParam Long classId, @org.springframework.web.bind.annotation.RequestParam Long studentId){
        return generateStudentRecommendation(Map.of("classId",classId,"studentId",studentId));
    }

    @Operation(summary = "生成学生个性化学习推荐")
    @PostMapping("/student-recommendations")
    public ApiResponse<Map<String, Object>> generateStudentRecommendation(@RequestBody Map<String, Object> body) {
        Long classId = RequestMaps.longValue(body, "classId");
        Long studentId = RequestMaps.longValue(body, "studentId");
        access.manage(classId);
        access.studentIn(classId, studentId);
        return ApiResponse.success(aiLearningRecommendationService.generateRecommendation(classId, studentId));
    }

    @Operation(summary = "获取班级分析图表数据")
    @GetMapping("/class-analysis")
    public ApiResponse<Map<String, Object>> getClassAnalysis(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) List<Long> classIds
    ) {
        Long teacherId = parseUserId(authorization);
        List<TeachingClass> allowed = teacherClasses(teacherId);
        List<TeachingClass> classes = classIds == null || classIds.isEmpty() ? allowed :
                classIds.stream().distinct().map(id -> requireClass(allowed, id)).toList();
        List<Map<String, Object>> configuredSegments = classes.size() == 1
                ? configuredGradeSegments(classes) : defaultGradeSegments();
        List<Book> books=classes.stream().map(this::book).toList();
        var students=books.stream().flatMap(b->b.students().stream()).toList();
        List<Map<String,Object>> distribution=new ArrayList<>();
        for(var segment:configuredSegments) {
            int min=toInt(segment.get("min"),0),max=toInt(segment.get("max"),100);
            long count=students.stream().map(Student::stageScore).filter(Objects::nonNull)
                    .filter(score->score.intValue()>=min && score.intValue()<=max).count();
            var bin=new LinkedHashMap<>(segment);
            bin.put("count",count);
            distribution.add(bin);
        }
        Map<String,List<BigDecimal>> aggregates=new LinkedHashMap<>();
        students.forEach(s->s.components().forEach(component->aggregates
                .computeIfAbsent(component.label(),key->new ArrayList<>()).add(component.percent())));
        List<Map<String,Object>> components=new ArrayList<>();
        aggregates.forEach((label,marks)->components.add(fields("label",label,"value",mean(marks))));
        List<Map<String,Object>> tasks=new ArrayList<>();
        for(Book b:books) for(var t:b.tasks()) tasks.add(fields("id",t.taskId(),"title",t.taskTitle(),
                "classId",b.classId(),"submitted",t.submitted(),"total",t.expected(),"rate",rate(t.submitted(),t.expected()),
                "published",t.published(),"averageScore",t.average()));
        return ApiResponse.success(fields("weights",books.size()==1?books.get(0).weights():List.of(),
                "distribution",distribution,"tasks",tasks,"components",components,
                "activeWeight",mean(students.stream().map(Student::completedWeight).toList())));
    }

    @Operation(summary = "获取课程成绩配置")
    @GetMapping("/course-settings")
    public ApiResponse<Map<String, Object>> getCourseGradeSettings(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam Long classId
    ) {
        Long teacherId = parseUserId(authorization);
        List<TeachingClass> classes = List.of(requireClass(teacherClasses(teacherId), classId));
        Map<String, Object> result = new LinkedHashMap<>();
        Book b=book(classes.get(0));
        result.put("weights",b.weights());
        result.put("version",b.version());
        result.put("distribution", configuredGradeSegments(classes));
        return ApiResponse.success(result);
    }

    @Operation(summary = "保存课程成绩配置")
    @Transactional
    @PutMapping("/course-settings")
    public ApiResponse<Map<String, Object>> updateCourseGradeSettings(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam Long classId,
            @RequestBody Map<String, Object> request
    ) {
        Long teacherId = parseUserId(authorization);
        TeachingClass target = requireClass(teacherClasses(teacherId), classId);
        List<TeachingClass> classes = List.of(target);
        em.refresh(target,jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
        if (!teacherId.equals(target.getTeacherId())) throw ClassAccess.denied();
        if (request.containsKey("weights")) {
            Integer version=request.containsKey("version") ? toInt(request.get("version"),-1) : null;
            gradeWeights.save(target,teacherId,version,GradeWeights.decode(request.get("weights")),
                    learningTaskRepository.findByClassIdAndDeletedFalse(classId).stream()
                            .filter(t->!"DRAFT".equals(t.getStatus())).toList());
        }
        Map<String,Object> info=new LinkedHashMap<>(parseCourseInfoMap(target.getCourseInfoJson()));
        if (request.containsKey("distribution")) {
            var rawSegments = mapList(request.get("distribution"));
            if (rawSegments.isEmpty() || rawSegments.stream().anyMatch(segment ->
                    stringValue(segment.get("label")).isBlank() || toInt(segment.get("min"),-1) < 0 ||
                    toInt(segment.get("max"),101) > 100 || toInt(segment.get("min"),0) > toInt(segment.get("max"),100))) {
                throw new BusinessException(400, "请填写有效的成绩分段");
            }
            var segments = sanitizeGradeSegments(rawSegments);
            boolean[] covered = new boolean[101];
            for (var segment : segments) {
                int min = toInt(segment.get("min"), 0);
                int max = toInt(segment.get("max"), 0);
                if (min > max || min < 0 || max > 100) throw new BusinessException(400, "分段范围应在 0 到 100 之间");
                for (int i = min; i <= max; i++) {
                    if (covered[i]) throw new BusinessException(400, "成绩分段有重叠");
                    covered[i] = true;
                }
            }
            for (boolean included : covered) {
                if (!included) throw new BusinessException(400, "成绩分段须覆盖 0 到 100 分");
            }
            info.put("gradeSegments", segments);
        }
        target.setCourseInfoJson(RequestMaps.json(info));
        teachingClassRepository.save(target);
        em.flush();
        return getCourseGradeSettings(authorization,classId);
    }

    @Operation(summary = "获取课程成绩统计")
    @GetMapping("/course-stats")
    public ApiResponse<List<Map<String, Object>>> getCourseStats(
            @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        Long teacherId = parseUserId(authorization);
        List<TeachingClass> classes = teacherClasses(teacherId);

        Map<Long, List<TeachingClass>> courseGroups = new LinkedHashMap<>();
        for (TeachingClass tc : classes) {
            courseGroups.computeIfAbsent(tc.getCourseId() == null ? -tc.getId() : tc.getCourseId(), k -> new ArrayList<>()).add(tc);
        }

        List<Map<String, Object>> result = new ArrayList<>();
        for (Map.Entry<Long, List<TeachingClass>> entry : courseGroups.entrySet()) {
            List<TeachingClass> courseClasses = entry.getValue();
            String courseName = courseNameOf(courseClasses.get(0));

            var books=courseClasses.stream().map(this::book).toList();
            var students=books.stream().flatMap(b->b.students().stream()).toList();
            int totalStudents=students.size();
            int totalTasks=books.stream().mapToInt(b->b.tasks().size()).sum();
            var stats=GradeMath.stats(students.stream().map(Student::stageScore).toList(),totalStudents,0,0);
            Map<String, Object> stat = new LinkedHashMap<>();
            stat.put("id", entry.getKey());
            stat.put("name", courseName);
            stat.put("code", firstCourseInfoValue(courseClasses, "courseCode", ""));
            stat.put("department", firstCourseInfoValue(courseClasses, "department", ""));
            stat.put("semester", firstCourseSemester(courseClasses));
            stat.put("examType", firstCourseInfoValue(courseClasses, "examType", ""));
            stat.put("updatedAt", latestCourseUpdatedAt(courseClasses));
            stat.put("classCount", courseClasses.size());
            stat.put("studentCount", totalStudents);
            stat.put("taskCount", totalTasks);
            stat.put("averageScore", number(stats.average()));
            stat.put("highestScore", number(stats.highest()));
            stat.put("lowestScore", number(stats.lowest()));
            result.add(stat);
        }

        return ApiResponse.success(result);
    }

    private List<TeachingClass> teacherClasses(Long teacherId) {
        return teachingClassRepository.findByTeacherIdAndDeletedFalse(teacherId).stream()
                .filter(tc -> !"IMPORTED".equals(tc.getClassType()))
                .filter(tc -> courses == null || courses.active(tc))
                .toList();
    }

    private TeachingClass requireClass(List<TeachingClass> allowed, Long classId) {
        return allowed.stream().filter(tc -> tc.getId().equals(classId)).findFirst()
                .orElseThrow(() -> new BusinessException(403, "无权查看或修改该教学班的成绩"));
    }

    private String courseNameOf(TeachingClass teachingClass) {
        Map<String, Object> info = courses == null ? parseCourseInfoMap(teachingClass.getCourseInfoJson()) : courses.courseInfo(teachingClass);
        String courseName = stringValue(info.get("courseName"));
        return courseName.isBlank() ? nullToEmpty(teachingClass.getClassName()) : courseName;
    }

    private String firstCourseInfoValue(List<TeachingClass> classes, String key, String fallback) {
        for (TeachingClass teachingClass : classes) {
            String value = stringValue((courses == null ? parseCourseInfoMap(teachingClass.getCourseInfoJson()) : courses.courseInfo(teachingClass)).get(key));
            if (!value.isBlank()) return value;
        }
        return fallback;
    }

    private String firstCourseSemester(List<TeachingClass> classes) {
        String infoSemester = firstCourseInfoValue(classes, "semester", "");
        if (!infoSemester.isBlank()) return infoSemester;
        for (TeachingClass teachingClass : classes) {
            String semester = nullToEmpty(teachingClass.getSemester());
            if (!semester.isBlank()) return semester;
        }
        return "";
    }

    private String latestCourseUpdatedAt(List<TeachingClass> classes) {
        LocalDateTime latest = null;
        for (TeachingClass teachingClass : classes) {
            LocalDateTime timestamp = teachingClass.getUpdatedAt() != null
                    ? teachingClass.getUpdatedAt()
                    : teachingClass.getCreatedAt();
            if (timestamp != null && (latest == null || timestamp.isAfter(latest))) {
                latest = timestamp;
            }
        }
        return latest == null ? "" : latest.toString().replace('T', ' ');
    }

    private String stringValue(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private List<Map<String, Object>> configuredGradeSegments(List<TeachingClass> classes) {
        for (TeachingClass teachingClass : classes) {
            List<Map<String, Object>> configured = mapList(parseCourseInfoMap(teachingClass.getCourseInfoJson()).get("gradeSegments"));
            if (!configured.isEmpty()) return sanitizeGradeSegments(configured);
        }
        return defaultGradeSegments();
    }

    private List<Map<String, Object>> defaultGradeSegments() {
        List<Map<String, Object>> items = new ArrayList<>();
        Object[][] values = {{"优秀", 90, 100}, {"良好", 80, 89}, {"中等", 70, 79}, {"及格", 60, 69}, {"不及格", 0, 59}};
        for (Object[] value : values) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("label", value[0]);
            item.put("min", value[1]);
            item.put("max", value[2]);
            items.add(item);
        }
        return items;
    }

    private List<Map<String, Object>> mapList(Object value) {
        if (!(value instanceof List<?> list)) return List.of();
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object item : list) {
            if (item instanceof Map<?, ?> map) {
                Map<String, Object> next = new LinkedHashMap<>();
                map.forEach((key, val) -> next.put(String.valueOf(key), val));
                result.add(next);
            }
        }
        return result;
    }

    private List<Map<String, Object>> sanitizeGradeSegments(Object raw) {
        List<Map<String, Object>> source = mapList(raw);
        List<Map<String, Object>> result = new ArrayList<>();
        for (int i = 0; i < source.size(); i++) {
            Map<String, Object> item = source.get(i);
            String label = String.valueOf(item.getOrDefault("label", "分段" + (i + 1))).trim();
            int min = Math.max(0, Math.min(100, toInt(item.get("min"), 0)));
            int max = Math.max(0, Math.min(100, toInt(item.get("max"), 100)));
            Map<String, Object> next = new LinkedHashMap<>();
            next.put("label", label.isBlank() ? "分段" + (i + 1) : label);
            next.put("min", Math.min(min, max));
            next.put("max", Math.max(min, max));
            result.add(next);
        }
        return result.isEmpty() ? defaultGradeSegments() : result;
    }

    private int toInt(Object value, int fallback) {
        if (value instanceof Number number) return number.intValue();
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (Exception ignored) {
            return fallback;
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseCourseInfoMap(String courseInfoJson) {
        if (courseInfoJson == null || courseInfoJson.isBlank()) return Map.of();
        try {
            com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            if (courseInfoJson.startsWith("\"")) courseInfoJson = mapper.readValue(courseInfoJson, String.class);
            return mapper.readValue(courseInfoJson, Map.class);
        } catch (Exception e) {
            if (courses != null) throw new BusinessException(409, "教学班原有配置无法解析，请先核对");
            return Map.of();
        }
    }

    private ResponseEntity<byte[]> csvResponse(String filename, List<List<String>> rows) {
        StringBuilder builder = new StringBuilder("\uFEFF");
        for (List<String> row : rows) {
            builder.append(row.stream().map(this::csvEscape).collect(Collectors.joining(","))).append("\r\n");
        }
        byte[] body = builder.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename, java.nio.charset.StandardCharsets.UTF_8).build().toString())
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(body);
    }

    private String csvEscape(String value) {
        String safe = value == null ? "" : value;
        if (!safe.stripLeading().isEmpty() && "=+-@".indexOf(safe.stripLeading().charAt(0))>=0) safe="'"+safe;
        if (safe.contains(",") || safe.contains("\"") || safe.contains("\n") || safe.contains("\r")) {
            return "\"" + safe.replace("\"", "\"\"") + "\"";
        }
        return safe;
    }

    private String riskLabel(String risk) {
        return switch (risk) {
            case "risk" -> "高风险";
            case "watch" -> "需关注";
            case "normal" -> "正常";
            default -> "暂无数据";
        };
    }

    private String joinValues(Object value) {
        if (value instanceof List<?> list) {
            return list.stream().map(String::valueOf).filter(item -> !item.isBlank()).distinct().collect(Collectors.joining("、"));
        }
        return stringValue(value);
    }

    private String abilitySummary(Object value) {
        if (!(value instanceof List<?> list)) return "";
        return list.stream()
                .filter(Map.class::isInstance)
                .map(item -> {
                    Map<?, ?> map = (Map<?, ?>) item;
                    return stringValue(map.get("name")) + " " + stringValue(map.get("mastery")) + "分";
                })
                .filter(item -> !item.isBlank())
                .collect(Collectors.joining("；"));
    }

    private String taskScoreSummary(Object value) {
        if (!(value instanceof List<?> list)) return "";
        return list.stream()
                .filter(Map.class::isInstance)
                .map(item -> {
                    Map<?, ?> map = (Map<?, ?>) item;
                    String title = stringValue(map.get("title"));
                    String rawScore = stringValue(map.get("rawScore"));
                    String totalScore = stringValue(map.get("totalScore"));
                    String percent = stringValue(map.get("score"));
                    return title + " ["+stringValue(map.get("status"))+"] " +
                            (percent.isBlank()?"":rawScore + "/" + totalScore + "（" + percent + "%）");
                })
                .filter(item -> !item.isBlank())
                .collect(Collectors.joining("；"));
    }
    private Long parseUserId(String authorization) {
        if (access != null) return access.teacherId();
        if (authorization == null || !authorization.startsWith("Bearer user-")) {
            throw new com.smartcourse.backend.common.BusinessException(401, "未登录或登录已过期");
        }
        return Long.valueOf(authorization.substring("Bearer user-".length()));
    }
}
