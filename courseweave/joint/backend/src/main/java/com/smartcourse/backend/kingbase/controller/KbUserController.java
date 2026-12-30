package com.smartcourse.backend.kingbase.controller;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.kingbase.entity.KbStudentProfile;
import com.smartcourse.backend.kingbase.entity.KbTeacherProfile;
import com.smartcourse.backend.kingbase.entity.KbUser;
import com.smartcourse.backend.kingbase.repository.KbStudentProfileRepository;
import com.smartcourse.backend.kingbase.repository.KbTeacherProfileRepository;
import com.smartcourse.backend.kingbase.repository.KbUserRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "金仓-用户管理")
@org.springframework.context.annotation.Profile("kingbase & !test")
@RestController
@RequestMapping("/api/kb")
public class KbUserController {
    // Do not let optional profile tickets authenticate a primary account with the same numeric ID.
    private final com.smartcourse.backend.service.SessionTokens sessions =
            new com.smartcourse.backend.service.SessionTokens();


    private final KbUserRepository userRepository;
    private final KbStudentProfileRepository studentProfileRepository;
    private final KbTeacherProfileRepository teacherProfileRepository;
    private final PasswordEncoder passwordEncoder;

    public KbUserController(
            KbUserRepository userRepository,
            KbStudentProfileRepository studentProfileRepository,
            KbTeacherProfileRepository teacherProfileRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.userRepository = userRepository;
        this.studentProfileRepository = studentProfileRepository;
        this.teacherProfileRepository = teacherProfileRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Operation(summary = "用户注册")
    @PostMapping("/register")
    public ApiResponse<Map<String, Object>> register(@RequestBody RegisterRequest request) {
        if (request.username == null || request.username.isBlank()) {
            throw new BusinessException(400, "用户名不能为空");
        }
        if (request.password == null || request.password.isBlank()) {
            throw new BusinessException(400, "密码不能为空");
        }
        if (request.realName == null || request.realName.isBlank()) {
            throw new BusinessException(400, "真实姓名不能为空");
        }

        userRepository.findByUsernameAndDeletedFalse(request.username)
                .ifPresent(existing -> {
                    throw new BusinessException(409, "用户名已存在");
                });

        KbUser user = new KbUser();
        user.setUsername(request.username);
        user.setPasswordHash(passwordEncoder.encode(request.password));
        user.setRealName(request.realName);
        user.setUserType(request.userType != null ? request.userType : "STUDENT");
        user.setEmail(request.email != null ? request.email : "");
        user.setAvatarUrl("");
        user.setStatus("ENABLED");
        user.setCreatedAt(LocalDateTime.now());
        user.setUpdatedAt(LocalDateTime.now());
        KbUser saved = userRepository.save(user);

        if ("STUDENT".equals(saved.getUserType())) {
            KbStudentProfile profile = new KbStudentProfile();
            profile.setUserId(saved.getId());
            profile.setSchool(request.school != null ? request.school : "");
            profile.setStudentNo(request.studentNo != null ? request.studentNo : "");
            profile.setDepartment(request.department != null ? request.department : "");
            profile.setGrade(request.grade != null ? request.grade : "");
            profile.setMajor(request.major != null ? request.major : "");
            profile.setCreatedAt(LocalDateTime.now());
            profile.setUpdatedAt(LocalDateTime.now());
            studentProfileRepository.save(profile);
        } else {
            KbTeacherProfile profile = new KbTeacherProfile();
            profile.setUserId(saved.getId());
            profile.setSchool(request.school != null ? request.school : "");
            profile.setTeacherNo(request.teacherNo != null ? request.teacherNo : "");
            profile.setDepartment(request.department != null ? request.department : "");
            profile.setTitle(request.title != null ? request.title : "");
            profile.setCreatedAt(LocalDateTime.now());
            profile.setUpdatedAt(LocalDateTime.now());
            teacherProfileRepository.save(profile);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("token", sessions.issue(saved.getId()));
        result.put("user", publicUser(saved));
        return ApiResponse.success(result);
    }

    @Operation(summary = "用户登录")
    @PostMapping("/login")
    public ApiResponse<Map<String, Object>> login(@RequestBody LoginRequest request) {
        if (request.username == null || request.username.isBlank() ||
                request.password == null || request.password.isBlank()) {
            throw new BusinessException(400, "用户名或密码不能为空");
        }

        KbUser user = userRepository.findByUsernameAndDeletedFalse(request.username)
                .orElseThrow(() -> new BusinessException(401, "用户名或密码错误"));

        if (!"ENABLED".equals(user.getStatus())) {
            throw new BusinessException(403, "用户被禁用");
        }

        if (!passwordEncoder.matches(request.password, user.getPasswordHash())) {
            throw new BusinessException(401, "用户名或密码错误");
        }

        user.setLastLoginAt(LocalDateTime.now());
        userRepository.save(user);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("token", sessions.issue(user.getId()));
        result.put("user", publicUser(user));
        return ApiResponse.success(result);
    }

    @Operation(summary = "获取当前用户信息")
    @GetMapping("/me")
    public ApiResponse<Map<String, Object>> me(
            @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        Long userId = parseUserId(authorization);
        KbUser user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(401, "未登录或登录已过期"));
        return ApiResponse.success(publicUser(user));
    }

    @Operation(summary = "更新用户资料")
    @PutMapping("/users/me")
    public ApiResponse<Map<String, Object>> updateProfile(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody UpdateProfileRequest request
    ) {
        Long userId = parseUserId(authorization);
        KbUser user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(401, "未登录或登录已过期"));

        if (request.realName != null && !request.realName.isBlank()) {
            user.setRealName(request.realName.trim());
        }
        if (request.email != null) {
            user.setEmail(request.email.trim());
        }
        user.setUpdatedAt(LocalDateTime.now());
        userRepository.save(user);

        if ("STUDENT".equals(user.getUserType())) {
            studentProfileRepository.findByUserIdAndDeletedFalse(userId).ifPresent(profile -> {
                if (request.school != null) profile.setSchool(request.school);
                if (request.department != null) profile.setDepartment(request.department);
                if (request.grade != null) profile.setGrade(request.grade);
                if (request.major != null) profile.setMajor(request.major);
                profile.setUpdatedAt(LocalDateTime.now());
                studentProfileRepository.save(profile);
            });
        } else {
            teacherProfileRepository.findByUserIdAndDeletedFalse(userId).ifPresent(profile -> {
                if (request.school != null) profile.setSchool(request.school);
                if (request.department != null) profile.setDepartment(request.department);
                if (request.title != null) profile.setTitle(request.title);
                profile.setUpdatedAt(LocalDateTime.now());
                teacherProfileRepository.save(profile);
            });
        }

        return ApiResponse.success(publicUser(user));
    }

    private Map<String, Object> publicUser(KbUser user) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", user.getId());
        result.put("username", user.getUsername());
        result.put("realName", user.getRealName());
        result.put("userType", user.getUserType());
        result.put("email", user.getEmail() != null ? user.getEmail() : "");
        result.put("avatarUrl", user.getAvatarUrl() != null ? user.getAvatarUrl() : "");
        result.put("profile", getProfile(user));
        return result;
    }

    private Map<String, Object> getProfile(KbUser user) {
        Map<String, Object> profile = new LinkedHashMap<>();
        if ("STUDENT".equals(user.getUserType())) {
            studentProfileRepository.findByUserIdAndDeletedFalse(user.getId())
                    .ifPresent(sp -> {
                        profile.put("school", sp.getSchool() != null ? sp.getSchool() : "");
                        profile.put("studentNo", sp.getStudentNo() != null ? sp.getStudentNo() : "");
                        profile.put("department", sp.getDepartment() != null ? sp.getDepartment() : "");
                        profile.put("grade", sp.getGrade() != null ? sp.getGrade() : "");
                        profile.put("major", sp.getMajor() != null ? sp.getMajor() : "");
                    });
        } else {
            teacherProfileRepository.findByUserIdAndDeletedFalse(user.getId())
                    .ifPresent(tp -> {
                        profile.put("school", tp.getSchool() != null ? tp.getSchool() : "");
                        profile.put("teacherNo", tp.getTeacherNo() != null ? tp.getTeacherNo() : "");
                        profile.put("department", tp.getDepartment() != null ? tp.getDepartment() : "");
                        profile.put("title", tp.getTitle() != null ? tp.getTitle() : "");
                    });
        }
        return profile;
    }

    private Long parseUserId(String authorization) {
        Long id = authorization != null && authorization.startsWith("Bearer ")
                ? sessions.resolve(authorization.substring(7)) : null;
        if (id == null) throw new BusinessException(401, "未登录或登录已过期");
        return id;
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(@RequestHeader("Authorization") String authorization) {
        parseUserId(authorization);
        sessions.revoke(authorization.substring(7));
        return ApiResponse.success();
    }

    public static class RegisterRequest {
        public String username;
        public String password;
        public String realName;
        public String userType;
        public String email;
        public String school;
        public String studentNo;
        public String teacherNo;
        public String department;
        public String grade;
        public String major;
        public String title;
    }

    public static class LoginRequest {
        public String username;
        public String password;
    }

    public static class UpdateProfileRequest {
        public String realName;
        public String email;
        public String school;
        public String department;
        public String grade;
        public String major;
        public String title;
    }
}
