package com.neu.CoursePlatform.student.guide;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

final class GuideTestFixtures {
    static final ObjectMapper MAPPER = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private static JsonNode root;

    private GuideTestFixtures() {
    }

    static synchronized JsonNode root() {
        if (root != null) {
            return root;
        }
        try {
            Path p = Path.of("..", "docs", "02-需求与规划", "T6-2三人分工", "联调样例与预期结果.json");
            if (!Files.exists(p)) {
                p = Path.of("docs", "02-需求与规划", "T6-2三人分工", "联调样例与预期结果.json");
            }
            root = MAPPER.readTree(Files.readString(p));
            return root;
        } catch (Exception e) {
            throw new IllegalStateException("无法读取联调样例", e);
        }
    }

    static OffsetDateTime at() {
        return OffsetDateTime.parse(root().get("at").asText());
    }

    static JsonNode baseInput() {
        return root().get("base");
    }

    static JsonNode scenarioInput(int index) {
        JsonNode input = root().get("scenarios").get(index).get("input");
        if (input.isTextual()) {
            return baseInput();
        }
        return input;
    }

    static GuideModels.StudySnapshot study(JsonNode input) {
        try {
            JsonNode study = input.has("study") ? input.get("study") : input;
            return MAPPER.treeToValue(study, GuideModels.StudySnapshot.class);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static GuideModels.AssessmentSnapshot assessment(JsonNode input) {
        try {
            JsonNode a = input.has("assessment") ? input.get("assessment") : input.get("base").get("assessment");
            String courseCode = a.path("courseCode").asText("1");
            String gradeVersion = a.path("gradeVersion").asText("v-test");
            List<GuideModels.GradeRecord> results = new ArrayList<>();
            for (JsonNode r : a.path("results")) {
                Integer score = r.hasNonNull("score") ? r.get("score").asInt() : null;
                Integer maxScore = r.hasNonNull("maxScore") ? r.get("maxScore").asInt() : null;
                Double pct = null;
                if (score != null && maxScore != null && maxScore > 0) {
                    pct = Math.round(score * 1000.0 / maxScore) / 10.0;
                }
                results.add(new GuideModels.GradeRecord(
                        r.hasNonNull("submissionId") ? r.get("submissionId").asText() : null,
                        r.path("taskNo").asText(null),
                        r.path("taskName").asText(null),
                        r.hasNonNull("attemptNo") ? r.get("attemptNo").asInt() : null,
                        r.hasNonNull("revision") ? r.get("revision").asInt() : null,
                        r.path("status").asText("graded"),
                        r.path("published").asBoolean(true),
                        score, maxScore, pct,
                        r.path("gradedAt").asText(null),
                        r.path("feedback").asText(null),
                        List.of(),
                        "test"));
            }
            List<GuideModels.KpScoreRecord> kpScores = new ArrayList<>();
            for (JsonNode k : a.path("kpScores")) {
                kpScores.add(new GuideModels.KpScoreRecord(
                        k.path("kpId").asText(),
                        k.path("name").asText(null),
                        k.hasNonNull("scorePct") ? k.get("scorePct").asDouble() : null,
                        k.hasNonNull("sampleCount") ? k.get("sampleCount").asInt() : null,
                        k.hasNonNull("wrongCount") ? k.get("wrongCount").asInt() : null,
                        k.path("updatedAt").asText(null),
                        "test"));
            }
            return new GuideModels.AssessmentSnapshot(courseCode, gradeVersion, results, List.of(), kpScores,
                    "test", "ok", null, null);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
