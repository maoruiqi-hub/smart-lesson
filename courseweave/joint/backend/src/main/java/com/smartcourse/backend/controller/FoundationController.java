package com.smartcourse.backend.controller;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.entity.FoundationClass;
import com.smartcourse.backend.entity.FoundationStudent;
import com.smartcourse.backend.service.FoundationDataService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/foundation")
public class FoundationController {

    private final FoundationDataService foundationDataService;

    public FoundationController(FoundationDataService foundationDataService) {
        this.foundationDataService = foundationDataService;
    }

    @GetMapping("/students")
    public ApiResponse<List<Map<String, Object>>> listStudents(
            @RequestParam(defaultValue = "") String keyword,
            @RequestParam(defaultValue = "") String college,
            @RequestParam(defaultValue = "") String major,
            @RequestParam(defaultValue = "") String className
    ) {
        return ApiResponse.success(foundationDataService.activeStudents().stream()
                .filter(student -> matchesStudent(student, keyword, college, major, className))
                .map(foundationDataService::studentSummary)
                .toList());
    }

    @GetMapping("/classes")
    public ApiResponse<List<Map<String, Object>>> listClasses(
            @RequestParam(defaultValue = "") String keyword
    ) {
        String normalizedKeyword = normalize(keyword);
        return ApiResponse.success(foundationDataService.activeClasses().stream()
                .filter(item -> normalizedKeyword.isBlank() || haystack(item).contains(normalizedKeyword))
                .map(foundationDataService::classSummary)
                .toList());
    }

    @GetMapping("/classes/{classId}/students")
    public ApiResponse<List<Map<String, Object>>> listClassStudents(@PathVariable Long classId) {
        return ApiResponse.success(foundationDataService.studentsInFoundationClass(classId).stream()
                .map(foundationDataService::studentSummary)
                .toList());
    }

    @GetMapping("/options")
    public ApiResponse<Map<String, Object>> options() {
        foundationDataService.ensureSeedData();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("schools", foundationDataService.activeStudents().stream().map(FoundationStudent::getSchool).filter(this::notBlank).distinct().toList());
        result.put("colleges", foundationDataService.activeStudents().stream().map(FoundationStudent::getCollege).filter(this::notBlank).distinct().toList());
        result.put("majors", foundationDataService.activeStudents().stream().map(FoundationStudent::getMajor).filter(this::notBlank).distinct().toList());
        result.put("classNames", foundationDataService.activeClasses().stream().map(FoundationClass::getClassName).filter(this::notBlank).distinct().toList());
        result.put("teacherDepartments", foundationDataService.activeTeachers().stream().map(item -> item.getDepartment()).filter(this::notBlank).distinct().toList());
        return ApiResponse.success(result);
    }

    private boolean matchesStudent(FoundationStudent student, String keyword, String college, String major, String className) {
        if (!isBlank(college) && !college.trim().equals(student.getCollege())) return false;
        if (!isBlank(major) && !major.trim().equals(student.getMajor())) return false;
        if (!isBlank(className) && !className.trim().equals(student.getAdminClassName())) return false;
        String normalizedKeyword = normalize(keyword);
        return normalizedKeyword.isBlank() || String.join(" ",
                safe(student.getRealName()), safe(student.getStudentNo()), safe(student.getEmail()),
                safe(student.getSchool()), safe(student.getCollege()), safe(student.getMajor()), safe(student.getAdminClassName())
        ).toLowerCase(Locale.ROOT).contains(normalizedKeyword);
    }

    private String haystack(FoundationClass item) {
        return String.join(" ", safe(item.getSchool()), safe(item.getClassName()), safe(item.getCollege()), safe(item.getMajor()), safe(item.getGrade()))
                .toLowerCase(Locale.ROOT);
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private boolean notBlank(String value) {
        return !isBlank(value);
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }
}