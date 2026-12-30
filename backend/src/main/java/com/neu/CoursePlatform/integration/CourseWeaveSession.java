package com.neu.CoursePlatform.integration;

import java.io.Serializable;

/**
 * Minimal server-side integration marker stored in the existing HttpSession.
 * The bearer token is only ever kept here for upstream revalidation and is
 * deliberately omitted from toString().
 */
public record CourseWeaveSession(
        long userId,
        long classId,
        long courseId,
        String studentNo,
        String courseCode,
        String token
) implements Serializable {
    public static final String ATTRIBUTE = "courseweave.integrationSession";

    @Override
    public String toString() {
        return "CourseWeaveSession[userId=" + userId
                + ", classId=" + classId
                + ", courseId=" + courseId
                + ", studentNo=" + studentNo
                + ", courseCode=" + courseCode + "]";
    }
}
