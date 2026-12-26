package com.neu.CoursePlatform.student.study;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.neu.CoursePlatform.entity.KnowledgeMastery;
import com.neu.CoursePlatform.service.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import java.time.Instant;
import java.util.*;
import static com.neu.CoursePlatform.student.study.StudySupport.*;

/** Converts local course services or a configured course team's response into the B contract. */
@Service
@RequiredArgsConstructor
class CurriculumGateway {
    private final StudySupport s;
    private final KnowledgePointService points;
    private final KnowledgeRelationService relations;
    private final KnowledgeMasteryService mastery;
    private final CourseResourceService uploads;
    private final LessonService lessons;
    private final AbilityMapService abilities;
    @Value("${course-platform.resource-root:../resource}") private String resourceRoot;
    @Value("${T62_CURRICULUM_URL:}") private String base;
    @Value("${T62_CURRICULUM_TOKEN:}") private String token;

    private JsonNode remote(String path, String course) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2000);
        factory.setReadTimeout(4000);
        var client = RestClient.builder().baseUrl(base).requestFactory(factory).build();
        JsonNode response = client.get().uri(path, course).headers(h -> {
            if (token != null && !token.isBlank()) h.setBearerAuth(token);
        }).retrieve().body(JsonNode.class);
        require(response != null && response.path("code").asInt() == 200 && response.hasNonNull("data"),
                503, "课程服务暂不可用");
        JsonNode data = response.path("data");
        require(course.equals(data.path("courseCode").asText(course)), 503, "课程服务返回了其他课程的数据");
        return data;
    }

    private boolean external() { return base != null && !base.isBlank(); }

    ObjectNode graph(String student, String course, Set<String> trainable) {
        JsonNode raw = external() ? remote("/api/knowledge-graph?courseCode={course}", course)
                : s.json.valueToTree(Map.of("nodes", points.listByCourseCode(course, null),
                    "edges", relations.listByCourseCode(course)));
        require(raw.path("nodes").isArray() && raw.path("edges").isArray(),503,"课程图格式错误");
        ObjectNode out = s.obj();
        Map<String,ObjectNode> index = new TreeMap<>();
        for (JsonNode point : raw.path("nodes")) {
            String key = point.path("knowledgePointId").asText("");
            if (key.isBlank() || !course.equals(point.path("courseCode").asText(course))) continue;
            ObjectNode n = s.obj().put("kpId",key).put("name",point.path("name").asText(key))
                    .put("description",point.path("description").asText("")).put("chapter",point.path("chapter").asText(""))
                    .put("importance",point.path("importance").asInt(1)).put("lessonNo",point.path("lessonNo").asText(""));
            index.put(key,n);
        }
        Map<String,ObjectNode> edges = new TreeMap<>();
        for (JsonNode edge : raw.path("edges")) {
            if (!course.equals(edge.path("courseCode").asText(course))) continue;
            String from = edge.path("fromKnowledgePointId").asText(), to = edge.path("toKnowledgePointId").asText();
            String type = edge.path("relationType").asText();
            if (index.containsKey(from) && index.containsKey(to) && !from.equals(to))
                edges.put(List.of(from,to,type).toString(),s.obj().put("from",from).put("to",to).put("type",type));
        }
        out.putArray("nodes").addAll(index.values());
        out.putArray("edges").addAll(edges.values());
        out.put("graphVersion",raw.path("graphVersion").asText(s.hash(out)));
        Map<String,KnowledgeMastery> scores = new HashMap<>();
        for (var m : mastery.listByStudentAndCourse(student,course)) scores.put(m.getKnowledgePointId(),m);
        index.forEach((key,node) -> {
            var record = scores.get(key);
            Integer score = record == null ? null : record.getMasteryScore();
            node.put("mastery",score).put("state",state(score)).put("canDrill",trainable.contains(key))
                    .put("source",record == null ? "unknown" : record.getSourceType());
            if (record != null) node.put("updatedAt",Objects.toString(record.getUpdatedAt(),""));
        });
        return out.put("source",external() ? "curriculum-api" : "local");
    }

    ArrayNode abilityMap(String course, Set<String> known) {
        JsonNode raw = external() ? remote("/api/ability-map?courseCode={course}",course)
                : s.json.valueToTree(abilities.getByCourseCode(course));
        require(raw.path("abilityPoints").isArray() && raw.path("mappings").isArray(),503,"课程能力图格式错误");
        Map<String,ObjectNode> items = new TreeMap<>();
        Set<List<String>> links = new HashSet<>();
        for (var a : raw.path("abilityPoints")) {
            String key = a.path("abilityPointId").asText("");
            if (key.isBlank() || !course.equals(a.path("courseCode").asText(course))) continue;
            var item = s.obj().put("abilityId",key).put("name",a.path("name").asText(key))
                    .put("description", a.path("description").asText(""));
            item.putArray("kpIds");
            items.put(key,item);
        }
        for (var m : raw.path("mappings")) {
            if (!course.equals(m.path("courseCode").asText(course))) continue;
            String key = m.path("abilityPointId").asText("");
            var item = items.get(key);
            String kp = m.path("knowledgePointId").asText("");
            if (item != null && known.contains(kp) && links.add(List.of(key,kp))) item.withArray("kpIds").add(kp);
        }
        return s.array().addAll(items.values());
    }

    Set<String> masteredIds(String student,String course) {
        var ids=new HashSet<String>();
        for (var row:mastery.listByStudentAndCourse(student,course))
            if ("mastered".equals(state(row.getMasteryScore()))) ids.add(row.getKnowledgePointId());
        return ids;
    }

    Set<String> taskKps(String value, Set<String> known) {
        Set<String> result = new LinkedHashSet<>();
        if (value == null || value.isBlank()) return result;
        try {
            if (value.trim().startsWith("[")) {
                for (var entry : s.parse(value)) result.add(entry.path("knowledgePointId").asText(entry.asText()).trim());
            } else for (String part : value.split("[,，]")) result.add(part.trim());
        } catch (IllegalArgumentException ignored) { return Set.of(); }
        if (known!=null) result.retainAll(known);
        return result;
    }

    ArrayNode resources(String course, JsonNode nodes) {
        JsonNode files = external() ? remote("/api/resources?courseCode={course}",course)
                : s.json.valueToTree(uploads.listByFilters(course,null,null,null));
        JsonNode units = external() ? remote("/api/courses/{course}/lessons",course)
                : s.json.valueToTree(lessons.listByCourseCode(course));
        require(files.isArray() && units.isArray(),503,"课程资源格式错误");
        Map<List<String>,ObjectNode> settings = new HashMap<>();
        // An older database without the optional content_key still serves its individual sources.
        for (var row : s.db.queryForList("select * from t62_study_material where course_code=?",course)) {
            var cfg = s.obj();
            if (row.get("duration_sec") instanceof Number duration) cfg.put("durationSec", duration.doubleValue());
            if (row.get("segments") != null) cfg.set("segments",s.parse(row.get("segments").toString()));
            if (row.get("content_key") != null) cfg.put("contentKey", row.get("content_key").toString());
            settings.put(List.of(row.get("kind").toString(),row.get("resource_id").toString()),cfg);
        }
        Map<String,Set<String>> byLesson = new HashMap<>();
        Set<String> known = new TreeSet<>();
        for (var node : nodes) {
            String key = node.path("kpId").asText();
            known.add(key);
            byLesson.computeIfAbsent(node.path("lessonNo").asText(""),k -> new TreeSet<>()).add(key);
        }
        ArrayNode result = s.array();
        for (String kind : List.of("upload","lesson")) {
            boolean upload = kind.equals("upload");
            for (JsonNode raw : upload ? files : units) {
                String key = raw.path(upload ? "resourceId" : "lessonNo").asText("");
                if (key.isBlank() || !course.equals(raw.path("courseCode").asText(course))) continue;
                JsonNode cfg = settings.getOrDefault(List.of(kind,key),s.obj());
                var kpIds = new TreeSet<>(taskKps(raw.path("knowledgePointId").asText(""),known));
                for (var kp : raw.path("kpIds")) if (known.contains(kp.asText())) kpIds.add(kp.asText());
                if (!upload) kpIds.addAll(byLesson.getOrDefault(key,Set.of()));
                var item = s.obj().put("kind",kind).put("id",key)
                        .put("title",raw.path(upload ? "title" : "lessonTitle").asText(key))
                        .put("media",raw.path("resourceType").asText("other"))
                        .put("chapter",raw.path("chapter").asText(""))
                        .put("previewStatus",raw.path("previewStatus").asText(""));
                boolean available = raw.path("canOpen").asBoolean(external() || !raw.path(upload?"fileUrl":"resourceUrl").asText("").isBlank());
                // The bundled course catalog can be installed without its optional video directory.
                String path=raw.path(upload?"fileUrl":"resourceUrl").asText("");
                if (!external() && path.startsWith("/LessonResource/")) {
                    var root=java.nio.file.Path.of(resourceRoot).resolve("LessonResource").toAbsolutePath().normalize();
                    var file=root.resolve(path.substring("/LessonResource/".length())).normalize();
                    available &= file.startsWith(root) && java.nio.file.Files.isRegularFile(file);
                }
                if (raw.hasNonNull("expiresAt")) {
                    try { available &= Instant.parse(raw.get("expiresAt").asText()).isAfter(Instant.now()); }
                    catch (Exception ex) { available = false; }
                }
                item.put("canOpen",available);
                String identity = cfg.path("contentKey").asText(raw.path("contentKey").asText("")).trim();
                // Do not expose a private storage path or merge based on titles or duration.
                if (!identity.isBlank() || !path.isBlank()) {
                    item.put("contentKey",s.hash(List.of(course,identity.isBlank()?"path":"id",
                            identity.isBlank()?path:identity)));
                }
                double duration = cfg.path("durationSec").asDouble(raw.path("durationSec").asDouble());
                if (duration > 0) item.put("durationSec",duration);
                ArrayNode segments = item.putArray("segments");
                for (var seg : cfg.has("segments") ? cfg.get("segments") : raw.path("segments")) {
                    double start = seg.path("startSec").asDouble(-1), end = seg.path("endSec").asDouble();
                    String kp = seg.path("kpId").asText();
                    if (!known.contains(kp) || start < 0 || end <= start || (duration > 0 && end > duration)) continue;
                    kpIds.add(kp);
                    segments.addObject().put("kpId",kp).put("title",seg.path("title").asText("")).put("startSec",start).put("endSec",end);
                }
                if (!segments.isEmpty()) item.setAll(segments.get(0).<ObjectNode>deepCopy().retain("startSec","endSec"));
                item.set("kpIds",s.json.valueToTree(kpIds));
                result.add(item);
            }
        }
        return result;
    }
}
