package com.smartcourse.backend.controller;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.dto.ApiRequests.ChangePasswordRequest;
import com.smartcourse.backend.dto.ApiRequests.LoginRequest;
import com.smartcourse.backend.dto.ApiRequests.RegisterRequest;
import com.smartcourse.backend.dto.ApiRequests.ResetPasswordRequest;
import com.smartcourse.backend.dto.ApiRequests.SendVerificationCodeRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateProfileRequest;
import com.smartcourse.backend.entity.StudentProfile;
import com.smartcourse.backend.entity.TeacherProfile;
import com.smartcourse.backend.entity.User;
import com.smartcourse.backend.repository.StudentProfileRepository;
import com.smartcourse.backend.repository.TeacherProfileRepository;
import com.smartcourse.backend.repository.UserRepository;
import com.smartcourse.backend.service.FoundationDataService;
import com.smartcourse.backend.service.VerificationCodeService;
import com.smartcourse.backend.service.SessionTokens;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseCookie;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserRepository userRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final TeacherProfileRepository teacherProfileRepository;
    private final FoundationDataService foundationDataService;
    private final PasswordEncoder passwordEncoder;
    private final VerificationCodeService verificationCodeService;

    private final SessionTokens tokens;

    private String loginTicket(User user) {
        String token = tokens.issue(user.getId());
        mediaCookie(token);
        return token;
    }

    private void mediaCookie(String ticket) {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs
                && attrs.getResponse() != null) {
            attrs.getResponse().addHeader("Set-Cookie", ResponseCookie.from("SC_MEDIA", ticket)
                    .path("/").httpOnly(true).secure(attrs.getRequest().isSecure()).sameSite("Lax")
                    .maxAge(ticket.isEmpty() ? 0 : -1).build().toString());
        }
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(HttpServletRequest request) {
        tokens.revoke((String) request.getAttribute(SessionTokens.class.getName()));
        mediaCookie("");
        return ApiResponse.success();
    }

    public AuthController(
            UserRepository userRepository,
            StudentProfileRepository studentProfileRepository,
            TeacherProfileRepository teacherProfileRepository,
            FoundationDataService foundationDataService,
            PasswordEncoder passwordEncoder,
            VerificationCodeService verificationCodeService,
            SessionTokens tokens
    ) {
        this.tokens = tokens;
        this.userRepository = userRepository;
        this.studentProfileRepository = studentProfileRepository;
        this.teacherProfileRepository = teacherProfileRepository;
        this.foundationDataService = foundationDataService;
        this.passwordEncoder = passwordEncoder;
        this.verificationCodeService = verificationCodeService;
    }

    @PostMapping("/verification-code")
    public ApiResponse<Void> sendVerificationCode(@RequestBody SendVerificationCodeRequest request) {
        if (request == null) {
            throw new BusinessException(400, "邮箱和验证码用途不能为空");
        }
        verificationCodeService.sendCode(request.email(), request.purpose());
        return ApiResponse.success();
    }

    @Transactional
    @PostMapping("/register")
    public ApiResponse<Map<String, Object>> register(@RequestBody RegisterRequest request) {
        validateRegisterRequest(request);
        String username = registerUsername(request).trim();
        User saved;
        java.util.Optional<User> existingUser = userRepository.findByUsernameAndDeletedFalse(username);
        Long profileOwner = "TEACHER".equals(request.userType())
                ? teacherProfileRepository.findByTeacherNoAndDeletedFalse(username).map(TeacherProfile::getUserId).orElse(null)
                : studentProfileRepository.findByStudentNoAndDeletedFalse(username).map(StudentProfile::getUserId).orElse(null);
        if (profileOwner != null && !profileOwner.equals(existingUser.map(User::getId).orElse(null))) {
            throw new BusinessException(409, "该学号或工号已绑定其他账号");
        }
        if (existingUser.isPresent()) {
            User existing = existingUser.get();
            if (!"INVITED".equals(existing.getStatus()) || !request.userType().equals(existing.getUserType())) {
                throw new BusinessException(409, "账号已注册");
            }
            verificationCodeService.verifyAndConsume(request.email(), "REGISTER", request.code());
            saved = activateUser(existing, request);
        } else {
            User user = new User();
            user.setUsername(username);
            user.setAvatarUrl("");
            verificationCodeService.verifyAndConsume(request.email(), "REGISTER", request.code());
            saved = activateUser(user, request);
        }

        bindFoundationProfile(saved, request);
        return ApiResponse.success(Map.of(
                "token", loginTicket(saved),
                "user", publicUser(saved)
        ));
    }

    @PostMapping("/login")
    public ApiResponse<Map<String, Object>> login(@RequestBody LoginRequest request) {
        String username = request.username();
        String password = request.password();
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            throw new BusinessException(400, "账号或密码为空");
        }

        User user = userRepository.findByUsernameAndDeletedFalse(username)
                .orElseThrow(() -> new BusinessException(401, "账号或密码错误"));
        if (!"ENABLED".equals(user.getStatus())) {
            throw new BusinessException(403, "用户被禁用");
        }
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new BusinessException(401, "账号或密码错误");
        }

        user.setLastLoginAt(LocalDateTime.now());
        userRepository.save(user);

        return ApiResponse.success(Map.of(
                "token", loginTicket(user),
                "user", publicUser(user)
        ));
    }

    @GetMapping("/me")
    public ApiResponse<Map<String, Object>> me(@RequestHeader(value = "Authorization", required = false) String authorization) {
        Long userId = parseUserId(authorization);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(401, "未登录或登录已过期"));
        return ApiResponse.success(publicUser(user));
    }

    @PutMapping("/users/me/password")
    public ApiResponse<Void> changePassword(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody ChangePasswordRequest request
    ) {
        Long userId = parseUserId(authorization);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(401, "未登录或登录已过期"));

        if (isBlank(request.oldPassword()) || isBlank(request.newPassword())) {
            throw new BusinessException(400, "旧密码和新密码不能为空");
        }
        if (!passwordEncoder.matches(request.oldPassword(), user.getPasswordHash())) {
            throw new BusinessException(400, "旧密码错误");
        }
        if (request.oldPassword().equals(request.newPassword())) {
            throw new BusinessException(400, "新密码不能与旧密码相同");
        }
        if (!request.newPassword().equals(request.confirmPassword())) {
            throw new BusinessException(400, "两次输入的新密码不一致");
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        tokens.revokeAll(user.getId());
        return ApiResponse.success();
    }

    @PostMapping("/reset-password")
    public ApiResponse<Void> resetPassword(@RequestBody ResetPasswordRequest request) {
        if (isBlank(request.email()) || isBlank(request.code()) || isBlank(request.password()) || isBlank(request.confirmPassword())) {
            throw new BusinessException(400, "邮箱、验证码和新密码不能为空");
        }
        if (!request.password().equals(request.confirmPassword())) {
            throw new BusinessException(400, "两次输入的新密码不一致");
        }

        List<User> users = userRepository.findByEmailIgnoreCaseAndDeletedFalse(request.email().trim());
        if (users.isEmpty()) {
            throw new BusinessException(404, "邮箱未注册");
        }
        if (users.size() > 1) {
            throw new BusinessException(409, "该邮箱绑定多个账号，请联系管理员重置密码");
        }

        User user = users.get(0);
        if (!"ENABLED".equals(user.getStatus())) {
            throw new BusinessException(403, "用户被禁用");
        }

        verificationCodeService.verifyAndConsume(request.email(), "RESET_PASSWORD", request.code());

        user.setPasswordHash(passwordEncoder.encode(request.password()));
        userRepository.save(user);
        tokens.revokeAll(user.getId());
        return ApiResponse.success();
    }

    @PutMapping("/users/me")
    public ApiResponse<Map<String, Object>> updateProfile(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody UpdateProfileRequest request
    ) {
        Long userId = parseUserId(authorization);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(401, "未登录或登录已过期"));

        if (request.realName() != null && !request.realName().isBlank()) {
            user.setRealName(request.realName().trim());
        }
        if (!isBlank(request.email())) {
            String nextEmail = request.email().trim();
            String currentEmail = user.getEmail() == null ? "" : user.getEmail();
            if (!nextEmail.equalsIgnoreCase(currentEmail)) {
                if (isBlank(request.emailCode())) {
                    throw new BusinessException(400, "请输入邮箱验证码");
                }
                verificationCodeService.verifyAndConsume(nextEmail, "UPDATE_EMAIL", request.emailCode());
            }
            user.setEmail(nextEmail);
        }
        if (request.avatarUrl() != null) {
            String avatar = request.avatarUrl();
            if (!avatar.equals(user.getAvatarUrl()) && avatar.startsWith("/uploads/")
                    && !avatar.startsWith("/uploads/users/" + userId + "/")) {
                throw new BusinessException(403, "请使用本人上传的头像");
            }
            user.setAvatarUrl(avatar);
        }
        userRepository.save(user);

        if ("STUDENT".equals(user.getUserType())) {
            studentProfileRepository.findByUserIdAndDeletedFalse(userId).ifPresent(profile -> {
                if (request.school() != null) {
                    profile.setSchool(request.school());
                }
                if (request.department() != null) {
                    profile.setDepartment(request.department());
                }
                if (request.title() != null) {
                    profile.setGrade(request.title());
                }
                studentProfileRepository.save(profile);
            });
        } else {
            teacherProfileRepository.findByUserIdAndDeletedFalse(userId).ifPresent(profile -> {
                if (request.school() != null) {
                    profile.setSchool(request.school());
                }
                if (request.department() != null) {
                    profile.setDepartment(request.department());
                }
                if (request.title() != null) {
                    profile.setTitle(request.title());
                }
                teacherProfileRepository.save(profile);
            });
        }

        return ApiResponse.success(publicUser(user));
    }

    private Long parseUserId(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer user-")) {
            throw new BusinessException(401, "未登录或登录已过期");
        }
        return Long.valueOf(authorization.substring("Bearer user-".length()));
    }

    private Map<String, Object> publicUser(User user) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", user.getId());
        result.put("username", user.getUsername());
        result.put("realName", user.getRealName());
        result.put("userType", user.getUserType());
        result.put("email", user.getEmail() == null ? "" : user.getEmail());
        result.put("avatarUrl", user.getAvatarUrl() == null ? "" : user.getAvatarUrl());
        result.put("profile", profile(user));
        return result;
    }

    private void validateRegisterRequest(RegisterRequest request) {
        if (!"STUDENT".equals(request.userType()) && !"TEACHER".equals(request.userType())) {
            throw new BusinessException(400, "用户类型必须是 STUDENT 或 TEACHER");
        }
        if (isBlank(request.school()) || isBlank(request.email()) || isBlank(request.code())) {
            throw new BusinessException(400, "学校、邮箱和验证码不能为空");
        }
        if (isBlank(request.password()) || isBlank(request.confirmPassword())) {
            throw new BusinessException(400, "密码和确认密码不能为空");
        }
        if (!request.password().equals(request.confirmPassword())) {
            throw new BusinessException(400, "两次输入的密码不一致");
        }
        if ("STUDENT".equals(request.userType()) && isBlank(request.studentNo())) {
            throw new BusinessException(400, "学号不能为空");
        }
        if ("TEACHER".equals(request.userType()) && isBlank(request.teacherNo())) {
            throw new BusinessException(400, "教师工号不能为空");
        }
    }

    private String registerUsername(RegisterRequest request) {
        if ("STUDENT".equals(request.userType())) {
            return request.studentNo();
        }
        return isBlank(request.teacherNo()) ? request.email() : request.teacherNo();
    }

    private User activateUser(User user, RegisterRequest request) {
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setUserType(request.userType());
        user.setEmail(request.email().trim());
        user.setStatus("ENABLED");
        user.setRealName(defaultIfBlank(request.realName(), registerUsername(request)));
        user.setAvatarUrl(user.getAvatarUrl() == null ? "" : user.getAvatarUrl());
        User saved = userRepository.save(user);
        saveProfile(saved, request);
        return saved;
    }

    private void saveProfile(User user, RegisterRequest request) {
        if ("STUDENT".equals(user.getUserType())) {
            StudentProfile profile = studentProfileRepository.findByUserIdAndDeletedFalse(user.getId())
                    .orElseGet(() -> {
                        StudentProfile created = new StudentProfile();
                        created.setUserId(user.getId());
                        return created;
                    });
            profile.setSchool(defaultIfBlank(request.school(), "文栖大学"));
            profile.setStudentNo(request.studentNo().trim());
            studentProfileRepository.save(profile);
            return;
        }

        TeacherProfile profile = teacherProfileRepository.findByUserIdAndDeletedFalse(user.getId())
                .orElseGet(() -> {
                    TeacherProfile created = new TeacherProfile();
                    created.setUserId(user.getId());
                    return created;
                });
        profile.setSchool(defaultIfBlank(request.school(), "文栖大学"));
        profile.setTeacherNo(request.teacherNo().trim());
        teacherProfileRepository.save(profile);
    }

    private void bindFoundationProfile(User user, RegisterRequest request) {
        if ("STUDENT".equals(user.getUserType())) {
            foundationDataService.bindRegisteredStudent(user, request.studentNo());
            return;
        }
        foundationDataService.bindRegisteredTeacher(user, request.teacherNo());
    }

    private Map<String, Object> profile(User user) {
        if ("STUDENT".equals(user.getUserType())) {
            return studentProfileRepository.findByUserIdAndDeletedFalse(user.getId())
                    .map(profile -> {
                        Map<String, Object> data = new LinkedHashMap<>();
                        data.put("school", profile.getSchool());
                        data.put("studentNo", profile.getStudentNo());
                        data.put("department", profile.getDepartment() == null ? "" : profile.getDepartment());
                        data.put("grade", profile.getGrade() == null ? "" : profile.getGrade());
                        data.put("major", profile.getMajor() == null ? "" : profile.getMajor());
                        data.put("title", profile.getGrade() == null ? "" : profile.getGrade());
                        return data;
                    })
                    .orElse(Map.of());
        }

        return teacherProfileRepository.findByUserIdAndDeletedFalse(user.getId())
                .map(profile -> {
                    Map<String, Object> data = new LinkedHashMap<>();
                    data.put("school", profile.getSchool());
                    data.put("teacherNo", profile.getTeacherNo() == null ? "" : profile.getTeacherNo());
                    data.put("department", profile.getDepartment() == null ? "" : profile.getDepartment());
                    data.put("title", profile.getTitle() == null ? "" : profile.getTitle());
                    return data;
                })
                .orElse(Map.of());
    }

    private String defaultIfBlank(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
