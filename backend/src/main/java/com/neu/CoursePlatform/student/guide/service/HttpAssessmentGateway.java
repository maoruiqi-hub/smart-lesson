package com.neu.CoursePlatform.student.guide.service;

import com.fasterxml.jackson.databind.DeserializationFeature;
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
import java.util.HashSet;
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

    public static class AssessmentValidationException extends AssessmentFetchException {
        public AssessmentValidationException(String message) {
            super(message);
        }
    }

    private record RawResultItem(String taskNo, String submissionId, Integer attemptNo, Integer revision,
                                 boolean withdrawn, GuideModels.GradeRecord grade,
                                 GuideModels.PendingRecord pending) {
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
        List<RawResultItem> rawItems = new ArrayList<>();
        List<GuideModels.PendingRecord> pending = new ArrayList<>();
        String gradeVersion = null;
        String cursor = null;
        int page = 0;
        var cursors = new HashSet<String>();
        try {
            do {
                var url = requestUri(baseUrl, properties.getResultsPath(), studentNo, courseCode, cursor);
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
                if (root == null || !root.isObject()) {
                    throw new AssessmentFetchException("成绩服务响应结构异常");
                }
                if (root.has("code") && !root.get("code").isNull()) {
                    String businessCode = root.get("code").asText();
                    if (!"200".equals(businessCode)) {
                        throw new AssessmentFetchException("成绩服务业务失败（code=" + businessCode + "）");
                    }
                }
                if (root.has("data") && root.get("data").isNull()) {
                    throw new AssessmentFetchException("成绩服务响应 data 为空");
                }
                JsonNode payload = unwrapData(root);
                if (payload != root) validateOwnership(root, studentNo, courseCode);
                if (!payload.isObject() || !payload.path("results").isArray()) {
                    throw new AssessmentFetchException("成绩响应缺少 results 数组");
                }
                validateOwnership(payload, studentNo, courseCode);
                if (payload.hasNonNull("gradeVersion")) {
                    String pageVersion = payload.get("gradeVersion").asText();
                    if (pageVersion != null && !pageVersion.isBlank()) {
                        if (gradeVersion == null) {
                            gradeVersion = pageVersion;
                        } else if (!gradeVersion.equals(pageVersion)) {
                            throw new AssessmentValidationException(
                                    "分页 gradeVersion 不一致：" + gradeVersion + " != " + pageVersion);
                        }
                    }
                }
                JsonNode resultsNode = payload.path("results");
                if (!resultsNode.isArray()) throw new AssessmentFetchException("缺少成绩列表");
                for (JsonNode item : resultsNode) {
                    validateOwnership(item, studentNo, courseCode);
                    parseResultItem(item, rawItems, courseCode);
                }
                JsonNode next = payload.path("nextCursor");
                if (!next.isMissingNode() && !next.isNull() && !next.isTextual()) {
                    throw new AssessmentFetchException("无效分页游标");
                }
                cursor = next.asText("");
                page++;
                if (!cursor.isBlank() && !cursors.add(cursor)) {
                    throw new AssessmentFetchException("未能完整获取分页成绩");
                }
                if (page >= 50 && !cursor.isBlank()) {
                    throw new AssessmentValidationException("成绩分页超过 50 页，拒绝截断数据");
                }
            } while (!cursor.isBlank());
        } catch (AssessmentFetchException e) {
            throw e;
        } catch (Exception e) {
            // 不把含学号/URL 的底层异常文本透给客户端
            throw new AssessmentFetchException("成绩服务请求失败", e);
        }

        List<GuideModels.GradeRecord> gradeCandidates = new ArrayList<>();
        resolveEffectiveItems(rawItems, gradeCandidates, pending);
        List<GuideModels.GradeRecord> results = dedupeEffective(gradeCandidates);
        results.sort(Comparator.comparing((GuideModels.GradeRecord r) -> r.gradedAt() == null ? "" : r.gradedAt()).reversed()
                .thenComparing(GuideModels.GradeRecord::taskNo, Comparator.nullsLast(String::compareTo)));

        String message = null;
        List<GuideModels.KpScoreRecord> kpScores = new ArrayList<>();
        try {
            kpScores = fetchKnowledgeScores(restTemplate, baseUrl, studentNo, courseCode, gradeVersion);
        } catch (AssessmentValidationException e) {
            throw e;
        } catch (Exception e) {
            message = "知识点成绩暂未同步，本次只显示已发布的任务成绩。";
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
        var url = requestUri(baseUrl, properties.getKnowledgeScoresPath(), studentNo, courseCode, null);
        HttpHeaders headers = new HttpHeaders();
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));
        if (properties.getAssessmentToken() != null && !properties.getAssessmentToken().isBlank()) {
            headers.setBearerAuth(properties.getAssessmentToken().trim());
        }
        ResponseEntity<String> response = restTemplate.exchange(url, HttpMethod.GET,
                new HttpEntity<>(headers), String.class);
        if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
            throw new AssessmentValidationException("知识点分数返回 HTTP " + response.getStatusCode().value());
        }
        JsonNode kpRoot;
        try {
            kpRoot = objectMapper.reader()
                    .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                    .readTree(response.getBody());
        } catch (Exception e) {
            throw new AssessmentValidationException("知识点分数响应解析失败");
        }
        if (kpRoot == null || !kpRoot.isObject()) {
            throw new AssessmentValidationException("知识点分数响应结构异常");
        }
        if (kpRoot.has("code") && !kpRoot.get("code").isNull() && !"200".equals(kpRoot.get("code").asText())) {
            throw new AssessmentValidationException("知识点分数业务失败（code=" + kpRoot.get("code").asText() + "）");
        }
        if (kpRoot.has("data") && kpRoot.get("data").isNull()) {
            throw new AssessmentValidationException("知识点分数响应 data 为空");
        }
        JsonNode payload = unwrapData(kpRoot);
        if (payload != kpRoot) validateOwnership(kpRoot, studentNo, courseCode);
        validateOwnership(payload, studentNo, courseCode);
        if (payload.hasNonNull("gradeVersion") && gradeVersion != null
                && !gradeVersion.isBlank() && !gradeVersion.equals(payload.get("gradeVersion").asText())) {
            // 版本不一致属于“本次不拼接知识点分数”的软降级，不使整份成绩失败
            throw new AssessmentFetchException("gradeVersion 不一致，不拼接知识点分数");
        }
        JsonNode items = payload.has("kpScores") ? payload.get("kpScores") : payload.path("knowledgeScores");
        if (!items.isArray()) {
            throw new AssessmentValidationException("知识点分数响应缺少数组");
        }
        List<GuideModels.KpScoreRecord> out = new ArrayList<>();
        if (!items.isArray()) throw new AssessmentFetchException("缺少知识点成绩列表");
        for (JsonNode n : items) {
            validateOwnership(n, studentNo, courseCode);
            if (n.path("kpId").asText("").isBlank() || !validPercent(n.path("scorePct"))) continue;
            out.add(new GuideModels.KpScoreRecord(
                    n.get("kpId").asText(),
                    n.hasNonNull("name") ? n.get("name").asText() : null,
                    GuideSupport.round1(n.get("scorePct").asDouble()),
                    n.hasNonNull("sampleCount") ? n.get("sampleCount").asInt() : null,
                    n.hasNonNull("wrongCount") ? n.get("wrongCount").asInt() : null,
                    n.hasNonNull("updatedAt") ? n.get("updatedAt").asText() : null,
                    "external"));
        }
        return out;
    }

    private void parseResultItem(JsonNode item, List<RawResultItem> rawItems, String courseCode) {
        if (item == null || !item.isObject() || item.path("taskNo").asText("").isBlank()) {
            throw new AssessmentFetchException("成绩缺少任务编号");
        }
        String status = item.path("status").asText("").trim().toLowerCase(Locale.ROOT);
        String taskNo = item.get("taskNo").asText();
        String submissionId = item.hasNonNull("submissionId") ? item.get("submissionId").asText() : null;
        Integer attemptNo = item.hasNonNull("attemptNo") ? item.get("attemptNo").asInt() : null;
        Integer revision = attemptNo;
        if (item.hasNonNull("revision")) revision = item.get("revision").asInt();
        else if (item.path("gradeVersion").isIntegralNumber()) revision = item.get("gradeVersion").asInt();
        if ("withdrawn".equals(status) || "revoked".equals(status) || "superseded".equals(status)
                || item.path("withdrawn").asBoolean(false)) {
            rawItems.add(new RawResultItem(taskNo, submissionId, attemptNo, revision, true, null, null));
            return;
        }
        boolean published = item.path("published").isBoolean() && item.get("published").booleanValue();
        if (!published || !("graded".equals(status) || "published".equals(status))) {
            if (!List.of("submitted", "returned").contains(status)) status = "pending";
            GuideModels.PendingRecord pending = new GuideModels.PendingRecord(submissionId, taskNo,
                    status, item.hasNonNull("submittedAt") ? item.get("submittedAt").asText() : null,
                    item.path("taskName").asText(null));
            rawItems.add(new RawResultItem(taskNo, submissionId, attemptNo, revision, false, null, pending));
            return;
        }
        Integer score = item.hasNonNull("score") && item.get("score").isNumber() ? item.get("score").asInt() : null;
        Integer maxScore = item.hasNonNull("maxScore") && item.get("maxScore").isNumber()
                ? item.get("maxScore").asInt() : null;
        // 有 score/maxScore 时以原始分为准；上游 scorePct 与满分矛盾时不再优先采用上游百分比
        Double scorePct = null;
        if (score != null && maxScore != null && maxScore > 0) {
            double computed = GuideSupport.round1(score * 100.0 / maxScore);
            if (computed >= 0 && computed <= 100) {
                scorePct = computed;
            }
        } else if (item.hasNonNull("scorePct") && item.get("scorePct").isNumber()) {
            double upstream = item.get("scorePct").asDouble();
            if (upstream >= 0 && upstream <= 100) {
                scorePct = GuideSupport.round1(upstream);
            }
        }
        List<String> kpIds = new ArrayList<>();
        if (item.has("kpIds") && item.get("kpIds").isArray()) {
            item.get("kpIds").forEach(k -> {
                if ((k.isTextual() || k.isIntegralNumber()) && !k.asText().isBlank() && !kpIds.contains(k.asText())) {
                    kpIds.add(k.asText());
                }
            });
        }
        String taskName = item.hasNonNull("taskName") ? item.get("taskName").asText() : null;
        if ((taskName == null || taskName.isBlank() || kpIds.isEmpty()) && learningTaskService != null) {
            try {
                LearningTask task = learningTaskService.getById(taskNo);
                if (task != null && courseCode.equals(task.getCourseCode())) {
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
        GuideModels.GradeRecord grade = new GuideModels.GradeRecord(
                submissionId, taskNo, taskName == null ? ("任务 " + taskNo) : taskName,
                attemptNo, revision, status, true, score, maxScore, scorePct,
                item.hasNonNull("gradedAt") ? item.get("gradedAt").asText() : null,
                item.hasNonNull("feedback") ? item.get("feedback").asText() : null,
                kpIds, "external_formal");
        rawItems.add(new RawResultItem(taskNo, submissionId, attemptNo, revision, false, grade, null));
    }

    private void validateOwnership(JsonNode node, String expectedStudentNo, String expectedCourseCode) {
        if (node == null || !node.isObject()) {
            return;
        }
        for (String field : List.of("courseCode", "course_code")) {
            JsonNode value = node.get(field);
            if (value != null && !value.isNull()) {
                String actual = value.asText();
                if (actual != null && !actual.isBlank() && !actual.equals(expectedCourseCode)) {
                    throw new AssessmentValidationException("成绩响应课程归属校验失败");
                }
            }
        }
        for (String field : List.of("studentNo", "student_no", "studentId", "student_id")) {
            JsonNode value = node.get(field);
            if (value != null && !value.isNull()) {
                String actual = value.asText();
                if (actual != null && !actual.isBlank() && !actual.equals(expectedStudentNo)) {
                    throw new AssessmentValidationException("成绩响应学生归属校验失败");
                }
            }
        }
    }

    private void resolveEffectiveItems(List<RawResultItem> rawItems, List<GuideModels.GradeRecord> gradeCandidates,
                                       List<GuideModels.PendingRecord> pending) {
        // 同一任务同一提交按 revision 取有效状态；撤回的最高 revision 会抑制该提交的全部历史版本
        Map<String, RawResultItem> effective = new LinkedHashMap<>();
        for (RawResultItem item : rawItems) {
            String submissionKey = item.submissionId() != null && !item.submissionId().isBlank()
                    ? "sub:" + item.submissionId() : "attempt:" + item.attemptNo();
            String key = item.taskNo() + "|" + submissionKey;
            RawResultItem existing = effective.get(key);
            if (existing == null) {
                effective.put(key, item);
                continue;
            }
            int cmp = Integer.compare(item.revision() == null ? 0 : item.revision(),
                    existing.revision() == null ? 0 : existing.revision());
            if (cmp > 0 || (cmp == 0 && (!existing.withdrawn() || item.withdrawn()))) {
                // 同 revision 后出现者覆盖先出现者，但撤回优先于非撤回
                effective.put(key, item);
            }
        }
        for (RawResultItem item : effective.values()) {
            if (item.withdrawn()) {
                continue;
            }
            if (item.pending() != null) {
                pending.add(item.pending());
            } else if (item.grade() != null) {
                gradeCandidates.add(item.grade());
            }
        }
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

    private static boolean validPercent(JsonNode value) {
        return value.isNumber() && value.asDouble() >= 0 && value.asDouble() <= 100;
    }

    private static java.net.URI requestUri(String base, String path, String student, String course, String cursor) {
        var builder = UriComponentsBuilder.fromUriString(trimTrailingSlash(base)).path(path)
                .queryParam("courseCode", "{course}");
        var values = new LinkedHashMap<String,String>();
        values.put("studentNo", student);
        values.put("course", course);
        if (cursor != null && !cursor.isBlank()) {
            builder.queryParam("cursor", "{cursor}");
            values.put("cursor", cursor);
        }
        return builder.encode().buildAndExpand(values).toUri();
    }

    private JsonNode unwrapData(JsonNode root) {
        if (root == null || !root.isObject()
                || (root.has("code") && !"200".equals(root.path("code").asText()))
                || (root.has("success") && !root.path("success").asBoolean(false))
                || (root.has("data") && !root.path("data").isObject())) {
            throw new AssessmentFetchException("成绩服务返回异常");
        }
        return root.has("data") ? root.get("data") : root;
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
