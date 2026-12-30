package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class VerificationCodeService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final Map<String, CodeRecord> codeStore = new ConcurrentHashMap<>();
    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final boolean mailEnabled;
    private final String mailFrom;
    private final String mailUsername;
    private final long expiresMinutes;
    private final long resendSeconds;

    public VerificationCodeService(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            @Value("${smart-course.mail.enabled:false}") boolean mailEnabled,
            @Value("${smart-course.mail.from:}") String mailFrom,
            @Value("${spring.mail.username:}") String mailUsername,
            @Value("${smart-course.verification-code.expires-minutes:10}") long expiresMinutes,
            @Value("${smart-course.verification-code.resend-seconds:60}") long resendSeconds
    ) {
        this.mailSenderProvider = mailSenderProvider;
        this.mailEnabled = mailEnabled;
        this.mailFrom = mailFrom;
        this.mailUsername = mailUsername;
        this.expiresMinutes = expiresMinutes;
        this.resendSeconds = resendSeconds;
    }

    public void sendCode(String email, String purpose) {
        String normalizedEmail = normalizeEmail(email);
        String normalizedPurpose = normalizePurpose(purpose);
        String key = key(normalizedEmail, normalizedPurpose);
        LocalDateTime now = LocalDateTime.now();

        CodeRecord existing = codeStore.get(key);
        if (existing != null && now.isBefore(existing.expiresAt())) {
            long elapsedSeconds = Duration.between(existing.createdAt(), now).getSeconds();
            if (elapsedSeconds < resendSeconds) {
                throw new BusinessException(429, "验证码发送过于频繁，请稍后再试");
            }
        }

        String code = String.format("%06d", RANDOM.nextInt(1_000_000));
        CodeRecord record = new CodeRecord(code, now, now.plusMinutes(expiresMinutes));

        if (mailEnabled) {
            try {
                sendMail(normalizedEmail, normalizedPurpose, code);
            } catch (MailException ex) {
                throw new BusinessException(500, "验证码邮件发送失败，请检查邮箱服务配置");
            }
            codeStore.put(key, record);
            return;
        }

        codeStore.put(key, record);
        System.out.printf("[SmartCourse] verification code purpose=%s email=%s code=%s expires=%s%n",
                normalizedPurpose, normalizedEmail, code, record.expiresAt());
    }

    public void verifyAndConsume(String email, String purpose, String code) {
        String normalizedEmail = normalizeEmail(email);
        String normalizedPurpose = normalizePurpose(purpose);
        String key = key(normalizedEmail, normalizedPurpose);
        CodeRecord record = codeStore.get(key);

        if (record == null || LocalDateTime.now().isAfter(record.expiresAt())) {
            codeStore.remove(key);
            throw new BusinessException(400, "验证码无效或已过期");
        }
        if (code == null || !record.code().equals(code.trim())) {
            throw new BusinessException(400, "验证码错误");
        }

        codeStore.remove(key);
    }

    private void sendMail(String email, String purpose, String code) {
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null) {
            throw new BusinessException(500, "邮件服务未配置");
        }

        SimpleMailMessage message = new SimpleMailMessage();
        String from = mailFrom == null || mailFrom.isBlank() ? mailUsername : mailFrom;
        if (from != null && !from.isBlank()) {
            message.setFrom(from);
        }
        message.setTo(email);
        message.setSubject("文枢验证码");
        message.setText("您的" + purposeLabel(purpose) + "验证码是：" + code
                + "。验证码 " + expiresMinutes + " 分钟内有效，如非本人操作请忽略。");
        mailSender.send(message);
    }

    private String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new BusinessException(400, "邮箱不能为空");
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizePurpose(String purpose) {
        if (purpose == null || purpose.isBlank()) {
            throw new BusinessException(400, "验证码用途不能为空");
        }
        String normalized = purpose.trim().toUpperCase(Locale.ROOT);
        if (!"REGISTER".equals(normalized)
                && !"RESET_PASSWORD".equals(normalized)
                && !"UPDATE_EMAIL".equals(normalized)) {
            throw new BusinessException(400, "验证码用途不正确");
        }
        return normalized;
    }

    private String key(String email, String purpose) {
        return purpose + ":" + email;
    }

    private String purposeLabel(String purpose) {
        if ("RESET_PASSWORD".equals(purpose)) {
            return "重置密码";
        }
        if ("UPDATE_EMAIL".equals(purpose)) {
            return "更换邮箱";
        }
        return "注册";
    }

    private record CodeRecord(String code, LocalDateTime createdAt, LocalDateTime expiresAt) {
    }
}
