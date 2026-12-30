package com.smartcourse.backend.service;

import java.time.LocalDateTime;
import java.time.ZoneId;

/** Course exam dates are exchanged as local China time and persisted as DATETIME. */
public final class ExamClock {
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private ExamClock() {}
    public static LocalDateTime now() {
        return LocalDateTime.now(ZONE);
    }
}
