package com.smartcourse.backend.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

final class RequestMaps {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private RequestMaps() {
    }

    static String string(Map<String, Object> body, String key) {
        Object value = body.get(key);
        return value == null ? null : String.valueOf(value);
    }

    static Long longValue(Map<String, Object> body, String key) {
        Object value = body.get(key);
        if (value == null || String.valueOf(value).isBlank()) {
            return null;
        }
        return value instanceof Number number ? number.longValue() : Long.valueOf(String.valueOf(value));
    }

    static Integer intValue(Map<String, Object> body, String key) {
        Object value = body.get(key);
        if (value == null || String.valueOf(value).isBlank()) {
            return null;
        }
        return value instanceof Number number ? number.intValue() : Integer.valueOf(String.valueOf(value));
    }

    static BigDecimal decimal(Map<String, Object> body, String key) {
        Object value = body.get(key);
        if (value == null || String.valueOf(value).isBlank()) {
            return null;
        }
        return new BigDecimal(String.valueOf(value));
    }

    static Boolean bool(Map<String, Object> body, String key) {
        Object value = body.get(key);
        if (value == null) {
            return null;
        }
        return value instanceof Boolean booleanValue ? booleanValue : Boolean.valueOf(String.valueOf(value));
    }

    static LocalDate date(Map<String, Object> body, String key) {
        String value = string(body, key);
        return value == null || value.isBlank() ? null : LocalDate.parse(value);
    }

    static LocalDateTime dateTime(Map<String, Object> body, String key) {
        String value = string(body, key);
        return value == null || value.isBlank() ? null : LocalDateTime.parse(value);
    }

    static String json(Map<String, Object> body, String key) {
        return json(body.get(key));
    }

    static String json(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return OBJECT_MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("JSON 字段格式错误");
        }
    }
}
