package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.ClassStudent;
import com.smartcourse.backend.entity.TeachingClass;
import com.smartcourse.backend.repository.ClassStudentRepository;
import com.smartcourse.backend.repository.TeachingClassRepository;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
public class ClassAccess {
    private final TeachingClassRepository classes;
    private final ClassStudentRepository members;
    private final PythonCourseService course;

    public ClassAccess(TeachingClassRepository classes, ClassStudentRepository members, PythonCourseService course) {
        this.classes = classes;
        this.members = members;
        this.course = course;
    }

    private Authentication identity() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || !(auth.getPrincipal() instanceof Long)) {
            throw new BusinessException(401, "请重新登录");
        }
        return auth;
    }

    public Long userId() {
        return (Long) identity().getPrincipal();
    }

    public boolean isTeacher() {
        return identity().getAuthorities().stream().anyMatch(a -> "ROLE_TEACHER".equals(a.getAuthority()));
    }

    public Long teacherId() {
        if (!isTeacher()) throw denied();
        return userId();
    }

    public Long studentId() {
        if (identity().getAuthorities().stream().noneMatch(a -> "ROLE_STUDENT".equals(a.getAuthority()))) throw denied();
        return userId();
    }

    public Long self(Long submittedId) {
        Long id = studentId();
        if (submittedId != null && !id.equals(submittedId)) throw denied();
        return id;
    }

    private boolean supported(TeachingClass tc) {
        return !"IMPORTED".equals(tc.getClassType()) && course.active(tc);
    }

    private TeachingClass requireClass(Long classId) {
        if (classId == null) throw new BusinessException(400, "请选择教学班");
        return classes.findById(classId).filter(this::supported).orElseThrow(ClassAccess::denied);
    }

    public TeachingClass manage(Long classId) {
        TeachingClass tc = requireClass(classId);
        if (!teacherId().equals(tc.getTeacherId())) throw denied();
        return tc;
    }

    public TeachingClass read(Long classId) {
        if (isTeacher()) return manage(classId);
        TeachingClass tc = requireClass(classId);
        if (!"OPEN".equals(tc.getStatus())) throw denied();
        studentIn(classId, studentId());
        return tc;
    }

    public void studentIn(Long classId, Long studentId) {
        if (classId == null || studentId == null ||
                members.findByClassIdAndStudentIdAndDeletedFalse(classId, studentId)
                        .filter(this::enrolled).isEmpty()) throw denied();
    }

    private boolean enrolled(ClassStudent member) {
        return !Boolean.TRUE.equals(member.getDeleted()) && "ACTIVE".equals(member.getStatus());
    }

    public Set<Long> classIds() {
        boolean teacher = isTeacher();
        List<TeachingClass> candidates = teacher
                ? classes.findByTeacherIdAndDeletedFalse(teacherId())
                : classes.findAllById(members.findByStudentIdAndDeletedFalse(studentId()).stream()
                        .filter(this::enrolled).map(ClassStudent::getClassId).toList());
        return candidates.stream().filter(this::supported)
                .filter(tc -> teacher || "OPEN".equals(tc.getStatus()))
                .map(TeachingClass::getId).collect(Collectors.toSet());
    }

    public void chapter(Long chapterId) {
        if (chapterId != null && !course.chapterExists(chapterId)) {
            throw new BusinessException(400, "章节不存在或不属于当前课程");
        }
    }

    public static BusinessException denied() {
        return new BusinessException(403, "无权访问该数据");
    }
}
