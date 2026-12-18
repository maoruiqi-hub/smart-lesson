package com.neu.CoursePlatform.student.guide.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** 纯工具方法：时间、数值、知识点解析与版本摘要。 */
public final class GuideSupport {

    public static final ZoneOffset CN_OFFSET = ZoneOffset.ofHours(8);

    private GuideSupport() {
    }

    public static double round1(double value) {
        return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }

    public static String formatTime(LocalDateTime time) {
        if (time == null) {
            return null;
        }
        return time.atOffset(CN_OFFSET).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
    }

    public static String formatTime(OffsetDateTime time) {
        return time == null ? null : time.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
    }

    public static OffsetDateTime parseOffset(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String s = value.trim();
        try {
            return OffsetDateTime.parse(s);
        } catch (DateTimeParseException ignored) {
            // fall through
        }
        try {
            return LocalDateTime.parse(s).atOffset(CN_OFFSET);
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    public static LocalDateTime parseLocal(String value) {
        OffsetDateTime odt = parseOffset(value);
        return odt == null ? null : odt.atZoneSameInstant(CN_OFFSET).toLocalDateTime();
    }

    public static List<String> parseKpIds(String raw) {
        List<String> out = new ArrayList<>();
        if (raw == null || raw.isBlank()) {
            return out;
        }
        String trimmed = raw.trim();
        if (trimmed.startsWith("[")) {
            try {
                JsonNode node = new ObjectMapper().readTree(trimmed);
                if (node.isArray()) {
                    for (JsonNode item : node) {
                        if (item.isTextual() && !item.asText().isBlank()) {
                            out.add(item.asText());
                        } else if (item.isNumber()) {
                            out.add(item.asText());
                        }
                    }
                    return out;
                }
            } catch (Exception ignored) {
                // fall through to delimiter parsing
            }
        }
        for (String part : trimmed.split("[,，\\s]+")) {
            String p = part.replace("\"", "").trim();
            if (!p.isBlank() && !out.contains(p)) {
                out.add(p);
            }
        }
        return out;
    }

    public static String sha256Hex(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] bytes = md.digest((value == null ? "" : value).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : bytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    public static String shortHash(String value, int len) {
        String hex = sha256Hex(value == null ? "" : value);
        return hex.substring(0, Math.min(Math.max(len, 1), hex.length()));
    }

    public static boolean withinDays(String time, OffsetDateTime asOf, int days) {
        if (time == null || time.isBlank()) {
            return true;
        }
        OffsetDateTime parsed = parseOffset(time);
        if (parsed == null) {
            return true;
        }
        OffsetDateTime start = asOf.minusDays(days);
        return !parsed.isBefore(start) && !parsed.isAfter(asOf.plusMinutes(5));
    }

    public static boolean sameText(String a, String b) {
        return Objects.equals(a, b);
    }
}
