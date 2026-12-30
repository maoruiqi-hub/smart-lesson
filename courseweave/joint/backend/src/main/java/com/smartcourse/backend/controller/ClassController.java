package com.smartcourse.backend.controller;

import com.smartcourse.backend.service.PythonCourseService;
import com.smartcourse.backend.service.ClassAccess;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.common.PageResult;
import com.smartcourse.backend.dto.ApiRequests.AddClassStudentRequest;
import com.smartcourse.backend.dto.ApiRequests.CreateClassRequest;
import com.smartcourse.backend.dto.ApiRequests.JoinClassRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateClassRequest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import com.smartcourse.backend.entity.ClassStudent;
import com.smartcourse.backend.entity.FoundationStudent;
import com.smartcourse.backend.entity.TeachingClass;
import com.smartcourse.backend.repository.ClassStudentRepository;
import com.smartcourse.backend.repository.TeachingClassRepository;
import com.smartcourse.backend.repository.UserRepository;
import com.smartcourse.backend.service.FoundationDataService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/classes")
public class ClassController {
    @Autowired private PythonCourseService courses;
    @Autowired private ClassAccess access;

    private final TeachingClassRepository teachingClassRepository;
    private final ClassStudentRepository classStudentRepository;
    private final UserRepository userRepository;
    private final FoundationDataService foundationDataService;

    public ClassController(
            TeachingClassRepository teachingClassRepository,
            ClassStudentRepository classStudentRepository,
            UserRepository userRepository,
            FoundationDataService foundationDataService
    ) {
        this.teachingClassRepository = teachingClassRepository;
        this.classStudentRepository = classStudentRepository;
        this.userRepository = userRepository;
        this.foundationDataService = foundationDataService;
    }

    @Transactional
    @PostMapping
    public ApiResponse<Map<String, Object>> createClass(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody CreateClassRequest request
    ) {
        Long teacherId = access == null ? parseUserId(authorization) : access.teacherId();
        TeachingClass teachingClass = new TeachingClass();
        teachingClass.setTeacherId(teacherId);
        if (courses != null) {
            if (request.className() == null || request.className().isBlank() || request.semester() == null || request.semester().isBlank())
                throw new BusinessException(400, "请填写教学班名称和学期");
            teachingClass.setCourseId(courses.courseId());
        }
        if (request.startDate()!=null && request.endDate()!=null && request.endDate().isBefore(request.startDate()))
            throw new BusinessException(400, "结束日期不能早于开始日期");
        teachingClass.setClassName(request.className() == null ? null : request.className().trim());
        teachingClass.setSemester(request.semester() == null ? null : request.semester().trim());
        teachingClass.setCourseInfoJson(courses != null ? "{}" : buildCourseInfoJson(
                request.courseName(), request.courseCode(), request.department(),
                request.credit(), request.hours(), request.examType(),
                request.teacher(), request.prerequisite(), request.textbook(),
                request.courseDescription(), request.coverUrl()));
        teachingClass.setStartDate(request.startDate());
        teachingClass.setEndDate(request.endDate());
        teachingClass.setStatus("OPEN");
        teachingClass.setClassType("COURSE");
        teachingClass.setInviteCode(generateInviteCode());
        return ApiResponse.success(toClassSummary(teachingClassRepository.save(teachingClass)));
    }

    @GetMapping
    public ApiResponse<PageResult<Map<String, Object>>> listClasses(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "10") Integer pageSize
    ) {
        Long teacherId = access == null ? parseUserId(authorization) : access.teacherId();
        List<Map<String, Object>> allRecords = teachingClassRepository.findByTeacherIdAndDeletedFalse(teacherId).stream()
                .filter(tc -> courses == null || courses.active(tc))
                .filter(tc -> !"IMPORTED".equals(tc.getClassType()))
                .map(this::toClassSummary)
                .toList();
        int safePage = Math.max(page == null ? 1 : page, 1);
        int safePageSize = Math.max(pageSize == null ? 10 : pageSize, 1);
        int fromIndex = Math.min((safePage - 1) * safePageSize, allRecords.size());
        int toIndex = Math.min(fromIndex + safePageSize, allRecords.size());
        return ApiResponse.success(new PageResult<>(
                allRecords.subList(fromIndex, toIndex),
                safePage,
                safePageSize,
                (long) allRecords.size()
        ));
    }

    @GetMapping("/imported")
    public ApiResponse<List<Map<String, Object>>> listImportedClasses() {
        return ApiResponse.success(foundationDataService.activeClasses().stream()
                .map(foundationDataService::classSummary)
                .toList());
    }

    @GetMapping("/{classId}")
    public ApiResponse<Map<String, Object>> getClassDetail(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long classId
    ) {
        Long teacherId = access == null ? parseUserId(authorization) : access.teacherId();
        return ApiResponse.success(toClassSummary(findTeacherClass(classId, teacherId)));
    }

    @Transactional
    @PostMapping("/{classId}/students")
    public ApiResponse<ClassStudent> addStudent(@PathVariable Long classId, @RequestBody AddClassStudentRequest request) {
        teachingClassRepository.findById(classId)
                .filter(tc -> !Boolean.TRUE.equals(tc.getDeleted()))
                .orElseThrow(() -> new BusinessException(404, "班级不存在"));
        if (access != null) access.manage(classId);
        Long studentId = resolveStudentId(request);
        classStudentRepository.findByClassIdAndStudentIdAndDeletedFalse(classId, studentId)
                .ifPresent(existing -> {
                    throw new BusinessException(409, "学生已在班级中");
                });

        ClassStudent classStudent = new ClassStudent();
        classStudent.setClassId(classId);
        classStudent.setStudentId(studentId);
        classStudent.setJoinedAt(LocalDateTime.now());
        classStudent.setStatus("ACTIVE");
        return ApiResponse.success(classStudentRepository.save(classStudent));
    }

    @Transactional
    @PostMapping("/{classId}/foundation-classes/{foundationClassId}/students")
    public ApiResponse<Map<String, Object>> addFoundationClassStudents(@PathVariable Long classId, @PathVariable Long foundationClassId) {
        teachingClassRepository.findById(classId)
                .filter(tc -> !Boolean.TRUE.equals(tc.getDeleted()))
                .orElseThrow(() -> new BusinessException(404, "班级不存在"));
        if (access != null) access.manage(classId);
        List<FoundationStudent> students = foundationDataService.studentsInFoundationClass(foundationClassId);
        int added = 0;
        int skipped = 0;
        for (FoundationStudent foundationStudent : students) {
            Long studentId = foundationDataService.resolveOrCreateStudentUser(foundationStudent.getId()).getId();
            if (classStudentRepository.findByClassIdAndStudentIdAndDeletedFalse(classId, studentId).isPresent()) {
                skipped++;
                continue;
            }
            ClassStudent relation = new ClassStudent();
            relation.setClassId(classId);
            relation.setStudentId(studentId);
            relation.setJoinedAt(LocalDateTime.now());
            relation.setStatus("ACTIVE");
            classStudentRepository.save(relation);
            added++;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("addedCount", added);
        result.put("skippedCount", skipped);
        result.put("totalCount", students.size());
        return ApiResponse.success(result);
    }

    @GetMapping("/{classId}/students")
    public ApiResponse<PageResult<ClassStudent>> listStudents(
            @PathVariable Long classId,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "10") Integer pageSize
    ) {
        if (access != null) access.manage(classId);
        List<ClassStudent> records = classStudentRepository.findByClassIdAndDeletedFalse(classId);
        return ApiResponse.success(new PageResult<>(records, page, pageSize, (long) records.size()));
    }

    @Transactional
    @PutMapping("/{classId}")
    public ApiResponse<Map<String, Object>> updateClass(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long classId,
            @RequestBody UpdateClassRequest request
    ) {
        Long teacherId = access == null ? parseUserId(authorization) : access.teacherId();
        TeachingClass teachingClass = findTeacherClass(classId, teacherId);
        if (request.className() != null) {
            if (request.className().isBlank()) throw new BusinessException(400, "请填写教学班名称");
            teachingClass.setClassName(request.className().trim());
        }
        if (request.semester() != null) {
            if (request.semester().isBlank()) throw new BusinessException(400, "请填写学期");
            teachingClass.setSemester(request.semester().trim());
        }
        if (courses == null && (request.courseName() != null || request.courseCode() != null || request.department() != null
                || request.credit() != null || request.hours() != null || request.examType() != null
                || request.teacher() != null || request.prerequisite() != null || request.textbook() != null
                || request.courseDescription() != null || request.coverUrl() != null
                || request.catalogNodes() != null)) {
            java.util.Map<String, Object> existing = parseCourseInfoJson(teachingClass.getCourseInfoJson());
            if (request.courseName() != null) existing.put("courseName", request.courseName());
            if (request.courseCode() != null) existing.put("courseCode", request.courseCode());
            if (request.department() != null) existing.put("department", request.department());
            if (request.credit() != null) existing.put("credit", request.credit());
            if (request.hours() != null) existing.put("hours", request.hours());
            if (request.examType() != null) existing.put("examType", request.examType());
            if (request.teacher() != null) existing.put("teacher", request.teacher());
            if (request.prerequisite() != null) existing.put("prerequisite", request.prerequisite());
            if (request.textbook() != null) existing.put("textbook", request.textbook());
            if (request.courseDescription() != null) existing.put("description", request.courseDescription());
            if (request.coverUrl() != null) existing.put("coverUrl", request.coverUrl());
            if (request.catalogNodes() != null) existing.put("catalogNodes", request.catalogNodes());
            teachingClass.setCourseInfoJson(RequestMaps.json(existing));
        }
        if (request.startDate() != null) {
            teachingClass.setStartDate(request.startDate());
        }
        if (request.endDate() != null) {
            teachingClass.setEndDate(request.endDate());
        }
        if (teachingClass.getStartDate()!=null && teachingClass.getEndDate()!=null
                && teachingClass.getEndDate().isBefore(teachingClass.getStartDate()))
            throw new BusinessException(400, "结束日期不能早于开始日期");
        return ApiResponse.success(toClassSummary(teachingClassRepository.save(teachingClass)));
    }

    @DeleteMapping("/{classId}")
    public ApiResponse<Void> deleteClass(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long classId
    ) {
        Long teacherId = access == null ? parseUserId(authorization) : access.teacherId();
        TeachingClass teachingClass = findTeacherClass(classId, teacherId);
        teachingClass.setDeleted(true);
        teachingClassRepository.save(teachingClass);
        return ApiResponse.success();
    }

    @Transactional
    @PutMapping("/{classId}/archive")
    public ApiResponse<Map<String, Object>> archiveClass(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long classId
    ) {
        Long teacherId = access == null ? parseUserId(authorization) : access.teacherId();
        TeachingClass teachingClass = findTeacherClass(classId, teacherId);
        teachingClass.setStatus("ARCHIVED");
        return ApiResponse.success(toClassSummary(teachingClassRepository.save(teachingClass)));
    }

    @DeleteMapping("/{classId}/students/{studentId}")
    public ApiResponse<Void> removeStudent(@PathVariable Long classId, @PathVariable Long studentId) {
        if (access != null) access.manage(classId);
        ClassStudent classStudent = classStudentRepository.findByClassIdAndStudentIdAndDeletedFalse(classId, studentId)
                .orElseThrow(() -> new BusinessException(404, "学生不在该班级中"));
        classStudent.setDeleted(true);
        classStudentRepository.save(classStudent);
        return ApiResponse.success();
    }

    @Transactional
    @PostMapping("/join")
    public ApiResponse<TeachingClass> joinByInviteCode(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody JoinClassRequest request
    ) {
        if (access != null) access.studentId();
        String inviteCode = request.inviteCode();
        if (inviteCode == null || inviteCode.isBlank()) {
            throw new BusinessException(400, "邀请码不能为空");
        }

        TeachingClass teachingClass = teachingClassRepository.findByInviteCodeAndDeletedFalse(inviteCode.trim())
                .filter(tc -> courses == null || courses.active(tc))
                .orElseThrow(() -> new BusinessException(404, "邀请码无效或班级不存在"));

        if (!"OPEN".equals(teachingClass.getStatus())) {
            throw new BusinessException(400, "该班级已关闭，无法加入");
        }

        Long studentId = parseUserId(authorization);
        userRepository.findByIdAndDeletedFalse(studentId)
                .filter(user -> "STUDENT".equals(user.getUserType()))
                .orElseThrow(() -> new BusinessException(404, "学生不存在"));

        classStudentRepository.findByClassIdAndStudentIdAndDeletedFalse(teachingClass.getId(), studentId)
                .ifPresent(existing -> {
                    throw new BusinessException(409, "你已在该班级中");
                });

        ClassStudent classStudent = new ClassStudent();
        classStudent.setClassId(teachingClass.getId());
        classStudent.setStudentId(studentId);
        classStudent.setJoinedAt(LocalDateTime.now());
        classStudent.setStatus("ACTIVE");
        classStudentRepository.save(classStudent);

        return ApiResponse.success(teachingClass);
    }

    @GetMapping("/student")
    public ApiResponse<List<Map<String, Object>>> getStudentClasses(
            @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        Long studentId = parseUserId(authorization);
        if (access != null) access.studentId();
        List<ClassStudent> relations = classStudentRepository.findByStudentIdAndDeletedFalse(studentId);
        List<Map<String, Object>> result = new ArrayList<>();
        for (ClassStudent cs : relations) {
            if (!Boolean.TRUE.equals(cs.getDeleted()) && (courses == null || "ACTIVE".equals(cs.getStatus()))) {
                teachingClassRepository.findById(cs.getClassId())
                        .filter(tc -> !Boolean.TRUE.equals(tc.getDeleted()))
                        .filter(tc -> courses == null || courses.active(tc) && "OPEN".equals(tc.getStatus()))
                        .ifPresent(tc -> {
                            Map<String, Object> item = new LinkedHashMap<>();
                            item.put("id", tc.getId());
                            item.put("teacherId", tc.getTeacherId());
                            item.put("className", tc.getClassName());
                            item.put("semester", tc.getSemester());
                            item.put("courseId", tc.getCourseId());
                            item.put("courseInfoJson", courses == null ? tc.getCourseInfoJson() : courses.encode(courses.studentCourseInfo(tc)));
                            item.put("startDate", tc.getStartDate());
                            item.put("endDate", tc.getEndDate());
                            item.put("status", tc.getStatus());

                            item.put("classType", tc.getClassType());
                            // 查询教师名称
                            userRepository.findById(tc.getTeacherId())
                                    .ifPresentOrElse(
                                            user -> item.put("teacherName", user.getRealName() != null ? user.getRealName() : user.getUsername()),
                                            () -> item.put("teacherName", "教师 " + tc.getTeacherId())
                                    );
                            result.add(item);
                        });
            }
        }
        return ApiResponse.success(result);
    }

    private Long resolveStudentId(AddClassStudentRequest request) {
        if (request != null && request.foundationStudentId() != null) {
            return foundationDataService.resolveOrCreateStudentUser(request.foundationStudentId()).getId();
        }
        Long studentId = request == null ? null : request.studentId();
        if (studentId == null) {
            throw new BusinessException(400, "请选择学生");
        }
        userRepository.findByIdAndDeletedFalse(studentId)
                .filter(user -> "STUDENT".equals(user.getUserType()))
                .orElseThrow(() -> new BusinessException(404, "学生不存在"));
        return studentId;
    }
    private Long parseUserId(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer user-")) {
            throw new BusinessException(401, "未登录或登录已过期");
        }
        return Long.valueOf(authorization.substring("Bearer user-".length()));
    }

    private TeachingClass findTeacherClass(Long classId, Long teacherId) {
        return teachingClassRepository.findById(classId)
                .filter(tc -> !Boolean.TRUE.equals(tc.getDeleted()))
                .filter(tc -> teacherId.equals(tc.getTeacherId()) && (courses == null || courses.active(tc)))
                .orElseThrow(() -> new BusinessException(404, "班级不存在"));
    }

    private Map<String, Object> toClassSummary(TeachingClass teachingClass) {
        LinkedHashMap<String, Object> summary = new LinkedHashMap<>();
        Map<String, Object> courseInfo = courses != null ? courses.courseInfo(teachingClass) : parseCourseInfoJson(teachingClass.getCourseInfoJson());
        String teacherName = resolveTeacherName(teachingClass.getTeacherId());
        courseInfo.put("teacher", teacherName);
        summary.put("id", teachingClass.getId());
        summary.put("teacherId", teachingClass.getTeacherId());
        summary.put("teacherName", teacherName);
        summary.put("className", teachingClass.getClassName());
        summary.put("semester", teachingClass.getSemester());
        summary.put("courseId", teachingClass.getCourseId());
        summary.put("courseInfoJson", courses == null ? teachingClass.getCourseInfoJson() : courses.encode(courseInfo));
        summary.put("courseInfo", courseInfo);
        summary.put("startDate", teachingClass.getStartDate());
        summary.put("endDate", teachingClass.getEndDate());
        summary.put("status", teachingClass.getStatus());
        summary.put("inviteCode", teachingClass.getInviteCode());
        summary.put("createdAt", teachingClass.getCreatedAt());
        summary.put("studentCount", classStudentRepository.findByClassIdAndDeletedFalse(teachingClass.getId()).size());
        return summary;
    }

    private String generateInviteCode() {
        return UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    }

    private String resolveTeacherName(Long teacherId) {
        if (teacherId == null) {
            return "";
        }
        return userRepository.findByIdAndDeletedFalse(teacherId)
                .map(user -> user.getRealName() != null && !user.getRealName().isBlank() ? user.getRealName() : user.getUsername())
                .orElse("教师 " + teacherId);
    }

    @SuppressWarnings("unchecked")
    private java.util.Map<String, Object> parseCourseInfoJson(String json) {
        if (json == null || json.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            return mapper.readValue(json, LinkedHashMap.class);
        } catch (Exception e) {
            return new LinkedHashMap<>();
        }
    }

    private String buildCourseInfoJson(
            String courseName,
            String courseCode,
            String department,
            Integer credit,
            Integer hours,
            String examType,
            String teacher,
            String prerequisite,
            String textbook,
            String description,
            String coverUrl
    ) {
        LinkedHashMap<String, Object> info = new LinkedHashMap<>();
        if (courseName != null) info.put("courseName", courseName);
        if (courseCode != null) info.put("courseCode", courseCode);
        if (department != null) info.put("department", department);
        if (credit != null) info.put("credit", credit);
        if (hours != null) info.put("hours", hours);
        if (examType != null) info.put("examType", examType);
        if (teacher != null) info.put("teacher", teacher);
        if (prerequisite != null) info.put("prerequisite", prerequisite);
        if (textbook != null) info.put("textbook", textbook);
        if (description != null) info.put("description", description);
        if (coverUrl != null) info.put("coverUrl", coverUrl);
        return RequestMaps.json(info);
    }
}
