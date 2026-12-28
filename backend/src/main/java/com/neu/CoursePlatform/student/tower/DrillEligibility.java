package com.neu.CoursePlatform.student.tower;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;

/** Validate the server-side t62DrillV1 receipt. No evidence or inventory writes here. */
public record DrillEligibility(String studentNo, String courseCode, String runId, String nodeId,
                               String kpId, OffsetDateTime after) {
    public enum Award { NONE, SMALL_POTION, SKIP_ELITE }

    public Award evaluate(JsonNode receipt, OffsetDateTime now, boolean consumed) {
        if (!valid(receipt,now,consumed)) return Award.NONE;
        return switch (receipt.path("correctCount").asInt()) {
            case 2 -> Award.SMALL_POTION;
            case 3 -> Award.SKIP_ELITE;
            default -> Award.NONE;
        };
    }

    public boolean valid(JsonNode receipt, OffsetDateTime now, boolean consumed) {
        if (receipt == null || consumed || receipt.path("attemptId").asText("").isBlank()
                || !studentNo.equals(receipt.path("studentNo").textValue())
                || !courseCode.equals(receipt.path("courseCode").textValue())
                || !runId.equals(receipt.path("runId").textValue())
                || !nodeId.equals(receipt.path("nodeId").textValue())
                || !kpId.equals(receipt.path("kpId").textValue())
                || !receipt.path("total").isInt() || receipt.path("total").asInt() != 3
                || !receipt.path("correctCount").isInt()) return false;
        try {
            var finished = OffsetDateTime.parse(receipt.path("finishedAt").asText(""));
            if (!finished.isAfter(after) || finished.isAfter(now)) return false;
        } catch (DateTimeParseException invalid) {
            return false;
        }
        int score = receipt.path("correctCount").asInt();
        return score >= 0 && score <= 3;
    }
}
