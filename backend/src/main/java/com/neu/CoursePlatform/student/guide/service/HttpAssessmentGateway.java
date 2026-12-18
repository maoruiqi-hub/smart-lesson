package com.neu.CoursePlatform.student.guide.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.neu.CoursePlatform.entity.LearningTask;
import com.neu.CoursePlatform.service.LearningTaskService;
import com.neu.CoursePlatform.student.guide.GuideModels;
import com.neu.CoursePlatform.student.guide.config.GuideProperties;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 子项目三正式成绩接口适配。协议字段见 docs/03-产品方案/T62-C-成绩与推荐接口.md。 */
@Component
public class HttpAssessmentGateway {

    public static class AssessmentFetchException extends RuntimeException {
        public AssessmentFetchException(String message) {
            super(message);
        }

        public AssessmentFetchException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    private final GuideProperties properties;
    private final ObjectMapper objectMapper;
    private final LearningTaskService learningTaskService;

    public HttpAssessmentGateway(GuideProperties properties, ObjectMapper objectMapper,
                                 LearningTaskService learningTaskService) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.learningTaskService = learningTaskService;
    }

    public GuideModels.AssessmentSnapshot fetch(String studentNo, String courseCode, OffsetDateTime asOf) {
        String baseUrl = properties.getAssessmentBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new AssessmentFetchException("未配置子项目三成绩服务地址");
        }
        RestTemplate restTemplate = buildRestTemplate();
        List<GuideModels.GradeRecord> rawResults = new ArrayList<>();
        List<GuideModels.PendingRecord> pending = new ArrayList<>();
        String gradeVersion = null;
        String cursor = null;
        int page = 0;
        try {
            do {
                UriComponentsBuilder builder = UriComponentsBuilder.fromHttpUrl(trimTrailingSlash(baseUrl))
                        .path(properties.getResultsPath().replace("{studentNo}", studentNo))
                        .queryParam("courseCode", courseCode);
                if (cursor != null && !cursor.isBlank()) {
                    builder.queryParam("cursor", cursor);
                }
                String url = builder.build().encode().toUriString();
                HttpHeaders headers = new HttpHeaders();
                headers.setAccept(List.of(MediaType.APPLICATION_JSON));
                if (properties.getAssessmentToken() != null && !properties.getAssessmentToken().isBlank()) {
                    headers.setBearerAuth(properties.getAssessmentToken().trim());
                }
                ResponseEntity<String> response = restTemplate.exchange(url, HttpMethod.GET,
                        new HttpEntity<>(headers), String.class);
                if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
                    throw new AssessmentFetchException("成绩服务返回 HTTP " + response.getStatusCode().value());
                }
                JsonNode root = objectMapper.readTree(response.getBody());
                JsonNode payload = unwrapData(root);
                if (gradeVersion == null && payload.hasNonNull("gradeVersion")) {
                    gradeVersion = payload.get("gradeVersion").asText();
                }
                JsonNode resultsNode = payload.path("results");
                if (resultsNode.isArray()) {
                    for (JsonNode item : resultsNode) {
                        parseResultItem(item, rawResults, pending);
                    }
                }
                cursor = payload.hasNonNull("nextCursor") ? payload.get("nextCursor").asText() : null;
                page++;
            } while (cursor != null && !cursor.isBlank() && page < 50);
        } catch (AssessmentFetchException e) {
            throw e;
        } catch (Exception e) {
            throw new AssessmentFetchException("成绩服务请求失败：" + safeMessage(e), e);
        }

        List<GuideModels.GradeRecord> results = dedupeEffective(rawResults);
        results.sort(Comparator.comparing((GuideModels.GradeRecord r) -> r.gradedAt() == null ? "" : r.gradedAt()).reversed()
                .thenComparing(GuideModels.GradeRecord::taskNo, Comparator.nullsLast(String::compareTo)));

        String message = null;
        List<GuideModels.KpScoreRecord> kpScores = new ArrayList<>();
        try {
            kpScores = fetchKnowledgeScores(restTemplate, baseUrl, studentNo, courseCode, gradeVersion);
        } catch (Exception e) {
            message = "知识点分数暂未获取：" + safeMessage(e);
        }
        if (gradeVersion == null || gradeVersion.isBlank()) {
            gradeVersion = "ext-" + GuideSupport.shortHash(buildDigest(results, kpScores), 12);
        }
        return new GuideModels.AssessmentSnapshot(courseCode, gradeVersion, results, pending, kpScores,
                "external", "ok", GuideSupport.formatTime(asOf), message);
    }

    private List<GuideModels.KpScoreRecord> fetchKnowledgeScores(RestTemplate restTemplate, String baseUrl,
                                                                 String studentNo, String courseCode,
                                                                 String gradeVersion) throws Exception {
        String url = UriComponentsBuilder.fromHttpUrl(trimTrailingSlash(baseUrl))
                .path(properties.getKnowledgeScoresPath().replace("{studentNo}", studentNo))
                .queryParam("courseCode", courseCode)
                .build().encode().toUriString();
        HttpHeaders headers = new HttpHeaders();
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));
        if (properties.getAssessmentToken() != null && !properties.getAssessmentToken().isBlank()) {
            headers.setBearerAuth(properties.getAssessmentToken().trim());
        }
        ResponseEntity<String> response = restTemplate.exchange(url, HttpMethod.GET,
                new HttpEntity<>(headers), String.class);
        if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
            throw new AssessmentFetchException("知识点分数返回 HTTP " + response.getStatusCode().value());
        }
        JsonNode payload = unwrapData(objectMapper.readTree(response.getBody()));
        if (payload.hasNonNull("gradeVersion") && gradeVersion != null
                && !gradeVersion.isBlank() && !gradeVersion.equals(payload.get("gradeVersion").asText())) {
            throw new AssessmentFetchException("gradeVersion 不一致，不拼接知识点分数");
        }
        JsonNode items = payload.has("kpScores") ? payload.get("kpScores") : payload.path("knowledgeScores");
        List<GuideModels.KpScoreRecord> out = new ArrayList<>();
        if (items.isArray()) {
            for (JsonNode n : items) {
                if (!n.hasNonNull("kpId") || !n.hasNonNull("scorePct")) {
                    continue;
                }
                out.add(new GuideModels.KpScoreRecord(
                        n.get("kpId").asText(),
                        n.hasNonNull("name") ? n.get("name").asText() : null,
                        GuideSupport.round1(n.get("scorePct").asDouble()),
                        n.hasNonNull("sampleCount") ? n.get("sampleCount").asInt() : null,
                        n.hasNonNull("wrongCount") ? n.get("wrongCount").asInt() : null,
                        n.hasNonNull("updatedAt") ? n.get("updatedAt").asText() : null,
                        "external"));
            }
        }
        return out;
    }

    private void parseResultItem(JsonNode item, List<GuideModels.GradeRecord> results,
                                 List<GuideModels.PendingRecord> pending) {
        if (item == null || !item.isObject() || !item.hasNonNull("taskNo")) {
            return;
        }
        String status = item.hasNonNull("status") ? item.get("status").asText().toLowerCase(Locale.ROOT) : "graded";
        if ("withdrawn".equals(status) || "revoked".equals(status) || "superseded".equals(status)
                || item.path("withdrawn").asBoolean(false)) {
            return;
        }
        String taskNo = item.get("taskNo").asText();
        String submissionId = item.hasNonNull("submissionId") ? item.get("submissionId").asText() : null;
        Integer attemptNo = item.hasNonNull("attemptNo") ? item.get("attemptNo").asInt() : null;
        Integer revision = item.hasNonNull("revision") ? item.get("revision").asInt()
                : (item.hasNonNull("gradeVersion") && item.get("gradeVersion").isNumber()
                ? item.get("gradeVersion").asInt() : attemptNo);
        boolean published = item.has("published") ? item.get("published").asBoolean(true) : "graded".equals(status);
        if (!published || "pending".equals(status) || "submitted".equals(status) || "returned".equals(status)) {
            pending.add(new GuideModels.PendingRecord(submissionId, taskNo,
                    status, item.hasNonNull("submittedAt") ? item.get("submittedAt").asText() : null));
            return;
        }
        Integer score = item.hasNonNull("score") && item.get("score").isNumber() ? item.get("score").asInt() : null;
        Integer maxScore = item.hasNonNull("maxScore") && item.get("maxScore").isNumber()
                ? item.get("maxScore").asInt() : null;
        Double scorePct = null;
        if (item.hasNonNull("scorePct") && item.get("scorePct").isNumber()) {
            scorePct = GuideSupport.round1(item.get("scorePct").asDouble());
        } else if (score != null && maxScore != null && maxScore > 0) {
            scorePct = GuideSupport.round1(score * 100.0 / maxScore);
        }
        List<String> kpIds = new ArrayList<>();
        if (item.has("kpIds") && item.get("kpIds").isArray()) {
            item.get("kpIds").forEach(k -> {
                if (k.isTextual() && !k.asText().isBlank()) {
                    kpIds.add(k.asText());
                }
            });
        }
        String taskName = item.hasNonNull("taskName") ? item.get("taskName").asText() : null;
        if ((taskName == null || taskName.isBlank() || kpIds.isEmpty()) && learningTaskService != null) {
            try {
                LearningTask task = learningTaskService.getById(taskNo);
                if (task != null) {
                    if (taskName == null || taskName.isBlank()) {
                        taskName = task.getTaskName();
                    }
                    if (kpIds.isEmpty()) {
                        kpIds.addAll(GuideSupport.parseKpIds(task.getKnowledgePoints()));
                    }
                }
            } catch (Exception ignored) {
                // 任务元数据仅用于补充展示，缺失不阻断正式成绩
            }
        }
        results.add(new GuideModels.GradeRecord(
                submissionId, taskNo, taskName == null ? ("任务 " + taskNo) : taskName,
                attemptNo, revision, status, true, score, maxScore, scorePct,
                item.hasNonNull("gradedAt") ? item.get("gradedAt").asText() : null,
                item.hasNonNull("feedback") ? item.get("feedback").asText() : null,
                kpIds, "external_formal"));
    }

    private List<GuideModels.GradeRecord> dedupeEffective(List<GuideModels.GradeRecord> raw) {
        Map<String, GuideModels.GradeRecord> latest = new LinkedHashMap<>();
        for (GuideModels.GradeRecord r : raw) {
            GuideModels.GradeRecord existing = latest.get(r.taskNo());
            if (existing == null || compareEffective(r, existing) >= 0) {
                // 同 taskNo 取最新有效结果：gradedAt > attemptNo > revision
                latest.put(r.taskNo(), r);
            }
        }
        return new ArrayList<>(latest.values());
    }

    private int compareEffective(GuideModels.GradeRecord a, GuideModels.GradeRecord b) {
        OffsetDateTime ta = GuideSupport.parseOffset(a.gradedAt());
        OffsetDateTime tb = GuideSupport.parseOffset(b.gradedAt());
        if (ta != null && tb != null) {
            int c = ta.compareTo(tb);
            if (c != 0) {
                return c;
            }
        }
        int c = Integer.compare(a.attemptNo() == null ? 0 : a.attemptNo(), b.attemptNo() == null ? 0 : b.attemptNo());
        if (c != 0) {
            return c;
        }
        return Integer.compare(a.revision() == null ? 0 : a.revision(), b.revision() == null ? 0 : b.revision());
    }

    private JsonNode unwrapData(JsonNode root) {
        if (root != null && root.has("data") && root.get("data").isObject()) {
            return root.get("data");
        }
        return root == null ? objectMapper.createObjectNode() : root;
    }

    private String buildDigest(List<GuideModels.GradeRecord> results, List<GuideModels.KpScoreRecord> kpScores) {
        StringBuilder sb = new StringBuilder();
        results.forEach(r -> sb.append(r.taskNo()).append('|').append(r.submissionId()).append('|')
                .append(r.revision()).append('|').append(r.score()).append('|').append(r.maxScore()).append(';'));
        kpScores.forEach(k -> sb.append('k').append(k.kpId()).append('|').append(k.scorePct()).append(';'));
        return sb.toString();
    }

    protected RestTemplate buildRestTemplate() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Math.max(properties.getAssessmentConnectTimeoutMs(), 100));
        factory.setReadTimeout(Math.max(properties.getAssessmentReadTimeoutMs(), 100));
        return new RestTemplate(factory);
    }

    private static String trimTrailingSlash(String s) {
        return s.endsWith("/") ? s.substring(0, s.length() - 1) : s;
    }

    private static String safeMessage(Throwable t) {
        String msg = t.getMessage();
        return msg == null || msg.isBlank() ? t.getClass().getSimpleName() : msg;
    }
}
