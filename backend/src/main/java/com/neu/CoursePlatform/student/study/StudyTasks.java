package com.neu.CoursePlatform.student.study;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.neu.CoursePlatform.entity.*;
import com.neu.CoursePlatform.service.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import static com.neu.CoursePlatform.student.study.StudySupport.*;

@Service
@RequiredArgsConstructor
@Slf4j
class StudyTasks {
    private final StudySupport s;
    private final CurriculumGateway gateway;
    private final TaskAssignmentService assignments;
    private final TaskSubmissionService submissions;
    private final LearningTaskService tasks;
    private final TaskQuestionService paper;
    private final QuestionService questions;

    static final Comparator<TaskSubmission> ORDER = Comparator
            .comparing(TaskSubmission::getAttemptNumber,Comparator.nullsFirst(Integer::compareTo))
            .thenComparing(TaskSubmission::getSubmitTime,Comparator.nullsFirst(LocalDateTime::compareTo))
            .thenComparing(TaskSubmission::getSubmissionId,Comparator.nullsFirst(String::compareTo)).reversed();

    double ratio(String course) {
        return s.db.queryForList("select video_ratio from t62_study_policy where course_code=?",Double.class,course)
                .stream().findFirst().orElse(0.9);
    }

    private Map<String,ObjectNode> bindings(String course) {
        Map<String,ObjectNode> result=new HashMap<>();
        s.db.query("select * from t62_study_binding where course_code=?",rs->{
            result.put(rs.getString("task_no"),s.obj().put("kind",rs.getString("kind")).put("id",rs.getString("resource_id")));
        },course);
        return result;
    }

    static boolean video(String type) { return "video".equals(type) || "视频观看".equals(type); }
    static boolean automatic(String type) {
        return video(type) || "reading".equals(type) || "PPT阅读".equals(type) || "阅读".equals(type);
    }
    static boolean open(LearningTask task,LocalDateTime now) {
        return "published".equals(task.getStatus()) && (task.getDeadline()==null || !now.isAfter(task.getDeadline())
                || Integer.valueOf(1).equals(task.getAllowLate()));
    }

    ArrayNode list(String student,String course,Set<String> known) {
        return list(student,course,known,null);
    }

    private ArrayNode list(String student,String course,Set<String> known,String detailTaskNo) {
        var active=assignments.listAssignedTasks(student,course,null,null,null);
        var byTask=submissions.listByStudentNoAndCourse(student,course).stream()
                .sorted(ORDER).collect(Collectors.groupingBy(TaskSubmission::getTaskNo));
        var done=new HashSet<>(s.db.queryForList("select task_no from t62_study_completion where student_no=? and course_code=?",
                String.class,student,course));
        var resources=bindings(course);
        // Suppress only fresh work whose entire declared scope is mastered. Do not
        // change the teacher's assignment, a graded submission or a requested revision.
        Set<String> mastered=Set.of();
        if (detailTaskNo==null) {
            try { mastered=gateway.masteredIds(student,course); }
            catch (RuntimeException ex) {
                log.warn("Mastery unavailable, keeping all assigned work visible",ex);
            }
        }
        double threshold=ratio(course);
        Set<String> seen=new HashSet<>();
        ArrayNode result=s.array();
        var now=LocalDateTime.now();
        for (LearningTask task : active) {
            String no=task.getTaskNo();
            if (detailTaskNo != null && !detailTaskNo.equals(no)) continue;
            if (!course.equals(task.getCourseCode()) || "draft".equals(task.getStatus()) || !seen.add(no)) continue;
            var history=byTask.getOrDefault(no,List.of());
            var latest=history.isEmpty()?null:history.get(0);
            String type=task.getTaskType();
            boolean auto=automatic(type);
            String state=auto && done.contains(no) ? "completed":"pending";
            if (latest!=null && latest.getStatus()!=null && List.of("graded","submitted","returned").contains(latest.getStatus())) state=latest.getStatus();
            int max=task.getMaxAttempts()==null || task.getMaxAttempts()<1?3:task.getMaxAttempts();
            boolean late=task.getDeadline()!=null && now.isAfter(task.getDeadline());
            var scope=gateway.taskKps(task.getKnowledgePoints(),null);
            if (history.isEmpty() && "pending".equals(state) && !scope.isEmpty() && mastered.containsAll(scope)) continue;
            ObjectNode item=s.json.valueToTree(task);
            item.remove(List.of("gradingRule","knowledgePoints"));
            item.set("kpIds",s.json.valueToTree(known.isEmpty()?scope:gateway.taskKps(task.getKnowledgePoints(),known)));
            item.put("state",state).put("studentStatus",state).put("attempts",history.size()).put("maxAttempts",max)
                    .put("isQuiz",tasks.isQuizTask(task)).put("automatic",auto).put("overdue",late)
                    .put("canSubmit",!auto && open(task,now) && history.size()<max);
            if (task.getDeadline()!=null) item.put("deadline",task.getDeadline().atZone(ZoneId.systemDefault()).toOffsetDateTime().toString());
            if (auto) {
                ObjectNode material=resources.get(no);
                if (material==null && task.getLessonNo()!=null && !task.getLessonNo().isBlank())
                    material=s.obj().put("kind","lesson").put("id",task.getLessonNo());
                item.set("material",material);
                if (video(type)) item.put("videoRatio",threshold);
            }
            var attempts=item.putArray("records");
            for (var sub : history) {
                var entry=attempts.addObject().put("submissionId",sub.getSubmissionId()).put("status",sub.getStatus())
                        .put("attemptNumber",sub.getAttemptNumber()).put("submitTime",Objects.toString(sub.getSubmitTime(),""));
                // Text and attachments belong only on the current student's own assignment detail.
                // Don't expose quiz answers or copy free-form submissions into the study snapshot.
                if (detailTaskNo != null && !auto && !item.path("isQuiz").asBoolean()) {
                    if (sub.getContent() != null) entry.put("content", sub.getContent());
                    if (sub.getFilePath() != null) entry.put("filePath", sub.getFilePath());
                }
                if ("returned".equals(sub.getStatus()) || "graded".equals(sub.getStatus()))
                    entry.put("feedback",sub.getFeedback());
                if ("graded".equals(sub.getStatus()) || "superseded".equals(sub.getStatus())) entry.put("score",sub.getScore());
            }
            result.add(item);
        }
        return result;
    }

    // Called only inside the event transaction, after locking the student.
    ArrayNode complete(String student,String course,String kind,String resource,boolean isVideo) {
        var bound=bindings(course);
        var completed=s.array();
        for (var task: assignments.listAssignedTasks(student,course,null,null,null)) {
            if (!course.equals(task.getCourseCode()) || !automatic(task.getTaskType()) ||
                video(task.getTaskType())!=isVideo || !open(task,LocalDateTime.now())) continue;
            var b=bound.get(task.getTaskNo());
            boolean matches=b!=null ? kind.equals(b.path("kind").asText()) && resource.equals(b.path("id").asText())
                    : "lesson".equals(kind) && resource.equals(task.getLessonNo());
            if (!matches) continue;
            int changed=s.db.update("""
                    insert into t62_study_completion(student_no,course_code,task_no)
                    select ?,?,? where not exists(select 1 from t62_study_completion where student_no=? and course_code=? and task_no=?)
                    """,student,course,task.getTaskNo(),student,course,task.getTaskNo());
            if (changed==1) {
                assignments.markCompleted(task.getTaskNo(),student);
                completed.add(task.getTaskNo());
            }
        }
        return completed;
    }

    ObjectNode detail(String student,String taskNo) {
        var t=tasks.getById(id(taskNo));
        require(t!=null,404,"任务已下架");
        for (var item:list(student,t.getCourseCode(),Set.of(),taskNo))
            if (taskNo.equals(item.path("taskNo").asText())) return (ObjectNode)item;
        // Only disclose assignment history for the session student.
        var statuses=s.db.queryForList(
                "select status from task_assignment where task_no=? and student_no=?",
                String.class,taskNo,student);
        require(!statuses.isEmpty(),403,"你未获分配这项任务");
        require(!statuses.stream().allMatch("cancelled"::equals),403,"这项任务的分配已撤销");
        throw new Problem(403,"任务尚未发布或已失效");
    }

    ArrayNode quiz(String student,String taskNo) {
        var detail=detail(student,taskNo);
        require(detail.path("isQuiz").asBoolean() && detail.path("canSubmit").asBoolean(),403,"当前不可答题，请查看任务记录");
        var ids=paper.listByTaskNo(taskNo).stream().map(TaskQuestion::getQuestionId).distinct().toList();
        var result=s.array();
        if (ids.isEmpty()) return result;
        var bank=questions.listByIds(ids).stream().collect(Collectors.toMap(Question::getQuestionId,q->q));
        for (String key:ids) {
            Question q=bank.get(key);
            require(q!=null && detail.path("courseCode").asText().equals(q.getCourseCode()),409,"试卷已变更，请联系教师");
            result.add(publicQuestion(q));
        }
        return result;
    }

    ObjectNode publicQuestion(Question q) {
        return s.obj().put("questionId",q.getQuestionId()).put("stem",q.getStem()).put("type",q.getType())
                .put("options",q.getOptions()).put("score",q.getScore()).put("knowledgePointId",q.getKnowledgePointId());
    }
}
