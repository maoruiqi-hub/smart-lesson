package com.smartcourse.backend.service;

import com.smartcourse.backend.entity.FoundationStudent;
import com.smartcourse.backend.entity.StudentProfile;
import com.smartcourse.backend.entity.User;
import com.smartcourse.backend.repository.StudentProfileRepository;
import com.smartcourse.backend.repository.UserRepository;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class FoundationUserService {

    private final UserRepository userRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final PasswordEncoder passwordEncoder;

    public FoundationUserService(
            UserRepository userRepository,
            StudentProfileRepository studentProfileRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.userRepository = userRepository;
        this.studentProfileRepository = studentProfileRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public User ensureStudentUser(FoundationStudent foundationStudent) {
        User user = userRepository.findByUsernameAndDeletedFalse(foundationStudent.getStudentNo())
                .orElseGet(() -> createInvitedStudent(foundationStudent));
        ensureStudentProfile(user, foundationStudent);
        return user;
    }

    public void ensureStudentProfile(User user, FoundationStudent foundationStudent) {
        StudentProfile profile = studentProfileRepository.findByUserIdAndDeletedFalse(user.getId())
                .orElseGet(() -> {
                    StudentProfile created = new StudentProfile();
                    created.setUserId(user.getId());
                    return created;
                });
        profile.setSchool(defaultIfBlank(foundationStudent.getSchool(), "文栖大学"));
        profile.setStudentNo(foundationStudent.getStudentNo());
        profile.setDepartment(nullToEmpty(foundationStudent.getCollege()));
        profile.setMajor(nullToEmpty(foundationStudent.getMajor()));
        profile.setGrade(nullToEmpty(foundationStudent.getGrade()));
        studentProfileRepository.save(profile);
    }

    private User createInvitedStudent(FoundationStudent foundationStudent) {
        User user = new User();
        user.setUsername(foundationStudent.getStudentNo());
        user.setRealName(defaultIfBlank(foundationStudent.getRealName(), foundationStudent.getStudentNo()));
        user.setUserType("STUDENT");
        user.setEmail(nullToEmpty(foundationStudent.getEmail()));
        user.setAvatarUrl("");
        user.setStatus("INVITED");
        user.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));
        return userRepository.save(user);
    }

    private String defaultIfBlank(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value.trim();
    }
}