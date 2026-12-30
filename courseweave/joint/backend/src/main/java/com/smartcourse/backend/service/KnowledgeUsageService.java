package com.smartcourse.backend.service;

import jakarta.persistence.EntityManager;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Build an inverted index with a bounded number of projection queries. Never select answers or student data. */
@Service
@Transactional(readOnly = true)
public class KnowledgeUsageService {
    private final EntityManager em;
    private final ClassAccess access;

    public KnowledgeUsageService(EntityManager em, ClassAccess access) {
        this.em = em;
        this.access = access;
    }

    public record Reference(long id, String title, String kind, Long classId) {}
    public record Counts(int questions, int resources, int tasks, int papers) {}
    public static final class Links {
        public final Set<Reference> questions = new LinkedHashSet<>();
        public final Set<Reference> resources = new LinkedHashSet<>();
        public final Set<Reference> tasks = new LinkedHashSet<>();
        public final Set<Reference> papers = new LinkedHashSet<>();
        public Counts counts() { return new Counts(questions.size(), resources.size(), tasks.size(), papers.size()); }
    }

    static Set<Long> ids(String raw) {
        return new LinkedHashSet<>(KnowledgeBindingService.parse(raw));
    }

    public boolean referenced(Long id) {
        // Global check including historical records. Do not disclose other teachers' counts.
        if (!em.createQuery("select k.id from QuestionKnowledge k where k.nodeId=:id")
                .setParameter("id",id).setMaxResults(1).getResultList().isEmpty()) return true;
        for (String type : List.of("LearningTask","CourseVideo","CourseResource","ExamPaperQuestion")) {
            var query = em.createQuery("select x.knowledgeNodeIdsJson from "+type+
                    " x where x.knowledgeNodeIdsJson is not null", String.class);
            try (var data = query.getResultStream()) {
                if (data.anyMatch(raw -> ids(raw).contains(id))) return true;
            }
        }
        return false;
    }

    private List<Object[]> owned(String fields, String entity, Long course, Long teacher) {
        String authorized = entity.equals("Question")
                ? "(x.createdBy=:teacher or (x.bankCode is not null and x.courseId=:course and x.classId is null))"
                : "x.createdBy=:teacher";
        return em.createQuery("select "+fields+" from "+entity+" x where (x.courseId=:course or " +
                "(x.courseId is null and x.classId is not null)) and " +
                authorized+" and x.deleted=false", Object[].class)
                .setParameter("course",course).setParameter("teacher",teacher).getResultList();
    }

    private static Reference ref(Object[] row, String kind) {
        String text = Objects.toString(row[1], "").replaceAll("<[^>]*>", " ").strip();
        return new Reference((Long)row[0], text.length() > 180 ? text.substring(0,180)+"…" : text,kind,(Long)row[2]);
    }

    public Map<Long, Links> lookup(Long courseId, Collection<Long> requested) {
        Long owner = access.teacherId();
        Map<Long,Links> result = new LinkedHashMap<>();
        requested.forEach(id -> result.put(id,new Links()));
        if (requested.isEmpty()) return result;
        Set<Long> classes = access.classIds();
        Map<Long,Reference> questions = new HashMap<>(), papers = new HashMap<>();
        for (var row : owned("x.id,x.stem,x.classId,x.status","Question",courseId,owner)) {
            if (!"DRAFT".equals(row[3]) && (row[2] == null || classes.contains(row[2])))
                questions.put((Long)row[0],ref(row,"QUESTION"));
        }
        for (var row : owned("x.id,x.paperTitle,x.classId,coalesce(x.status,x.generateType)","ExamPaper",courseId,owner)) {
            if (!"DRAFT".equals(row[3]) && (row[2] == null || classes.contains(row[2])))
                papers.put((Long)row[0],ref(row,"PAPER"));
        }
        Map<Long,Set<Long>> questionNodes = new HashMap<>(), paperNodes = new HashMap<>();
        if (!questions.isEmpty()) {
            for (var row : em.createQuery("select q.questionId,q.nodeId from QuestionKnowledge q " +
                    "where q.questionId in :qids and q.nodeId in :nodes",Object[].class)
                    .setParameter("qids",questions.keySet()).setParameter("nodes",requested).getResultList()) {
                questionNodes.computeIfAbsent((Long)row[0], key -> new HashSet<>()).add((Long)row[1]);
                result.get(row[1]).questions.add(questions.get(row[0]));
            }
        }
        if (!papers.isEmpty()) {
            for (var row : em.createQuery("select q.paperId,q.questionId,q.knowledgeNodeIdsJson from ExamPaperQuestion q" +
                    " where q.paperId in :papers",Object[].class).setParameter("papers",papers.keySet()).getResultList()) {
                var links = row[2] == null ? questionNodes.getOrDefault(row[1],Set.of()) : ids((String)row[2]);
                for (Long nid : links) if (result.containsKey(nid)) {
                    result.get(nid).papers.add(papers.get(row[0]));
                    paperNodes.computeIfAbsent((Long)row[0], k -> new HashSet<>()).add(nid);
                }
            }
        }
        if (classes.isEmpty()) return result;
        for (String entity : List.of("CourseResource","CourseVideo","LearningTask")) {
            boolean task = entity.equals("LearningTask"), video = entity.equals("CourseVideo");
            String title = task ? "taskTitle" : video ? "title" : "resourceTitle";
            String jpql = "select x.id,x."+title+",x.classId,x.knowledgeNodeIdsJson" + (task ? ",x.paperId" : "")+
                    " from "+entity+" x where x.deleted=false and x.classId in :classes and x."+
                    (task ? "creatorId=:owner and x.status<>'DRAFT'" : "uploaderId=:owner");
            for (var row : em.createQuery(jpql, Object[].class).setParameter("classes",classes)
                    .setParameter("owner",owner).getResultList()) {
                Set<Long> linked = ids((String)row[3]);
                if (task && row[4] != null) linked.addAll(paperNodes.getOrDefault(row[4],Set.of()));
                Reference item = ref(row,task ? "TASK" : video ? "VIDEO" : "RESOURCE");
                for (Long nid : linked) if (result.containsKey(nid)) {
                    Links bucket = result.get(nid);
                    (task ? bucket.tasks : bucket.resources).add(item);
                }
            }
        }
        return result;
    }
}
