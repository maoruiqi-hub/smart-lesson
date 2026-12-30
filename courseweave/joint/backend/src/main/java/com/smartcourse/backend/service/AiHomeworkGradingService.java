package com.smartcourse.backend.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.LearningTask;
import com.smartcourse.backend.entity.TaskSubmission;
import com.smartcourse.backend.repository.LearningTaskRepository;
import com.smartcourse.backend.repository.TaskSubmissionRepository;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class AiHomeworkGradingService {

    private static final Logger log = LoggerFactory.getLogger(AiHomeworkGradingService.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String SYSTEM_PROMPT = """
            你是文枢智慧课程平台的作业批改助手。
            请根据作业题目、作业要求、满分、学生文字作答、附件信息和已提取正文，生成建议分与批改依据。
            只能基于输入材料评分，不能编造附件中未提供的内容；如果只有附件名/地址而没有可读正文，请明确说明需要教师复核附件。
            不要超过满分，不要给负分；只输出 JSON，不要 Markdown，不要解释，不要代码块。
            JSON 格式：
            {"score":80,"comment":"总体评语","analysis":"评分依据","improvements":["改进建议"]}
            """;

    private final AiRouter router;
    private final AiSuggestions history;
    private final TaskSubmissionRepository taskSubmissionRepository;
    private final LearningTaskRepository learningTaskRepository;

    @Value("${file.upload-dir:uploads}")
    private String uploadDir;

    public AiHomeworkGradingService(
            AiRouter router, AiSuggestions history,
            TaskSubmissionRepository taskSubmissionRepository,
            LearningTaskRepository learningTaskRepository
    ) {
        this.router = router;
        this.history=history;
        this.taskSubmissionRepository = taskSubmissionRepository;
        this.learningTaskRepository = learningTaskRepository;
    }

    public Map<String, Object> generateSuggestion(Long submissionId) {
        TaskSubmission submission = taskSubmissionRepository.findById(submissionId)
                .orElseThrow(() -> new BusinessException(404, "提交记录不存在"));
        LearningTask task = learningTaskRepository.findById(submission.getTaskId())
                .orElseThrow(() -> new BusinessException(404, "任务不存在"));
        if (!"HOMEWORK".equalsIgnoreCase(task.getTaskType())) {
            throw new BusinessException(400, "当前任务不是作业类型");
        }

        if(task.getTotalScore()==null||task.getTotalScore().signum()<=0)throw new BusinessException(400,"请先核对作业满分。");
        var file=AiDocuments.load(uploadDir,submission);
        String body=java.util.Objects.toString(submission.getSubmitText(),"").strip();
        if(file==null&&body.isEmpty())throw AiErrors.file();
        Map<String,Object> input=new LinkedHashMap<>();
        input.put("taskTitle",task.getTaskTitle());
        input.put("requirement",stripMeta(task.getDescription()));
        input.put("totalScore",task.getTotalScore());
        input.put("submitText",body);
        String scope="提交正文";
        if(file!=null){
            boolean nativeUpload=router.provider(AiScene.HOMEWORK)==AiRouter.Provider.DIFY;
            if(nativeUpload)input.put("attachmentName",file.name());
            if(!nativeUpload&&!file.binary())input.put("attachmentExtractedText",file.text());
            scope=nativeUpload?"提交正文及工作流附件":file.binary()?"提交正文及原始图片或 PDF":"提交正文及附件可提取文字（不含嵌入图片）";
        }
        input.put("analysisScope",scope);
        String context=toJson(input);
        String version=AiSuggestions.digest("homework-v1"+SYSTEM_PROMPT,context,file);
        return history.resolve(AiScene.HOMEWORK,task.getClassId(),submission.getStudentId(),submissionId,version,()->{
            var result=parseSuggestion(router.generate(AiScene.HOMEWORK,SYSTEM_PROMPT,context,file,null),task.getTotalScore());
            result.put("analysisScope",input.get("analysisScope"));
            return result;
        });
    }

    static Map<String,Object> parseSuggestion(String raw,BigDecimal maxScore){
        var root=AiOutput.object(raw);
        Map<String,Object> result=new LinkedHashMap<>();
        result.put("score",AiOutput.score(root,"score",maxScore));
        result.put("maxScore",maxScore);
        result.put("comment",AiOutput.text(root,"comment",2500));
        result.put("analysis",AiOutput.text(root,"analysis",3600));
        result.put("improvements",AiOutput.strings(root,"improvements",12));
        return result;
    }

    private static String stripMeta(String value) {
        return nullToEmpty(value).replaceAll("(?s)<!--TASK_META:.*?-->", "").trim();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static String toJson(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new BusinessException(500, "AI 作业批改上下文序列化失败");
        }
    }

}
