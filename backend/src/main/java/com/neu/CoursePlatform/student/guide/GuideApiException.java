package com.neu.CoursePlatform.student.guide;

public class GuideApiException extends RuntimeException {
    private final int code;

    public GuideApiException(int code, String message) {
        super(message);
        this.code = code;
    }

    public int getCode() {
        return code;
    }
}
