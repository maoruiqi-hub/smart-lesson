package com.smartcourse.backend.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.*;
import com.smartcourse.backend.repository.CourseRepository;
import com.smartcourse.backend.repository.CourseChapterRepository;
import jakarta.persistence.EntityManager;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Order(0)
@Transactional(readOnly = true)
public class PythonCourseService implements ApplicationRunner {
    public static final String CODE = "PYTHON-DA-001";
    public static final String NAME = "Python编程与数据分析基础";
    private static final List<String> DEFAULTS = List.of(
            "第1章 Python概述与开发环境",
            "第2章 变量与基础数据类型",
            "第3章 运算符与控制结构",
            "第4章 Python容器",
            "第5章 函数与模块",
            "第6章 文件操作与异常处理",
            "第7章 面向对象基础",
            "第8章 NumPy数值计算",
            "第9章 Pandas数据分析",
            "第10章 数据清洗与预处理",
            "第11章 数据可视化",
            "第12章 综合数据分析实践");
    private static final ObjectMapper JSON = new ObjectMapper();
    private final CourseRepository courses;
    private final CourseChapterRepository chapters;
    private final EntityManager em;
    private final Set<String> editors;

    public PythonCourseService(CourseRepository courses, CourseChapterRepository chapters, EntityManager em,
            @Value("${smart-course.catalog-editors:}") String editorIds) {
        this.courses = courses;
        this.chapters = chapters;
        this.em = em;
        this.editors = Arrays.stream(editorIds.split(",")).map(String::trim).collect(Collectors.toSet());
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (courses.findByCourseCodeAndDeletedFalse(CODE).isPresent()) {
            current(); // Do not silently re-enable a disabled or archived course.
            return;
        }
        if (!em.createQuery("select t.id from TeachingClass t where t.courseId is null and t.deleted=false")
                .setMaxResults(1).getResultList().isEmpty())
            throw new IllegalStateException("检测到历史教学班，请先完成 TASK-01 课程及章节迁移");
        Course course = new Course();
        course.setCourseCode(CODE);
        course.setCourseName(NAME);
        course.setStatus("ACTIVE");
        course.setRevision(0L);
        courses.saveAndFlush(course);
        for (int i = 0; i < DEFAULTS.size(); i++) {
            CourseChapter chapter = new CourseChapter();
            chapter.setCourseId(course.getId());
            chapter.setTitle(DEFAULTS.get(i));
            chapter.setCode("PY-" + (i + 1));
            chapter.setNodeType("章");
            chapter.setSortOrder(i);
            chapter.setPublished(true);
            chapters.save(chapter);
        }
    }

    private Course current() {
        return courses.findByCourseCodeAndDeletedFalse(CODE).filter(c -> "ACTIVE".equals(c.getStatus()))
                .orElseThrow(() -> new BusinessException(409, "正式课程尚未启用，请检查课程迁移"));
    }

    public Long courseId() { return current().getId(); }
    public boolean active(TeachingClass tc) {
        return tc != null && !Boolean.TRUE.equals(tc.getDeleted()) && tc.getCourseId() != null
                && tc.getCourseId().equals(courseId());
    }
    public boolean chapterPublished(Long id) {
        if (id == null) return true;
        Long cid = courseId();
        return chapters.findById(id).filter(n -> cid.equals(n.getCourseId()) &&
                !Boolean.TRUE.equals(n.getDeleted()) && n.getPublished() &&
                (n.getParentId() == null || chapters.findById(n.getParentId())
                        .filter(p -> cid.equals(p.getCourseId()) && !Boolean.TRUE.equals(p.getDeleted())
                                && p.getPublished()).isPresent())).isPresent();
    }
    public boolean chapterExists(Long id) {
        return id != null && chapters.existsByCourseIdAndIdAndDeletedFalse(courseId(), id);
    }
    public boolean canEdit(Long teacher) { return teacher != null && editors.contains(teacher.toString()); }
    public void requireEditor(Long teacher) {
        if (!canEdit(teacher)) throw new BusinessException(403, "仅课程维护教师可修改公共课程内容");
    }

    private Map<String,Object> decode(String text) {
        if (text == null || text.isBlank()) return new LinkedHashMap<>();
        try {
            // H2 and some legacy imports store a JSON object inside a JSON string.
            if (text.stripLeading().startsWith("\"")) text = JSON.readValue(text, String.class);
            return JSON.readValue(text, new TypeReference<LinkedHashMap<String,Object>>() {});
        }
        catch (Exception e) { throw new BusinessException(409,"课程资料格式异常，请核对迁移数据"); }
    }
    public String encode(Object value) {
        try { return JSON.writeValueAsString(value); }
        catch (Exception e) { throw new BusinessException(400, "课程资料格式错误"); }
    }

    private List<CourseChapter> catalog(Course course) {
        return chapters.findByCourseIdAndDeletedFalseOrderBySortOrderAscIdAsc(course.getId());
    }
    private Map<String,Object> view(TeachingClass tc, boolean student) {
        Course course = current();
        if (tc != null && !course.getId().equals(tc.getCourseId())) throw new BusinessException(404,"非当前课程教学班");
        Map<String,Object> info = tc == null ? new LinkedHashMap<>() : decode(tc.getCourseInfoJson());
        for (String key : List.of("department","credit","hours","examType","textbook","prerequisite",
                "courseDescription","objectives","coverUrl","catalogNodes")) info.remove(key);
        info.putAll(decode(course.getDetailsJson()));
        info.put("courseName", course.getCourseName());
        info.put("courseCode", course.getCourseCode());
        info.put("courseId", course.getId());
        info.put("revision", course.getRevision());
        if (!student) info.put("knowledgeVersion", course.getKnowledgeVersion());
        List<CourseChapter> nodes = catalog(course);
        Set<Long> published = nodes.stream().filter(CourseChapter::getPublished).map(CourseChapter::getId).collect(Collectors.toSet());
        info.put("catalogNodes", nodes.stream()
                .filter(n -> !student || n.getPublished() && (n.getParentId() == null || published.contains(n.getParentId())))
                .map(n -> {
                    Map<String,Object> item = new LinkedHashMap<>();
                    item.put("id",n.getId());
                    item.put("courseId",course.getId());
                    item.put("parentId",n.getParentId());
                    item.put("title",n.getTitle());
                    item.put("nodeType",n.getNodeType());
                    item.put("code",n.getCode());
                    item.put("published",n.getPublished());
                    item.put("sortOrder",n.getSortOrder());
                    return item;
                }).toList());
        return info;
    }

    public Map<String,Object> courseInfo(TeachingClass tc) { return view(tc,false); }
    public Map<String,Object> studentCourseInfo(TeachingClass tc) { return view(tc,true); }
    public String courseInfoJson(TeachingClass tc) { return encode(courseInfo(tc)); }

    public Map<String,Object> describe(Long teacher) {
        Map<String,Object> data = view(null,teacher == null);
        data.put("id",data.get("courseId"));
        data.put("canEdit",canEdit(teacher));
        return data;
    }

    private Course lock(Long revision, Long teacher) {
        requireEditor(teacher);
        Course course = courses.lockByCode(CODE).filter(c -> "ACTIVE".equals(c.getStatus())).orElseThrow();
        if (!course.getRevision().equals(revision)) throw new BusinessException(409,"课程已更新，请刷新页面再编辑");
        course.setRevision(revision + 1);
        return course;
    }

    public record Details(Long revision, String courseDescription, String objectives, String department,
            Double credit, Integer hours, String examType, String prerequisite, String textbook, String coverUrl) {}
    @Transactional
    public Map<String,Object> update(Details form, Long teacher) {
        Course course = lock(form.revision(),teacher);
        if (form.credit() != null && form.credit() < 0 || form.hours() != null && form.hours() < 0)
            throw new BusinessException(400,"学时和学分不能为负数");
        Map<String,Object> fields = decode(encode(form));
        fields.remove("revision");
        course.setDetailsJson(encode(fields));
        return describe(teacher);
    }

    public record Entry(Long id, Long parentId, String title, String nodeType, String code, boolean published, List<String> knowledgePoints) {}
    public record Catalog(Long revision, List<Entry> nodes) {}

    // Negative IDs exist only within a submitted draft. All persistent IDs come from MySQL.
    @Transactional
    public Map<String,Object> replace(Catalog form, Long teacher) {
        Course course = lock(form.revision(),teacher);
        if (form.nodes() == null) throw new BusinessException(400,"目录不能为空");
        Map<Long, CourseChapter> old = catalog(course).stream().collect(Collectors.toMap(CourseChapter::getId,n -> n));
        Map<Long, CourseChapter> saved = new HashMap<>();
        Set<Long> ids = new HashSet<>();
        int order = 0;
        for (Entry e : form.nodes()) {
            if (e.id() == null || e.id() == 0 || !ids.add(e.id()) || e.title() == null || e.title().isBlank()
                    || e.title().length()>255 || e.code()!=null && e.code().length()>80)
                throw new BusinessException(400,"章节标识、名称或编码无效");
            CourseChapter chapter = e.id() < 0 ? new CourseChapter() : old.remove(e.id());
            if (chapter == null) throw new BusinessException(409,"章节不存在或已删除");
            chapter.setCourseId(course.getId());
            chapter.setTitle(e.title().trim());
            chapter.setCode(e.code());
            chapter.setNodeType(e.parentId() == null ? "章" : "节");
            chapter.setPublished(e.published());
            chapter.setSortOrder(order++);
            saved.put(e.id(), chapters.save(chapter));
            if (e.id() < 0 && e.knowledgePoints() != null) {
                Set<String> unique = new HashSet<>();
                for (String point : new LinkedHashSet<>(e.knowledgePoints())) {
                    if (point == null || point.isBlank()) continue;
                    if (point.length() > 128) throw new BusinessException(400, "知识点名称过长");
                    if (!unique.add(KnowledgeGraphService.normalized(point))) continue;
                    KnowledgeNode node = new KnowledgeNode();
                    node.setCourseId(course.getId());
                    node.setCatalogNodeId(chapter.getId());
                    node.setNodeName(point.trim());
                    node.setSourceType("MANUAL");
                    node.setStatus("CONFIRMED");
                    node.setLevel(1);
                    node.setDifficulty("基础");
                    em.persist(node);
                    node.setNodeCode("PY-CATALOG-" + node.getId());
                }
            }
        }
        for (Entry e : form.nodes()) {
            CourseChapter parent = saved.get(e.parentId());
            if (e.parentId()!=null && (parent==null || !"章".equals(parent.getNodeType())))
                throw new BusinessException(400,"小节必须归属于有效章节");
            saved.get(e.id()).setParentId(parent==null ? null : parent.getId());
        }
        for (CourseChapter removed : old.values()) {
            for (String entity : List.of("LearningTask","CourseResource","Question","KnowledgeNode")) {
                if (!em.createQuery("select e.id from " + entity + " e where e.catalogNodeId=:id and e.deleted=false")
                        .setParameter("id",removed.getId()).setMaxResults(1).getResultList().isEmpty())
                    throw new BusinessException(409,"章节已有关联，请先移除关联或取消发布");
            }
            removed.setDeleted(true);
        }
        em.flush();
        return describe(teacher);
    }
}
