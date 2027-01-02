package com.smartcourse.backend.service;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.type.TypeReference;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.*;
import com.smartcourse.backend.repository.*;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static com.smartcourse.backend.service.MasteryMath.*;

@Service
@Transactional(readOnly = true)
public class KnowledgeMasteryService {
    private final ClassAccess access;
    private final EntityManager em;
    private final LearningTaskRepository tasks;
    private final GradeItemRepository grades;
    private final ExamPublicationRepository publications;
    private final ExamAttemptRepository attempts;
    private final CourseChapterRepository chapters;
    private final KnowledgeNodeRepository nodes;
    private final KnowledgeEdgeRepository edges;
    private final CourseResourceRepository resources;

    public KnowledgeMasteryService(ClassAccess access, EntityManager em, LearningTaskRepository tasks,
            GradeItemRepository grades, ExamPublicationRepository publications, ExamAttemptRepository attempts,
            CourseChapterRepository chapters, KnowledgeNodeRepository nodes, KnowledgeEdgeRepository edges,
            CourseResourceRepository resources) {
        this.access = access;
        this.em = em;
        this.tasks = tasks;
        this.grades = grades;
        this.publications = publications;
        this.attempts = attempts;
        this.chapters = chapters;
        this.nodes = nodes;
        this.edges = edges;
        this.resources = resources;
    }

    public record Scope(Long classId, Long studentId, Long taskId) {}
    public record Student(Long id, String name, String number) {}
    public record Assessment(Long id, String title) {}
    public record Metric(long id, String name, long chapterId, String chapter, String code, int linked,
                         Statistics stats, String advice, boolean singleTaskAlert, int distinctQuestions,
                         int sharedQuestions, List<String> sameEvidence) {
        public Metric(long id,String name,long chapterId,String chapter,String code,int linked,Statistics stats,String advice){
            this(id,name,chapterId,chapter,code,linked,stats,advice,false,stats.questionCount(),0,List.of());
        }
    }
    public record Edge(Long id, Long sourceNodeId, Long targetNodeId, String relationType) {}
    public record Dashboard(Long classId, String className, Long courseId, boolean individual, List<Student> students,
                            List<Assessment> tasks, List<Metric> chapters, List<Metric> nodes, List<Edge> edges,
                            int omitted, int unlinked) {}
    public record WeakPoint(long nodeId, String name, BigDecimal average, int valid, int weakCount, boolean small) {}
    public record WeaknessAnalysis(Long classId, String className, int assessedCount, List<WeakPoint> weakPoints) {}
    public record Row(Student student, Map<Long,Cell> cells) {}
    public record Matrix(int page, int pageSize, int total, List<Long> nodeIds, List<Row> rows) {}
    public record Link(long id, String name, String questionType, String difficulty, String optionsJson,
                       BigDecimal questionScore, String answerJson, String analysis) {}
    public record Resource(Long id, String title, String url, String type) {}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Tested(long taskId, String task, long questionId, String stem, Statistics stats,
                         String questionType, String difficulty, String optionsJson,
                         BigDecimal questionScore, String answerJson, String analysis) {}
    public record Answer(long taskId, String task, long attemptId, long questionId, String stem, String optionsJson,
                         String answer, String comment, BigDecimal score, BigDecimal full,
                         LocalDateTime time, String evidence) {}
    public record Detail(Metric node, String description, List<Link> relatedQuestions, List<Resource> resources,
                         List<Row> students, List<Tested> questions, List<Answer> answers) {}
    private record PaperIndex(int revision, Map<Long, ExamMarking.Item> items) {
        // A damaged publication must never be mistaken for a legacy task with no publication row.
        static final PaperIndex INVALID = new PaperIndex(-1, Map.of());
    }

    // All accumulators are scoped to this request. A grade correction changes the next read immediately.
    private static final class Index {
        final TeachingClass group;
        final boolean individual;
        final List<Student> roster;
        final Map<Long,CourseChapter> roots = new LinkedHashMap<>();
        final Map<Long,Long> chapterOf = new LinkedHashMap<>();
        final Map<Long,KnowledgeNode> topics = new LinkedHashMap<>();
        final Map<Long,LearningTask> exams = new LinkedHashMap<>();
        final Map<Long,Bucket> perNode = new LinkedHashMap<>(), perChapter = new LinkedHashMap<>();
        final Map<Key,Bucket> perQuestion = new LinkedHashMap<>();
        final Map<Long,Set<Key>> tested=new HashMap<>();
        final Set<Key> shared=new HashSet<>();
        final Map<Key,String> stems = new LinkedHashMap<>();
        final Map<Key,ExamMarking.Item> snapshots = new HashMap<>();
        final Map<Long,Integer> links = new HashMap<>();
        final List<Answer> answers = new ArrayList<>();
        final Long drill;
        int omitted, unlinked;

        Index(TeachingClass group, boolean individual, List<Student> roster, Long drill) {
            this.group = group;
            this.individual = individual;
            this.roster = roster;
            this.drill = drill;
        }

        Metric metric(long id, boolean chapter) {
            var topic = topics.get(id);
            var heading = roots.get(chapter ? id : chapterOf.get(id));
            var bucket = (chapter ? perChapter : perNode).get(id);
            var s = bucket.summary(roster.size(), individual);
            String name = chapter ? heading.getTitle() : topic.getNodeName();
            var keys=tested.getOrDefault(id,Set.of());
            int distinct=chapter?s.questionCount():(int)keys.stream().map(Key::questionId).distinct().count();
            int sharedCount=chapter?0:(int)keys.stream().filter(shared::contains).count();
            var peers=sharedCount==0?List.<String>of():tested.entrySet().stream()
                .filter(e->e.getKey()!=id && keys.equals(e.getValue()))
                .map(e->topics.get(e.getKey()).getNodeName()).sorted().toList();
            boolean alert=!individual && !chapter && s.taskCount()==1 && s.valid()>=3 && s.valid()*2>=s.total()
                && s.rate()!=null && s.rate().compareTo(BigDecimal.valueOf(60))<0;
            String advice;
            if (s.valid() == 0) advice = "暂无有效作答记录";
            else if (alert) advice="单次失分提醒，覆盖 "+s.valid()+"/"+s.total()+" 人。请用新题核对，不能据此判断长期掌握。";
            else if (s.small()) advice = "仅有 " + s.taskCount() + " 次考核、" + s.valid() + " 人的记录，样本较少。";
            else if (individual && s.weak()) advice = name + " 共 " + s.questionCount() + " 题，得分 "
                    + s.score().stripTrailingZeros().toPlainString() + "/" + s.full().stripTrailingZeros().toPlainString()
                    + "，建议先复习相关错题，再练习同类题。";
            else if (individual) advice = "已考查 " + s.questionCount() + " 道题。";
            else advice = "有 " + s.weakCount() + " 人得分率低于 60%，有效样本 " + s.valid() + " 人。"
                        + (s.weak() ? "建议结合失分题目安排针对性练习。" : "");
            if(distinct<s.questionCount())advice+=" 共 "+s.questionCount()+" 题次，按题号去重为 "+distinct+" 题，重复作答不等于独立新题。";
            if(!chapter && keys.stream().filter(k->stems.get(k)!=null&&!stems.get(k).isBlank())
                .collect(Collectors.groupingBy(k->stems.get(k).strip().replaceAll("(?U)\\s+"," "),
                    Collectors.mapping(Key::questionId,Collectors.toSet()))).values().stream().anyMatch(ids->ids.size()>1))
                advice+=" 存在题号不同但题干相同的题目，需核对选项和条件，不能视作独立验证。";
            if(sharedCount>0)advice+=" "+sharedCount+" 题次关联多个知识点。"+(peers.isEmpty()?"":"与「"+String.join("、",peers)+"」考题完全相同。")+"请用单点题区分错因。";
            return new Metric(id, name, heading.getId(), heading.getTitle(),
                    chapter ? heading.getCode() : topic.getNodeCode(), chapter ? 0 : links.getOrDefault(id,0),s,advice,alert,distinct,sharedCount,peers);
        }

        List<Metric> metrics(boolean chapter) {
            return (chapter ? perChapter : perNode).keySet().stream().map(id -> metric(id,chapter)).toList();
        }

        List<Long> nodeIds(Long chapterId) {
            if (chapterId != null && !roots.containsKey(chapterId))
                throw new BusinessException(400,"无效的课程章节");
            return topics.keySet().stream().filter(n -> chapterId == null || chapterId.equals(chapterOf.get(n))).toList();
        }

        Row row(Student learner, List<Long> ids) {
            Map<Long,Cell> cells = new LinkedHashMap<>();
            for (Long id : ids) {
                Cell value = perNode.get(id).cell(learner.id());
                if (value != null) cells.put(id, value);
            }
            return new Row(learner,cells);
        }

        Tested tested(Key key, Bucket bucket) {
            String task = exams.get(key.taskId()).getTaskTitle();
            var stats = bucket.summary(roster.size(),individual);
            // Never fill gaps in historical snapshots with the current bank answer.
            var q = snapshots.get(key);
            return new Tested(key.taskId(),task,key.questionId(),stems.get(key),stats,
                    q == null ? null : q.questionType(), q == null ? null : q.difficulty(),
                    q == null ? null : q.optionsJson(), q == null ? null : q.questionScore(),
                    q == null ? null : q.answerJson(), q == null ? null : q.analysis());
        }

        void add(LearningTask task, ExamAttempt attempt, ExamMarking.Result answer, ExamMarking.Item item) {
            Key key = new Key(task.getId(), answer.questionId());
            var value = new Observation(attempt.getStudentId(), key, answer.score(), answer.maxScore(), attempt.getSubmittedAt());
            List<Long> ids = item != null ? item.knowledgeNodeIds() : answer.knowledgeNodeIds();
            if (ids == null || ids.stream().noneMatch(topics::containsKey)) {
                unlinked++;
                return;
            }
            // Each node receives the full evidence. Chapter buckets independently deduplicate by (task, question).
            for (var id : new LinkedHashSet<>(ids)) if (topics.containsKey(id)) {
                tested.computeIfAbsent(id,k->new LinkedHashSet<>()).add(key);
                if(ids.stream().distinct().count()>1)shared.add(key);
                perNode.get(id).add(value);
                perChapter.get(chapterOf.get(id)).add(value);
            }
            if(item!=null && item.stem()!=null)stems.putIfAbsent(key,item.stem());
            if (drill != null && ids.contains(drill)) {
                String stem = item == null ? "历史题目 #" + answer.questionId() + "（无题面快照）" : item.stem();
                perQuestion.computeIfAbsent(key,k -> new Bucket()).add(value);
                stems.put(key,stem);
                if (!individual && item != null) snapshots.put(key,item);
                if (individual) answers.add(new Answer(task.getId(),task.getTaskTitle(),attempt.getId(),
                        answer.questionId(), stem, item == null ? null : item.optionsJson(), answer.answer(),
                        answer.comment(), answer.score(),answer.maxScore(),attempt.getSubmittedAt(),
                        item == null ? "GRADED_RESULT" : "PUBLICATION"));
            }
        }
    }

    private List<Student> roster(Long classId, Long selected) {
        var query = em.createQuery("""
            select distinct u.id,u.realName,coalesce(p.studentNo,u.username) from ClassStudent c
            join User u on u.id = c.studentId and u.deleted=false
            left join StudentProfile p on p.userId=u.id and p.deleted=false
            where c.classId=:cid and c.deleted=false and c.status='ACTIVE'
            """ + (selected == null ? "" : " and u.id=:student"),Object[].class).setParameter("cid",classId);
        if (selected != null) query.setParameter("student",selected);
        List<Student> result = query.getResultList().stream()
                .map(v -> new Student((Long)v[0], Objects.toString(v[1],""), Objects.toString(v[2],"")))
                .sorted(Comparator.comparing(Student::number).thenComparing(Student::id)).toList();
        if (selected != null && result.isEmpty()) throw ClassAccess.denied();
        return result;
    }

    private void catalog(Index index) {
        Long course = index.group.getCourseId();
        boolean student = !access.isTeacher();
        var catalog = chapters.findByCourseIdAndDeletedFalseOrderBySortOrderAscIdAsc(course).stream()
                .filter(c -> !student || Boolean.TRUE.equals(c.getPublished())).toList();
        Map<Long,Long> sections = new HashMap<>();
        for (CourseChapter c : catalog) {
            if (c.getParentId() == null) {
                index.roots.put(c.getId(), c);
                index.perChapter.put(c.getId(), new Bucket());
            }
            sections.put(c.getId(),c.getParentId() == null ? c.getId() : c.getParentId());
        }
        nodes.findByCourseIdAndDeletedFalse(course).stream()
                .filter(n -> "CONFIRMED".equals(n.getStatus()) && index.roots.containsKey(sections.get(n.getCatalogNodeId())))
                .sorted(Comparator.comparing((KnowledgeNode n) -> Objects.toString(n.getNodeCode(),""))
                        .thenComparing(KnowledgeNode::getId)).forEach(n -> {
                    index.topics.put(n.getId(),n);
                    index.perNode.put(n.getId(),new Bucket());
                    index.chapterOf.put(n.getId(),sections.get(n.getCatalogNodeId()));
                });
        if (index.drill != null && !index.topics.containsKey(index.drill))
            throw new BusinessException(404,"知识点不存在或不可见");
    }

    private Map<Long,PaperIndex> versions(Index index, Set<Long> taskIds) {
        Map<Long,PaperIndex> result = new HashMap<>();
        for (ExamPublication row : publications.findAllById(taskIds)) {
            result.put(row.getTaskId(),PaperIndex.INVALID);
            LearningTask task = index.exams.get(row.getTaskId());
            if (task == null || !index.group.getId().equals(row.getClassId())
                    || !Objects.equals(task.getPaperId(),row.getPaperId())) continue;
            try {
                var paper = ExamMarking.decode(row.snapshot(), new TypeReference<ExamMarking.Paper>() {});
                if (!row.getPaperId().equals(paper.id()) || paper.revision() != row.getRevision()
                        || paper.questions() == null || paper.questions().size() != row.getQuestionCount()) continue;
                Map<Long,ExamMarking.Item> items = new LinkedHashMap<>();
                for (var q : paper.questions()) if (q != null && q.id() != null) items.put(q.id(),q);
                if (items.size() == paper.questions().size()) result.put(task.getId(), new PaperIndex(paper.revision(),items));
            } catch (BusinessException invalid) {
                // An unreadable historical publication cannot be reconstructed from the mutable question bank.
            }
        }
        return result;
    }

    private static boolean equal(BigDecimal a, BigDecimal b) {
        return a != null && b != null && a.compareTo(b) == 0;
    }

    // Validate the entire attempt before collecting any evidence, so partial marking never skews the analysis.
    private boolean collect(Index idx, GradeItem grade, ExamAttempt attempt, PaperIndex paper) {
        LearningTask task = idx.exams.get(grade.getTaskId());
        if (paper == PaperIndex.INVALID || attempt == null || !"GRADED".equals(attempt.getStatus()) || attempt.getSubmittedAt() == null
                || !grade.getStudentId().equals(attempt.getStudentId()) || !grade.getTaskId().equals(attempt.getTaskId())
                || task.getPaperId() == null || !task.getPaperId().equals(attempt.getPaperId())
                || !equal(attempt.getTotalScore(),grade.getScore())) return false;
        List<ExamMarking.Result> answers;
        try {
            answers = ExamMarking.decode(attempt.getAnswerJson(), new TypeReference<List<ExamMarking.Result>>() {});
        } catch (BusinessException invalid) { return false; }
        if (answers.isEmpty() || (paper != null && paper.items().size() != answers.size())) return false;
        Set<Long> questions = new HashSet<>();
        BigDecimal score = BigDecimal.ZERO, full = BigDecimal.ZERO;
        for (var answer : answers) {
            if (answer == null || answer.questionId() == null || !questions.add(answer.questionId())
                    || !"GRADED".equals(answer.gradingStatus()) || answer.maxScore() == null || answer.score() == null
                    || answer.maxScore().signum() <= 0 || answer.score().signum() < 0
                    || answer.score().compareTo(answer.maxScore()) > 0) return false;
            if (paper != null) {
                var item = paper.items().get(answer.questionId());
                if (item == null || answer.paperRevision() != paper.revision()
                        || !equal(item.questionScore(),answer.maxScore())) return false;
            }
            full = full.add(answer.maxScore());
            score = score.add(answer.score());
        }
        if (!equal(full,grade.getTotalScore()) || !equal(score,grade.getScore())) return false;
        for (var answer : answers) idx.add(task,attempt,answer,paper == null ? null : paper.items().get(answer.questionId()));
        return true;
    }

    private Index build(Scope scope, Long drill) {
        Long classId = scope.classId();
        TeachingClass group = access.read(classId);
        Long studentId = access.isTeacher() ? scope.studentId() : access.self(scope.studentId());
        Index idx = new Index(group,studentId != null,roster(classId,studentId),drill);
        catalog(idx);
        List<LearningTask> allTasks = tasks.findByClassIdAndDeletedFalse(classId);
        for (LearningTask t : allTasks) {
            if (!GradeSource.published(t) || !"EXAM".equals(t.getTaskType())
                    || (t.getScoreComponent() != null && t.getScoreComponent().isBlank())) continue;
            idx.exams.put(t.getId(), t);
        }
        if (scope.taskId() != null && !idx.exams.containsKey(scope.taskId()))
            throw new BusinessException(404,"所选考试尚未发布成绩、不计分或不可见");
        if (idx.exams.isEmpty() || idx.roster.isEmpty()) return idx;

        var items = studentId == null ? grades.findByClassId(classId) : grades.findByClassIdAndStudentId(classId,studentId);
        Set<Long> enrolled = idx.roster.stream().map(Student::id).collect(Collectors.toSet());
        var valid = GradeSource.official(items,allTasks,classId).stream()
                .filter(g -> idx.exams.containsKey(g.getTaskId()) && enrolled.contains(g.getStudentId()))
                .filter(g -> g.getOutcome() == null || "SCORED".equals(g.getOutcome()))
                .filter(g -> scope.taskId() == null || scope.taskId().equals(g.getTaskId())).toList();
        if (valid.isEmpty()) return idx;

        var used = valid.stream().map(GradeItem::getTaskId).collect(Collectors.toSet());
        var versions = versions(idx,used);
        var ids = valid.stream().map(GradeItem::getSourceId).filter(Objects::nonNull).distinct().toList();
        var submissions = attempts.findAllById(ids).stream().collect(Collectors.toMap(ExamAttempt::getId,Function.identity()));
        for (var grade : valid) {
            if (!collect(idx,grade,submissions.get(grade.getSourceId()),versions.get(grade.getTaskId()))) idx.omitted++;
        }
        return idx;
    }

    private static final String BANK_QUERY = """
        from QuestionKnowledge k join Question q on q.id=k.questionId
        where q.deleted=false and q.status='PUBLISHED' and
        ((q.courseId=:course and q.bankCode is not null and q.classId is null)
         or (q.createdBy=:teacher and (q.classId=:cid or q.classId is null)
             and (q.courseId=:course or (q.courseId is null and q.classId=:cid))))
        """;

    private List<Object[]> bank(Index index, String select, String clause) {
        if (index.individual || !access.isTeacher()) return List.of();
        var query = em.createQuery(select + BANK_QUERY + clause,Object[].class)
                .setParameter("teacher",access.teacherId())
                .setParameter("cid",index.group.getId()).setParameter("course",index.group.getCourseId());
        if (index.drill != null) query.setParameter("node",index.drill);
        return query.getResultList();
    }

    public Dashboard dashboard(Scope scope) {
        Index idx = build(scope,null);
        for (Object[] row : bank(idx,"select k.nodeId, count(distinct q.id) "," group by k.nodeId")) {
            idx.links.put((Long)row[0],((Number)row[1]).intValue());
        }
        List<Edge> relations = idx.topics.isEmpty() ? List.of() : edges.findBySourceNodeIdInAndDeletedFalse(idx.topics.keySet()).stream()
                .filter(e -> idx.topics.containsKey(e.getTargetNodeId()))
                .map(e -> new Edge(e.getId(),e.getSourceNodeId(),e.getTargetNodeId(),e.getRelationType())).toList();
        return new Dashboard(scope.classId(),idx.group.getClassName(),idx.group.getCourseId(),idx.individual,idx.roster,
                idx.exams.values().stream().sorted(Comparator.comparing(LearningTask::getId).reversed())
                        .map(t -> new Assessment(t.getId(),t.getTaskTitle())).toList(),
                idx.metrics(true),idx.metrics(false),relations,idx.omitted,idx.unlinked);
    }

    /** Small samples are tentative suggestions for the teacher, ranked after confirmed weak points. */
    public WeaknessAnalysis paperWeaknesses(Long classId) {
        access.teacherId();
        Index idx = build(new Scope(classId, null, null), null);
        int assessed = 0;
        List<WeakPoint> points = new ArrayList<>();
        for (var entry : idx.perNode.entrySet()) {
            Statistics stats = entry.getValue().summary(idx.roster.size(), false);
            if (stats.valid() == 0) continue;
            assessed++;
            if (!meetsWeakThreshold(stats.level(), stats.weakCount(), stats.valid())) continue;
            long id = entry.getKey();
            points.add(new WeakPoint(id, idx.topics.get(id).getNodeName(), stats.average(),
                    stats.valid(), stats.weakCount(), stats.small()));
        }
        points.sort(Comparator.comparing(WeakPoint::small).thenComparing(WeakPoint::average)
                .thenComparingLong(WeakPoint::nodeId));
        return new WeaknessAnalysis(classId, idx.group.getClassName(), assessed, List.copyOf(points));
    }

    private static List<Student> filter(List<Student> students, String keyword) {
        if (keyword == null || keyword.isBlank()) return students;
        String term = keyword.strip().toLowerCase(Locale.ROOT);
        return students.stream().filter(t -> t.name().toLowerCase(Locale.ROOT).contains(term)
                || t.number().toLowerCase(Locale.ROOT).contains(term)).toList();
    }

    public Matrix matrix(Scope scope, Long chapterId, String keyword, int page, int size) {
        access.teacherId();
        if (page < 1 || size < 1 || size > 100) throw new BusinessException(400,"页码从 1 开始，每页 1 至 100 人");
        Index idx = build(scope,null);
        List<Long> ids = idx.nodeIds(chapterId);
        var students = filter(idx.roster,keyword);
        return new Matrix(page,size,students.size(),ids,
                students.stream().skip((long)(page-1)*size).limit(size).map(s -> idx.row(s,ids)).toList());
    }

    public Detail detail(Scope scope, Long nodeId) {
        Index idx = build(scope,nodeId);
        var links = bank(idx,"select q.id,q.stem,q.questionType,q.difficulty,q.optionsJson,q.score,q.answerJson,q.analysis ",
                " and k.nodeId=:node order by q.id").stream()
                .map(r -> new Link((Long)r[0], (String)r[1], (String)r[2], (String)r[3],
                        (String)r[4], (BigDecimal)r[5], (String)r[6], (String)r[7])).toList();
        idx.links.put(nodeId,links.size());
        List<Resource> materials = resources.findByClassIdAndDeletedFalse(scope.classId()).stream()
                .filter(r -> KnowledgeBindingService.parse(r.getKnowledgeNodeIdsJson()).contains(nodeId))
                .filter(r -> access.isTeacher() || r.getCatalogNodeId() == null || idx.roots.containsKey(r.getCatalogNodeId())
                        || idx.topics.values().stream().anyMatch(n -> n.getCatalogNodeId().equals(r.getCatalogNodeId())))
                .map(r -> new Resource(r.getId(), r.getResourceTitle(),r.getFileUrl(),r.getResourceType())).toList();
        List<Tested> questions = idx.perQuestion.entrySet().stream()
                .map(e -> idx.tested(e.getKey(),e.getValue())).toList();
        idx.answers.sort(Comparator.comparing(Answer::time).reversed().thenComparing(Answer::questionId));
        return new Detail(idx.metric(nodeId,false), idx.topics.get(nodeId).getDescription(),links,materials,
                idx.roster.stream().map(s -> idx.row(s,List.of(nodeId))).toList(),questions,idx.answers);
    }

    public record Export(String className, List<Metric> metrics, List<Row> rows) {}

    public Export export(Scope scope, Long chapterId, String keyword, boolean byChapter) {
        access.teacherId();
        Index idx = build(scope,null);
        List<Long> nodeIds = idx.nodeIds(chapterId);
        var ids = byChapter ? idx.roots.keySet().stream().filter(c -> chapterId == null || c.equals(chapterId)).toList() : nodeIds;
        var buckets = byChapter ? idx.perChapter : idx.perNode;
        var students = filter(idx.roster,keyword);
        var rows = students.stream().map(s -> {
            Map<Long,Cell> cells = new LinkedHashMap<>();
            for (long id : ids) {
                var value = buckets.get(id).cell(s.id());
                if (value != null) cells.put(id,value);
            }
            return new Row(s,cells);
        }).toList();
        return new Export(idx.group.getClassName(),ids.stream().map(id -> idx.metric(id,byChapter)).toList(),rows);
    }
}
