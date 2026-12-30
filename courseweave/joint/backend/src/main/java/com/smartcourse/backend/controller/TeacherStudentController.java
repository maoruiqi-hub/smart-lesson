package com.smartcourse.backend.controller;

import com.smartcourse.backend.service.PythonCourseService;
import com.smartcourse.backend.service.ClassAccess;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.common.PageResult;
import com.smartcourse.backend.dto.ApiRequests.CreateTeacherStudentRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateTeacherStudentRequest;
import com.smartcourse.backend.entity.ClassStudent;
import com.smartcourse.backend.entity.FoundationStudent;
import com.smartcourse.backend.entity.StudentProfile;
import com.smartcourse.backend.entity.TeachingClass;
import com.smartcourse.backend.entity.User;
import com.smartcourse.backend.repository.ClassStudentRepository;
import com.smartcourse.backend.repository.StudentProfileRepository;
import com.smartcourse.backend.repository.TeachingClassRepository;
import com.smartcourse.backend.repository.UserRepository;
import com.smartcourse.backend.service.FoundationDataService;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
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
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/teacher/students")
public class TeacherStudentController {
    @Autowired private PythonCourseService courses;
    @Autowired private ClassAccess access;

    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final TeachingClassRepository teachingClassRepository;
    private final ClassStudentRepository classStudentRepository;
    private final UserRepository userRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final PasswordEncoder passwordEncoder;
    private final FoundationDataService foundationDataService;

    public TeacherStudentController(
            TeachingClassRepository teachingClassRepository,
            ClassStudentRepository classStudentRepository,
            UserRepository userRepository,
            StudentProfileRepository studentProfileRepository,
            PasswordEncoder passwordEncoder,
            FoundationDataService foundationDataService
    ) {
        this.teachingClassRepository = teachingClassRepository;
        this.classStudentRepository = classStudentRepository;
        this.userRepository = userRepository;
        this.studentProfileRepository = studentProfileRepository;
        this.passwordEncoder = passwordEncoder;
        this.foundationDataService = foundationDataService;
    }

    private String filterValue(String name) {
        var attrs = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        if (attrs instanceof org.springframework.web.context.request.ServletRequestAttributes servlet)
            return java.util.Objects.toString(servlet.getRequest().getParameter(name), "").trim();
        return "";
    }

    private boolean inScope(TeachingClass tc) {
        return courses == null || (courses.active(tc) && !"IMPORTED".equals(tc.getClassType())
                && (filterValue("semester").isBlank() || filterValue("semester").equals(tc.getSemester())));
    }

    @GetMapping
    public ApiResponse<PageResult<Map<String, Object>>> listStudents(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(defaultValue = "") String keyword,
            @RequestParam(required = false) Long classId,
            @RequestParam(defaultValue = "") String major
    ) {
        Long teacherId = parseUserId(authorization);
        List<TeachingClass> classes = teachingClassRepository.findByTeacherIdAndDeletedFalse(teacherId).stream()
                .filter(this::inScope)
                .filter(tc -> !"IMPORTED".equals(tc.getClassType()))
                .toList();
        if (classId != null) {
            classes = classes.stream().filter(item -> classId.equals(item.getId())).toList();
        }
        Map<Long, TeachingClass> classMap = classes.stream()
                .collect(Collectors.toMap(TeachingClass::getId, item -> item, (first, second) -> first, LinkedHashMap::new));

        List<Map<String, Object>> students = new ArrayList<>();
        for (TeachingClass teachingClass : classes) {
            List<ClassStudent> relations = classStudentRepository.findByClassIdAndDeletedFalse(teachingClass.getId());
            for (ClassStudent relation : relations) {
                userRepository.findByIdAndDeletedFalse(relation.getStudentId())
                        .filter(user -> "STUDENT".equals(user.getUserType()))
                        .ifPresent(user -> {
                            StudentProfile profile = studentProfileRepository.findByUserIdAndDeletedFalse(user.getId()).orElse(null);
                            Map<String, Object> item = studentItem(user, profile, classMap.get(relation.getClassId()), relation);
                            if (matchesFilters(item, keyword, major)) {
                                students.add(item);
                            }
                        });
            }
        }

        int safePage = Math.max(page == null ? 1 : page, 1);
        int safePageSize = Math.max(pageSize == null ? 10 : pageSize, 1);
        var rows = deduplicateStudents(students);
        int fromIndex = Math.min((safePage - 1) * safePageSize, rows.size());
        int toIndex = Math.min(fromIndex + safePageSize, rows.size());
        return ApiResponse.success(new PageResult<>(
                rows.subList(fromIndex, toIndex),
                safePage,
                safePageSize,
                (long) rows.size()
        ));
    }

    @GetMapping("/search-all")
    public ApiResponse<List<Map<String, Object>>> searchAllStudents(
            @RequestParam(defaultValue = "") String keyword
    ) {
        String normalizedKeyword = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        List<Map<String, Object>> results = foundationDataService.activeStudents().stream()
                .map(foundationDataService::studentSummary)
                .filter(item -> normalizedKeyword.isBlank() || String.join(" ",
                        stringValue(item.get("name")),
                        stringValue(item.get("studentNo")),
                        stringValue(item.get("email")),
                        stringValue(item.get("school")),
                        stringValue(item.get("college")),
                        stringValue(item.get("major")),
                        stringValue(item.get("adminClassName"))
                ).toLowerCase(Locale.ROOT).contains(normalizedKeyword))
                .toList();
        return ApiResponse.success(results);
    }

    @GetMapping(value = "/export", produces = "text/csv;charset=UTF-8")
    public ResponseEntity<byte[]> exportStudents(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(defaultValue = "") String keyword,
            @RequestParam(required = false) Long classId,
            @RequestParam(defaultValue = "") String major
    ) {
        Long teacherId = parseUserId(authorization);
        List<TeachingClass> classes = teachingClassRepository.findByTeacherIdAndDeletedFalse(teacherId).stream()
                .filter(this::inScope)
                .filter(tc -> !"IMPORTED".equals(tc.getClassType()))
                .filter(tc -> classId == null || classId.equals(tc.getId()))
                .toList();
        Map<Long, TeachingClass> classMap = classes.stream()
                .collect(Collectors.toMap(TeachingClass::getId, item -> item, (first, second) -> first, LinkedHashMap::new));

        List<Map<String, Object>> students = new ArrayList<>();
        for (TeachingClass teachingClass : classes) {
            for (ClassStudent relation : classStudentRepository.findByClassIdAndDeletedFalse(teachingClass.getId())) {
                userRepository.findByIdAndDeletedFalse(relation.getStudentId())
                        .filter(user -> "STUDENT".equals(user.getUserType()))
                        .ifPresent(user -> {
                            StudentProfile profile = studentProfileRepository.findByUserIdAndDeletedFalse(user.getId()).orElse(null);
                            Map<String, Object> item = studentItem(user, profile, classMap.get(relation.getClassId()), relation);
                            if (matchesFilters(item, keyword, major)) {
                                students.add(item);
                            }
                        });
            }
        }

        List<List<String>> rows = new ArrayList<>();
        rows.add(List.of("姓名", "学号", "邮箱", "学校", "学院", "专业", "教学班", "学期", "教学班ID", "加入时间", "状态", "最近登录"));
        for (Map<String, Object> student : deduplicateStudents(students)) {
            rows.add(List.of(
                    stringValue(student.get("name")),
                    stringValue(student.get("studentNo")),
                    stringValue(student.get("email")),
                    stringValue(student.get("school")),
                    stringValue(student.get("college")),
                    stringValue(student.get("major")),
                    stringValue(student.get("className")),
                    stringValue(student.get("semester")),
                    stringValue(student.get("classId")),
                    stringValue(student.get("joinedAt")),
                    stringValue(student.get("status")),
                    stringValue(student.get("lastLogin"))
            ));
        }
        return csvResponse("students.csv", rows);
    }

    @GetMapping(value = "/import-template", produces = "text/csv;charset=UTF-8")
    public ResponseEntity<byte[]> downloadImportTemplate() {
        return csvResponse("student-import-template.csv", List.of(
                List.of("姓名", "学号", "邮箱", "学校", "学院", "专业", "班级"),
                List.of("张三", "20260001", "student001@example.com", "东北大学", "软件学院", "软件工程", "Python 2026 春 1 班")
        ));
    }

    @Transactional
    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<Map<String, Object>> importStudents(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam("file") MultipartFile file
    ) throws java.io.IOException {
        Long teacherId = parseUserId(authorization);
        if (file == null || file.isEmpty()) {
            throw new BusinessException(400, "导入文件不能为空");
        }

        String content = new String(file.getBytes(), java.nio.charset.StandardCharsets.UTF_8)
                .replaceFirst("^\uFEFF", "");
        List<List<String>> rows = parseCsv(content);
        if (rows.size() <= 1) {
            throw new BusinessException(400, "导入文件没有学生数据");
        }

        Map<String, Integer> headers = headerIndex(rows.get(0));
        TeachingClass target = filterValue("classId").isBlank() ? null : access.manage(Long.valueOf(filterValue("classId")));
        var allowed = teachingClassRepository.findByTeacherIdAndDeletedFalse(teacherId).stream()
                .filter(this::inScope).filter(tc -> !"IMPORTED".equals(tc.getClassType())).toList();
        Map<String, TeachingClass> classByName = allowed.stream()
                .collect(Collectors.toMap(TeachingClass::getClassName, item -> item, (first, second) -> new TeachingClass(), LinkedHashMap::new));

        List<Map<String,String>> initialPasswords = new ArrayList<>();
        int success = 0;
        int skipped = 0;
        List<String> errors = new ArrayList<>();
        for (int rowIndex = 1; rowIndex < rows.size(); rowIndex++) {
            List<String> row = rows.get(rowIndex);
            if (row.stream().allMatch(String::isBlank)) {
                continue;
            }
            String requestedClass = firstNonBlank(csvCell(row, headers, "教学班"), csvCell(row, headers, "班级"));
            String requestedId = csvCell(row, headers, "教学班ID");
            TeachingClass targetClass = target != null ? target : classByName.get(requestedClass);
            if (!requestedId.isBlank() && target == null) {
                targetClass = allowed.stream().filter(tc -> tc.getId().toString().equals(requestedId))
                        .findFirst().orElse(null);
            }
            if (targetClass == null || targetClass.getId() == null
                    || !requestedId.isBlank() && !targetClass.getId().toString().equals(requestedId)
                    || !requestedClass.isBlank() && !requestedClass.equals(targetClass.getClassName())) {
                skipped++;
                errors.add("第 " + (rowIndex + 1) + " 行教学班不存在或同名，请先明确指定教学班");
                continue;
            }
            String name = csvCell(row, headers, "姓名");
            String studentNo = csvCell(row, headers, "学号");
            if (name.isBlank() || studentNo.isBlank()) {
                skipped++;
                errors.add("第 " + (rowIndex + 1) + " 行缺少姓名或学号");
                continue;
            }
            if (studentProfileRepository.findByStudentNoAndDeletedFalse(studentNo).isPresent()
                    || userRepository.findByUsernameAndDeletedFalse(studentNo).isPresent()) {
                skipped++;
                errors.add("第 " + (rowIndex + 1) + " 行学号已存在：" + studentNo);
                continue;
            }

            User user = new User();
            user.setUsername(studentNo);
            user.setRealName(name);
            user.setUserType("STUDENT");
            user.setEmail(csvCell(row, headers, "邮箱"));
            user.setAvatarUrl("");
            user.setStatus("ENABLED");
            String initial = initialPassword();
            user.setPasswordHash(passwordEncoder.encode(initial));
            User saved = userRepository.save(user);

            StudentProfile profile = new StudentProfile();
            profile.setUserId(saved.getId());
            profile.setStudentNo(studentNo);
            profile.setSchool(defaultIfBlank(csvCell(row, headers, "学校"), "东北大学"));
            profile.setDepartment(csvCell(row, headers, "学院"));
            profile.setMajor(csvCell(row, headers, "专业"));
            studentProfileRepository.save(profile);


            if (targetClass != null) {
                ClassStudent relation = new ClassStudent();
                relation.setClassId(targetClass.getId());
                relation.setStudentId(saved.getId());
                relation.setJoinedAt(java.time.LocalDateTime.now());
                relation.setStatus("ACTIVE");
                classStudentRepository.save(relation);
            }
            initialPasswords.add(Map.of("studentNo",studentNo,"initialPassword",initial));
            success++;
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("successCount", success);
        result.put("initialPasswords", initialPasswords);
        result.put("skippedCount", skipped);
        result.put("errors", errors.stream().limit(20).toList());
        return ApiResponse.success(result);
    }
    @Transactional
    @PostMapping
    public ApiResponse<Map<String, Object>> createStudent(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody CreateTeacherStudentRequest request
    ) {
        if (access != null && request.classId() != null) access.manage(request.classId());
        Long teacherId = parseUserId(authorization);

        if (request.studentNo() == null || request.studentNo().isBlank()) {
            throw new BusinessException(400, "学号不能为空");
        }
        if (request.name() == null || request.name().isBlank()) {
            throw new BusinessException(400, "姓名不能为空");
        }

        // 检查学号是否已存在
        studentProfileRepository.findByStudentNoAndDeletedFalse(request.studentNo().trim())
                .ifPresent(existing -> {
                    throw new BusinessException(409, "学号已存在");
                });

        // 创建 User
        User user = new User();
        user.setUsername(request.studentNo().trim());
        user.setRealName(request.name().trim());
        user.setUserType("STUDENT");
        user.setEmail(request.email() == null ? "" : request.email().trim());
        user.setAvatarUrl("");
        user.setStatus("ENABLED");
        boolean generated = request.password() == null || request.password().isBlank();
        String rawPassword = generated ? initialPassword() : request.password();
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        User saved = userRepository.save(user);

        // 创建 StudentProfile
        StudentProfile profile = new StudentProfile();
        profile.setUserId(saved.getId());
        profile.setStudentNo(request.studentNo().trim());
        if (request.school() != null) profile.setSchool(request.school().trim());
        if (request.college() != null) profile.setDepartment(request.college().trim());
        if (request.major() != null) profile.setMajor(request.major().trim());
        studentProfileRepository.save(profile);

        // 如果指定了班级 ID，自动加入班级
        if (request.classId() != null) {
            teachingClassRepository.findById(request.classId())
                    .filter(tc -> !Boolean.TRUE.equals(tc.getDeleted()))
                    .ifPresent(tc -> {
                        classStudentRepository.findByClassIdAndStudentIdAndDeletedFalse(tc.getId(), saved.getId())
                                .orElseGet(() -> {
                                    ClassStudent cs = new ClassStudent();
                                    cs.setClassId(tc.getId());
                                    cs.setStudentId(saved.getId());
                                    cs.setJoinedAt(java.time.LocalDateTime.now());
                                    cs.setStatus("ACTIVE");
                                    return classStudentRepository.save(cs);
                                });
                    });
        }

        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("id", saved.getId());
        result.put("name", saved.getRealName());
        result.put("studentNo", request.studentNo().trim());
        result.put("email", saved.getEmail());
        result.put("school", request.school() == null ? "" : request.school());
        result.put("college", request.college() == null ? "" : request.college());
        result.put("major", request.major() == null ? "" : request.major());
        result.put("className", "");
        if (generated) result.put("initialPassword", rawPassword);
        result.put("lastLogin", "");
        return ApiResponse.success(result);
    }

    @GetMapping("/{studentId}")
    public ApiResponse<Map<String, Object>> getStudent(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long studentId
    ) {
        Long teacherId = parseUserId(authorization);
        ClassStudent relation = teacherStudentRelation(teacherId, studentId)
                .orElseThrow(() -> new BusinessException(404, "学生不在当前教师班级中"));
        TeachingClass teachingClass = teachingClassRepository.findById(relation.getClassId())
                .orElseThrow(() -> new BusinessException(404, "班级不存在"));
        User user = userRepository.findByIdAndDeletedFalse(studentId)
                .orElseThrow(() -> new BusinessException(404, "学生不存在"));
        StudentProfile profile = studentProfileRepository.findByUserIdAndDeletedFalse(studentId).orElse(null);
        return ApiResponse.success(studentItem(user, profile, teachingClass, relation));
    }

    @PutMapping("/{studentId}")
    public ApiResponse<Map<String, Object>> updateStudent(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long studentId,
            @RequestBody UpdateTeacherStudentRequest request
    ) {
        Long teacherId = parseUserId(authorization);
        ClassStudent relation = teacherStudentRelation(teacherId, studentId)
                .orElseThrow(() -> new BusinessException(404, "学生不在当前教师班级中"));
        TeachingClass teachingClass = teachingClassRepository.findById(relation.getClassId())
                .orElseThrow(() -> new BusinessException(404, "班级不存在"));
        User user = userRepository.findByIdAndDeletedFalse(studentId)
                .orElseThrow(() -> new BusinessException(404, "学生不存在"));

        if (request.name() != null && !request.name().isBlank()) {
            user.setRealName(request.name().trim());
        }
        if (request.email() != null) {
            user.setEmail(request.email().trim());
        }
        userRepository.save(user);

        StudentProfile profile = studentProfileRepository.findByUserIdAndDeletedFalse(studentId)
                .orElseThrow(() -> new BusinessException(404, "学生资料不存在"));
        if (request.school() != null) {
            profile.setSchool(request.school().trim());
        }
        if (request.college() != null) {
            profile.setDepartment(request.college().trim());
        }
        if (request.major() != null) {
            profile.setMajor(request.major().trim());
        }
        studentProfileRepository.save(profile);

        return ApiResponse.success(studentItem(user, profile, teachingClass, relation));
    }

    @DeleteMapping("/{studentId}")
    public ApiResponse<Void> removeStudentFromTeacherClasses(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long studentId
    ) {
        Long teacherId = parseUserId(authorization);
        List<TeachingClass> classes = teachingClassRepository.findByTeacherIdAndDeletedFalse(teacherId).stream().filter(this::inScope).toList();
        if (access != null && filterValue("classId").isBlank()) throw new BusinessException(400,"移除学生时请指定教学班");
        Set<Long> classIds = classes.stream().filter(tc -> access == null || tc.getId().toString().equals(filterValue("classId"))).map(TeachingClass::getId).collect(Collectors.toSet());
        boolean removed = false;
        for (Long classId : classIds) {
            Optional<ClassStudent> relation = classStudentRepository.findByClassIdAndStudentIdAndDeletedFalse(classId, studentId);
            if (relation.isPresent()) {
                ClassStudent classStudent = relation.get();
                classStudent.setDeleted(true);
                classStudentRepository.save(classStudent);
                removed = true;
            }
        }
        if (!removed) {
            throw new BusinessException(404, "学生不在当前教师班级中");
        }
        return ApiResponse.success();
    }

    private Map<String, Object> studentItem(User user, StudentProfile profile, TeachingClass teachingClass, ClassStudent relation) {
        String studentNo = firstNonBlank(profile == null ? "" : profile.getStudentNo(), user.getUsername());
        FoundationStudent foundation = foundationDataService.findActiveStudentByNo(studentNo).orElse(null);
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", user.getId());
        item.put("foundationStudentId", foundation == null ? null : foundation.getId());
        item.put("name", firstNonBlank(foundation == null ? "" : foundation.getRealName(), user.getRealName(), user.getUsername()));
        item.put("studentNo", firstNonBlank(foundation == null ? "" : foundation.getStudentNo(), studentNo));
        item.put("email", user.getEmail() == null ? "" : user.getEmail());
        item.put("school", firstNonBlank(foundation == null ? "" : foundation.getSchool(), profile == null ? "" : profile.getSchool()));
        item.put("college", firstNonBlank(foundation == null ? "" : foundation.getCollege(), profile == null ? "" : profile.getDepartment()));
        item.put("major", firstNonBlank(foundation == null ? "" : foundation.getMajor(), profile == null ? "" : profile.getMajor()));
        item.put("semester", teachingClass == null ? null : teachingClass.getSemester());
        item.put("classId", teachingClass == null ? null : teachingClass.getId());
        item.put("className", teachingClass == null ? "" : teachingClass.getClassName());
        item.put("joinedAt", relation.getJoinedAt() == null ? "" : relation.getJoinedAt().format(DATE_TIME_FORMATTER));
        item.put("status", relation.getStatus());
        item.put("lastLogin", user.getLastLoginAt() == null ? "" : user.getLastLoginAt().format(DATE_TIME_FORMATTER));
        return item;
    }

    private List<Map<String, Object>> deduplicateStudents(List<Map<String, Object>> students) {
        record Enrollment(Object classId, Object studentId) {}
        var unique = new LinkedHashMap<Enrollment,Map<String,Object>>();
        for (var student : students) {
            unique.putIfAbsent(new Enrollment(student.get("classId"), student.get("id")), student);
        }
        return new ArrayList<>(unique.values());
    }

    private boolean matchesFilters(Map<String, Object> item, String keyword, String major) {
        String normalizedKeyword = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        if (!normalizedKeyword.isBlank()) {
            String haystack = String.join(" ",
                    String.valueOf(item.getOrDefault("name", "")),
                    String.valueOf(item.getOrDefault("studentNo", "")),
                    String.valueOf(item.getOrDefault("email", "")),
                    String.valueOf(item.getOrDefault("school", "")),
                    String.valueOf(item.getOrDefault("college", "")),
                    String.valueOf(item.getOrDefault("className", ""))
            ).toLowerCase(Locale.ROOT);
            if (!haystack.contains(normalizedKeyword)) {
                return false;
            }
        }

        String normalizedMajor = major == null ? "" : major.trim();
        return normalizedMajor.isBlank() || normalizedMajor.equals(item.get("major"));
    }

    private Optional<ClassStudent> teacherStudentRelation(Long teacherId, Long studentId) {
        List<TeachingClass> classes = teachingClassRepository.findByTeacherIdAndDeletedFalse(teacherId).stream().filter(this::inScope).toList();
        for (TeachingClass teachingClass : classes) {
            Optional<ClassStudent> relation = classStudentRepository.findByClassIdAndStudentIdAndDeletedFalse(teachingClass.getId(), studentId);
            if (relation.isPresent()) {
                return relation;
            }
        }
        return Optional.empty();
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private String firstNonBlank(String... values) {
        if (values == null) return "";
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return "";
    }

    private String stringValue(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private String defaultIfBlank(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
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
        if (safe.contains(",") || safe.contains("\"") || safe.contains("\n") || safe.contains("\r")) {
            return "\"" + safe.replace("\"", "\"\"") + "\"";
        }
        return safe;
    }

    private List<List<String>> parseCsv(String content) {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < content.length(); i++) {
            char ch = content.charAt(i);
            if (ch == '\"' && quoted && i + 1 < content.length() && content.charAt(i + 1) == '\"') {
                cell.append('\"');
                i++;
            } else if (ch == '\"') {
                quoted = !quoted;
            } else if (ch == ',' && !quoted) {
                row.add(cell.toString().trim());
                cell.setLength(0);
            } else if ((ch == '\n' || ch == '\r') && !quoted) {
                if (ch == '\r' && i + 1 < content.length() && content.charAt(i + 1) == '\n') {
                    i++;
                }
                row.add(cell.toString().trim());
                cell.setLength(0);
                rows.add(row);
                row = new ArrayList<>();
            } else {
                cell.append(ch);
            }
        }
        if (cell.length() > 0 || !row.isEmpty()) {
            row.add(cell.toString().trim());
            rows.add(row);
        }
        return rows;
    }

    private Map<String, Integer> headerIndex(List<String> headers) {
        Map<String, Integer> index = new LinkedHashMap<>();
        for (int i = 0; i < headers.size(); i++) {
            index.put(headers.get(i).trim(), i);
        }
        return index;
    }

    private String csvCell(List<String> row, Map<String, Integer> headers, String name) {
        Integer index = headers.get(name);
        if (index == null || index < 0 || index >= row.size()) {
            return "";
        }
        return row.get(index).trim();
    }
    private Long parseUserId(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer user-")) {
            throw new BusinessException(401, "未登录或登录已过期");
        }
        return Long.valueOf(authorization.substring("Bearer user-".length()));
    }

    // A bootstrap password is returned only in the teacher's creation response.
    private static String initialPassword() {
        byte[] bytes = new byte[18];
        new java.security.SecureRandom().nextBytes(bytes);
        return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
