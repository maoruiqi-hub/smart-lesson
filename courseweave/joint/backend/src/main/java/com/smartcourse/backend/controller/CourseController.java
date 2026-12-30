package com.smartcourse.backend.controller;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.service.ClassAccess;
import com.smartcourse.backend.service.PythonCourseService;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/course")
public class CourseController {
    private final PythonCourseService courses;
    private final ClassAccess access;

    public CourseController(PythonCourseService courses, ClassAccess access) {
        this.courses = courses;
        this.access = access;
    }

    @GetMapping
    public ApiResponse<Map<String,Object>> get() {
        return ApiResponse.success(courses.describe(access.isTeacher() ? access.teacherId() : null));
    }

    @PutMapping
    public ApiResponse<Map<String,Object>> update(@RequestBody PythonCourseService.Details form) {
        return ApiResponse.success(courses.update(form, access.teacherId()));
    }

    @PutMapping("/chapters")
    public ApiResponse<Map<String,Object>> chapters(@RequestBody PythonCourseService.Catalog form) {
        return ApiResponse.success(courses.replace(form, access.teacherId()));
    }
}
