package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.FoundationClass;
import com.smartcourse.backend.entity.FoundationStudent;
import com.smartcourse.backend.entity.FoundationTeacher;
import com.smartcourse.backend.entity.StudentProfile;
import com.smartcourse.backend.entity.TeacherProfile;
import com.smartcourse.backend.entity.User;
import com.smartcourse.backend.repository.FoundationClassRepository;
import com.smartcourse.backend.repository.FoundationStudentRepository;
import com.smartcourse.backend.repository.FoundationTeacherRepository;
import com.smartcourse.backend.repository.StudentProfileRepository;
import com.smartcourse.backend.repository.TeacherProfileRepository;
import com.smartcourse.backend.repository.UserRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class FoundationDataService {

    private final FoundationStudentRepository foundationStudentRepository;
    private final FoundationTeacherRepository foundationTeacherRepository;
    private final FoundationClassRepository foundationClassRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final TeacherProfileRepository teacherProfileRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public FoundationDataService(
            FoundationStudentRepository foundationStudentRepository,
            FoundationTeacherRepository foundationTeacherRepository,
            FoundationClassRepository foundationClassRepository,
            StudentProfileRepository studentProfileRepository,
            TeacherProfileRepository teacherProfileRepository,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.foundationStudentRepository = foundationStudentRepository;
        this.foundationTeacherRepository = foundationTeacherRepository;
        this.foundationClassRepository = foundationClassRepository;
        this.studentProfileRepository = studentProfileRepository;
        this.teacherProfileRepository = teacherProfileRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public void ensureSeedData() {
        seedStudentsFromExistingProfiles();
        seedTeachersFromExistingProfiles();
        seedDefaultClasses();
    }

    public List<FoundationStudent> activeStudents() {
        return foundationStudentRepository.findByDeletedFalse().stream()
                .filter(item -> "ACTIVE".equals(nullToDefault(item.getStatus(), "ACTIVE")))
                .toList();
    }

    public List<FoundationClass> activeClasses() {
        return foundationClassRepository.findByDeletedFalse().stream()
                .filter(item -> "ACTIVE".equals(nullToDefault(item.getStatus(), "ACTIVE")))
                .toList();
    }

    public Optional<FoundationStudent> findActiveStudentByNo(String studentNo) {
        if (isBlank(studentNo)) return Optional.empty();
        return foundationStudentRepository.findByStudentNoAndDeletedFalse(studentNo.trim())
                .filter(item -> "ACTIVE".equals(nullToDefault(item.getStatus(), "ACTIVE")));
    }

    public List<FoundationTeacher> activeTeachers() {
        return foundationTeacherRepository.findByDeletedFalse().stream()
                .filter(item -> "ACTIVE".equals(nullToDefault(item.getStatus(), "ACTIVE")))
                .toList();
    }

    public User resolveOrCreateStudentUser(Long foundationStudentId) {
        FoundationStudent foundation = foundationStudentRepository.findById(foundationStudentId)
                .filter(item -> !Boolean.TRUE.equals(item.getDeleted()))
                .orElseThrow(() -> new BusinessException(404, "基础学生不存在"));
        if (!"ACTIVE".equals(nullToDefault(foundation.getStatus(), "ACTIVE"))) {
            throw new BusinessException(400, "基础学生已停用，不能加入教学班");
        }
        User user = resolveExistingStudentUser(foundation);
        if (user == null) {
            user = createStudentUserFromFoundation(foundation);
        }
        bindStudentFoundation(foundation, user);
        return user;
    }

    public User resolveExistingStudentUser(FoundationStudent foundation) {
        if (foundation.getBoundUserId() != null) {
            User user = userRepository.findByIdAndDeletedFalse(foundation.getBoundUserId()).orElse(null);
            if (user != null && "STUDENT".equals(user.getUserType())) return user;
        }
        return userRepository.findByUsernameAndDeletedFalse(foundation.getStudentNo())
                .filter(user -> "STUDENT".equals(user.getUserType()))
                .orElse(null);
    }

    public void bindStudentFoundation(FoundationStudent foundation, User user) {
        foundation.setBoundUserId(user.getId());
        foundationStudentRepository.save(foundation);
        StudentProfile profile = studentProfileRepository.findByUserIdAndDeletedFalse(user.getId())
                .orElseGet(() -> {
                    StudentProfile created = new StudentProfile();
                    created.setUserId(user.getId());
                    created.setStudentNo(foundation.getStudentNo());
                    return created;
                });
        profile.setSchool(defaultIfBlank(foundation.getSchool(), profile.getSchool()));
        profile.setStudentNo(defaultIfBlank(foundation.getStudentNo(), profile.getStudentNo()));
        profile.setDepartment(defaultIfBlank(foundation.getCollege(), profile.getDepartment()));
        profile.setMajor(defaultIfBlank(foundation.getMajor(), profile.getMajor()));
        profile.setGrade(defaultIfBlank(foundation.getGrade(), profile.getGrade()));
        studentProfileRepository.save(profile);
        if (isBlank(user.getRealName()) || Objects.equals(user.getRealName(), user.getUsername())) {
            user.setRealName(foundation.getRealName());
        }
        if (isBlank(user.getEmail()) && !isBlank(foundation.getEmail())) {
            user.setEmail(foundation.getEmail());
        }
        userRepository.save(user);
    }

    public void bindRegisteredStudent(User user, String studentNo) {
        if (isBlank(studentNo)) return;
        foundationStudentRepository.findByStudentNoAndDeletedFalse(studentNo.trim())
                .ifPresent(foundation -> bindStudentFoundation(foundation, user));
    }

    public void bindRegisteredTeacher(User user, String teacherNo) {
        if (isBlank(teacherNo)) return;
        foundationTeacherRepository.findByTeacherNoAndDeletedFalse(teacherNo.trim())
                .ifPresent(foundation -> {
                    foundation.setBoundUserId(user.getId());
                    foundationTeacherRepository.save(foundation);
                    TeacherProfile profile = teacherProfileRepository.findByUserIdAndDeletedFalse(user.getId())
                            .orElseGet(() -> {
                                TeacherProfile created = new TeacherProfile();
                                created.setUserId(user.getId());
                                created.setTeacherNo(foundation.getTeacherNo());
                                return created;
                            });
                    profile.setSchool(defaultIfBlank(foundation.getSchool(), profile.getSchool()));
                    profile.setTeacherNo(defaultIfBlank(foundation.getTeacherNo(), profile.getTeacherNo()));
                    profile.setDepartment(defaultIfBlank(foundation.getDepartment(), profile.getDepartment()));
                    profile.setTitle(defaultIfBlank(foundation.getTitle(), profile.getTitle()));
                    teacherProfileRepository.save(profile);
                    if (isBlank(user.getRealName()) || Objects.equals(user.getRealName(), user.getUsername())) {
                        user.setRealName(foundation.getRealName());
                    }
                    if (isBlank(user.getEmail()) && !isBlank(foundation.getEmail())) {
                        user.setEmail(foundation.getEmail());
                    }
                    userRepository.save(user);
                });
    }

    public Map<String, Object> studentSummary(FoundationStudent foundation) {
        Map<String, Object> item = new LinkedHashMap<>();
        User bound = resolveExistingStudentUser(foundation);
        item.put("id", foundation.getId());
        item.put("foundationStudentId", foundation.getId());
        item.put("userId", bound == null ? null : bound.getId());
        item.put("name", foundation.getRealName());
        item.put("studentNo", foundation.getStudentNo());
        item.put("email", bound == null ? "" : nullToEmpty(bound.getEmail()));
        item.put("school", nullToEmpty(foundation.getSchool()));
        item.put("college", nullToEmpty(foundation.getCollege()));
        item.put("major", nullToEmpty(foundation.getMajor()));
        item.put("grade", nullToEmpty(foundation.getGrade()));
        item.put("className", nullToEmpty(foundation.getAdminClassName()));
        item.put("bound", bound != null);
        return item;
    }

    public Map<String, Object> classSummary(FoundationClass foundationClass) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", foundationClass.getId());
        item.put("foundationClassId", foundationClass.getId());
        item.put("className", foundationClass.getClassName());
        item.put("school", nullToEmpty(foundationClass.getSchool()));
        item.put("college", nullToEmpty(foundationClass.getCollege()));
        item.put("major", nullToEmpty(foundationClass.getMajor()));
        item.put("grade", nullToEmpty(foundationClass.getGrade()));
        item.put("studentCount", enrolledStudents(foundationClass).size());
        item.put("classType", "FOUNDATION");
        item.put("status", foundationClass.getStatus());
        return item;
    }

    public FoundationClass findFoundationClass(Long foundationClassId) {
        return foundationClassRepository.findById(foundationClassId)
                .filter(item -> !Boolean.TRUE.equals(item.getDeleted()))
                .orElseThrow(() -> new BusinessException(404, "基础班级不存在"));
    }

    public List<FoundationStudent> studentsInFoundationClass(Long foundationClassId) {
        FoundationClass foundationClass = findFoundationClass(foundationClassId);
        if (!"ACTIVE".equals(foundationClass.getStatus())) throw new BusinessException(409, "行政班已停用");
        return enrolledStudents(foundationClass);
    }

    // Legacy foundation records have a unique administrative class name and no class FK.
    private List<FoundationStudent> enrolledStudents(FoundationClass group) {
        return foundationStudentRepository.findByAdminClassNameAndDeletedFalse(group.getClassName()).stream()
                .filter(student -> "ACTIVE".equals(student.getStatus()))
                .filter(student -> java.util.Objects.equals(group.getSchool(), student.getSchool()))
                .filter(student -> isBlank(group.getGrade()) || isBlank(student.getGrade())
                        || group.getGrade().equals(student.getGrade()))
                .toList();
    }

    private User createStudentUserFromFoundation(FoundationStudent foundation) {
        User user = new User();
        user.setUsername(foundation.getStudentNo());
        user.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));
        user.setRealName(defaultIfBlank(foundation.getRealName(), foundation.getStudentNo()));
        user.setUserType("STUDENT");
        user.setEmail("");
        user.setAvatarUrl("");
        user.setStatus("INVITED");
        return userRepository.save(user);
    }

    private void seedStudentsFromExistingProfiles() {
        if (!foundationStudentRepository.findByDeletedFalse().isEmpty()) return;
        for (StudentProfile profile : studentProfileRepository.findAll()) {
            if (Boolean.TRUE.equals(profile.getDeleted()) || isBlank(profile.getStudentNo())) continue;
            User user = userRepository.findByIdAndDeletedFalse(profile.getUserId()).orElse(null);
            FoundationStudent foundation = new FoundationStudent();
            foundation.setSchool(defaultIfBlank(profile.getSchool(), "东北大学"));
            foundation.setStudentNo(profile.getStudentNo());
            foundation.setRealName(user == null ? profile.getStudentNo() : defaultIfBlank(user.getRealName(), user.getUsername()));
            foundation.setEmail("");
            foundation.setCollege(nullToEmpty(profile.getDepartment()));
            foundation.setMajor(nullToEmpty(profile.getMajor()));
            foundation.setGrade(nullToEmpty(profile.getGrade()));
            foundation.setAdminClassName(defaultAdminClass(profile));
            foundation.setBoundUserId(user == null ? null : user.getId());
            foundation.setStatus("ACTIVE");
            foundationStudentRepository.save(foundation);
        }
    }

    private void seedTeachersFromExistingProfiles() {
        if (!foundationTeacherRepository.findByDeletedFalse().isEmpty()) return;
        for (TeacherProfile profile : teacherProfileRepository.findAll()) {
            if (Boolean.TRUE.equals(profile.getDeleted()) || isBlank(profile.getTeacherNo())) continue;
            User user = userRepository.findByIdAndDeletedFalse(profile.getUserId()).orElse(null);
            FoundationTeacher foundation = new FoundationTeacher();
            foundation.setSchool(defaultIfBlank(profile.getSchool(), "东北大学"));
            foundation.setTeacherNo(profile.getTeacherNo());
            foundation.setRealName(user == null ? profile.getTeacherNo() : defaultIfBlank(user.getRealName(), user.getUsername()));
            foundation.setEmail("");
            foundation.setDepartment(nullToEmpty(profile.getDepartment()));
            foundation.setTitle(nullToEmpty(profile.getTitle()));
            foundation.setBoundUserId(user == null ? null : user.getId());
            foundation.setStatus("ACTIVE");
            foundationTeacherRepository.save(foundation);
        }
    }

    private void seedDefaultClasses() {
        List<FoundationClass> existing = foundationClassRepository.findByDeletedFalse();
        for (FoundationStudent student : foundationStudentRepository.findByDeletedFalse()) {
            String className = defaultIfBlank(student.getAdminClassName(), defaultAdminClass(student.getCollege(), student.getMajor(), student.getGrade()));
            if (isBlank(className)) continue;
            student.setAdminClassName(className);
            foundationStudentRepository.save(student);
            if (foundationClassRepository.findByClassNameAndDeletedFalse(className).isPresent()) continue;
            FoundationClass foundationClass = new FoundationClass();
            foundationClass.setSchool(defaultIfBlank(student.getSchool(), "东北大学"));
            foundationClass.setClassName(className);
            foundationClass.setCollege(nullToEmpty(student.getCollege()));
            foundationClass.setMajor(nullToEmpty(student.getMajor()));
            foundationClass.setGrade(nullToEmpty(student.getGrade()));
            foundationClass.setStatus("ACTIVE");
            foundationClassRepository.save(foundationClass);
        }
        if (!existing.isEmpty() || !foundationClassRepository.findByDeletedFalse().isEmpty()) return;
        createDefaultFoundationClass("软件2401", "软件学院", "软件工程", "2024");
        createDefaultFoundationClass("计科2401", "计算机科学与工程学院", "计算机科学与技术", "2024");
        createDefaultFoundationClass("智能2401", "人工智能学院", "人工智能", "2024");
    }

    private void createDefaultFoundationClass(String className, String college, String major, String grade) {
        if (foundationClassRepository.findByClassNameAndDeletedFalse(className).isPresent()) return;
        FoundationClass foundationClass = new FoundationClass();
        foundationClass.setSchool("东北大学");
        foundationClass.setClassName(className);
        foundationClass.setCollege(college);
        foundationClass.setMajor(major);
        foundationClass.setGrade(grade);
        foundationClass.setStatus("ACTIVE");
        foundationClassRepository.save(foundationClass);
    }

    private String defaultAdminClass(StudentProfile profile) {
        return defaultAdminClass(profile.getDepartment(), profile.getMajor(), profile.getGrade());
    }

    private String defaultAdminClass(String college, String major, String grade) {
        if (!isBlank(grade) && !isBlank(major)) return grade + major + "1班";
        if (!isBlank(major)) return major + "1班";
        if (!isBlank(college)) return college + "学生库";
        return "未分配行政班";
    }

    private String defaultIfBlank(String value, String fallback) {
        return isBlank(value) ? nullToEmpty(fallback) : value;
    }

    private String nullToDefault(String value, String fallback) {
        return value == null ? fallback : value;
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}