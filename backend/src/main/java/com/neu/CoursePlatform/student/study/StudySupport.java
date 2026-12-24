package com.neu.CoursePlatform.student.study;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import lombok.RequiredArgsConstructor;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@Component
@RequiredArgsConstructor
class StudySupport {
    final JdbcTemplate db;
    final ObjectMapper json;

    static class Problem extends RuntimeException {
        final int code;
        Problem(int code, String message) { super(message); this.code = code; }
    }

    static void require(boolean ok, int code, String message) {
        if (!ok) throw new Problem(code, message);
    }

    static String id(String value) {
        require(value != null && !value.isBlank() && value.length() <= 128 && !value.chars().anyMatch(Character::isISOControl),
                400, "标识缺失或格式错误");
        return value;
    }

    // Serialize per-student writes before reading idempotency keys, including concurrent retries.
    void lock(String student) {
        require(!db.queryForList("select student_no from student where student_no=? for update", String.class, id(student)).isEmpty(),
                403, "学生身份已失效");
    }

    ObjectNode obj() { return json.createObjectNode(); }
    ArrayNode array() { return json.createArrayNode(); }

    JsonNode parse(String text) {
        try { return json.readTree(text); }
        catch (JsonProcessingException ex) { throw new IllegalArgumentException("数据格式错误", ex); }
    }

    static MessageDigest sha() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }

    String hash(Object input) {
        try { return HexFormat.of().formatHex(sha().digest(json.writeValueAsBytes(input))); }
        catch (JsonProcessingException e) { throw new IllegalStateException(e); }
    }

    static String state(Integer score) {
        return score == null ? "unknown" : score >= 85 ? "mastered" : score >= 60 ? "learning" : "weak";
    }
}
