package com.smartcourse.backend.service;

import com.smartcourse.backend.entity.*;
import com.smartcourse.backend.repository.*;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import java.util.*;
import java.math.BigDecimal;

@Service
public class GradeFeedback {
    private final ExamAttemptRepository attempts;
    private final TaskSubmissionRepository submissions;
    private final ExamPublicationService publications;
    private final KnowledgeBindingService bindings;
    private static final ObjectMapper JSON = new ObjectMapper();

    public GradeFeedback(ExamAttemptRepository attempts,TaskSubmissionRepository submissions,
                         ExamPublicationService publications,KnowledgeBindingService bindings) {
        this.attempts=attempts;
        this.submissions=submissions;
        this.publications=publications;
        this.bindings=bindings;
    }

    public Map<String,Object> detail(LearningTask task, GradebookService.Entry e, Long uid, boolean teacher) {
        Map<String,Object> result=new LinkedHashMap<>();
        result.put("taskId",e.taskId()); result.put("taskTitle",e.taskTitle());
        result.put("taskType",e.taskType()); result.put("component",e.component());
        result.put("published",e.published()); result.put("counted",e.counted()); result.put("status",e.status());
        result.put("score",e.score()); result.put("totalScore",e.totalScore()); result.put("percent",e.percent());
        result.put("submittedAt",e.submittedAt()); result.put("gradedAt",e.gradedAt());
        result.put("publishedAt",e.publishedAt()); result.put("correctedAt",e.correctedAt());
        result.put("sourceId",e.sourceId()); result.put("gradeId",e.gradeId());
        result.put("questions",List.of());
        if("EXEMPT".equals(e.status())) return result;
        if(!"EXAM".equals(task.getTaskType())) {
            var ids=KnowledgeBindingService.parse(task.getKnowledgeNodeIdsJson());
            if(!ids.isEmpty()) {
                var nodes=bindings.directory().byId();
                result.put("knowledgeNodeNames",ids.stream().map(nodes::get).filter(Objects::nonNull).map(KnowledgeNode::getNodeName).toList());
            }
            if(e.sourceId()!=null) submissions.findById(e.sourceId()).filter(r->!Boolean.TRUE.equals(r.getDeleted())
                    && uid.equals(r.getStudentId()) && task.getId().equals(r.getTaskId()))
                    .ifPresent(s->{
                        result.put("text",s.getSubmitText());
                        result.put("comment",s.getTeacherComment());
                        result.put("gradedAt",s.getGradedAt());
                    });
            return result;
        }
        if(e.sourceId()==null || e.score()==null && !teacher) return result;
        var attempt=attempts.findById(e.sourceId()).filter(a->uid.equals(a.getStudentId())
                && task.getId().equals(a.getTaskId()) && Objects.equals(task.getPaperId(),a.getPaperId())
                && ("GRADED".equals(a.getStatus()) || teacher && "SUBMITTED".equals(a.getStatus()))).orElse(null);
        if(attempt==null || attempt.getAnswerJson()==null) return result;
        var paper=publications.frozen(task).orElse(null);
        if(paper==null) return result;
        try {
            List<ExamMarking.Result> answers=JSON.readValue(attempt.getAnswerJson(),new TypeReference<>(){});
            Map<Long,ExamMarking.Result> marked=new HashMap<>();
            for(var a:answers) if(a==null || a.questionId()==null || marked.put(a.questionId(),a)!=null) return result;
            List<Map<String,Object>> rows=new ArrayList<>();
            BigDecimal total=BigDecimal.ZERO;
            for(var q:paper.questions()) {
                var a=marked.get(q.id());
                if(a==null || a.paperRevision()!=paper.revision()) return result;
                if(a.score()!=null) total=total.add(a.score());
                else if(e.published()) return result;
                Map<String,Object> row=new LinkedHashMap<>();
                row.put("questionId",q.id()); row.put("questionType",q.questionType()); row.put("stem",q.stem());
                row.put("maxScore",q.questionScore()); row.put("answer",a.answer());
                row.put("score",a.score()); row.put("comment",a.comment()); row.put("correct",a.correct());
                row.put("knowledgeNodeIds",q.knowledgeNodeIds()); row.put("knowledgeNodeNames",q.knowledgeNodeNames());
                row.put("options",q.optionsJson()==null?List.of():JSON.readValue(q.optionsJson(),new TypeReference<List<String>>(){}));
                rows.add(row);
            }
            if(!e.published() || total.compareTo(e.score())==0) result.put("questions",rows);
        } catch(java.io.IOException ignored) {
            // An incompatible legacy answer cannot support verifiable item feedback.
        }
        return result;
    }
}
