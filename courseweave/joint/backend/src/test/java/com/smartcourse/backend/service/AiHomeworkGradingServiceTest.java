package com.smartcourse.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.smartcourse.backend.entity.LearningTask;
import com.smartcourse.backend.entity.TaskSubmission;
import com.smartcourse.backend.repository.LearningTaskRepository;
import com.smartcourse.backend.repository.TaskSubmissionRepository;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class AiHomeworkGradingServiceTest {

    @Test
    void generateSuggestionUsesWorkflowAndRejectsScoreAboveTaskTotalScore() {
        DifyGatewayService difyGatewayService = mock(DifyGatewayService.class);
        TaskSubmissionRepository taskSubmissionRepository = mock(TaskSubmissionRepository.class);
        LearningTaskRepository learningTaskRepository = mock(LearningTaskRepository.class);
        AiHomeworkGradingService service = new AiHomeworkGradingService(
                TestAiRouter.router(difyGatewayService), TestAiRouter.history(),
                taskSubmissionRepository,
                learningTaskRepository
        );
        TestAiRouter.set(service, "dify.base-url", "http://localhost/v1");
        TestAiRouter.set(service, "dify.homework-grading-workflow-key", "app-homework-key");

        LearningTask task = new LearningTask();
        task.setId(12L);
        task.setTaskTitle("数据结构作业上传");
        task.setTaskType("HOMEWORK");
        task.setDescription("按任务要求完成线性表总结。");
        task.setTotalScore(new BigDecimal("100"));

        TaskSubmission submission = new TaskSubmission();
        submission.setId(33L);
        submission.setTaskId(12L);
        submission.setStudentId(8L);
        submission.setSubmitText("线性表支持顺序存储，数组可以通过下标随机访问。");


        when(taskSubmissionRepository.findById(33L)).thenReturn(Optional.of(submission));
        when(learningTaskRepository.findById(12L)).thenReturn(Optional.of(task));
        when(difyGatewayService.runWorkflow(
                eq("http://localhost/v1"),
                eq("app-homework-key"),
                org.mockito.ArgumentMatchers.argThat(inputs ->
                        String.valueOf(inputs.get("system_prompt")).contains("作业批改助手")
                                && String.valueOf(inputs.get("homework_context")).contains("数据结构作业上传")
                                && String.valueOf(inputs.get("homework_context")).contains("线性表支持顺序存储")
                )
        )).thenReturn("""
                {"score":120,"comment":"完成较好","analysis":"覆盖关键概念","improvements":["补充应用场景"]}
                ""","""
                {"score":100,"comment":"完成较好","analysis":"覆盖关键概念","improvements":["补充应用场景"]}
                """);

        org.assertj.core.api.Assertions.assertThatThrownBy(()->service.generateSuggestion(33L))
                .isInstanceOf(com.smartcourse.backend.common.BusinessException.class);
        Map<String, Object> result = service.generateSuggestion(33L);

        assertThat((BigDecimal) result.get("score")).isEqualByComparingTo("100");
        assertThat(result.get("comment")).isEqualTo("完成较好");
        assertThat(result.get("analysis")).isEqualTo("覆盖关键概念");
    }

    @Test
    void generateSuggestionPassesImageAttachmentAsDifyFileInput() throws Exception {
        DifyGatewayService difyGatewayService = mock(DifyGatewayService.class);
        TaskSubmissionRepository taskSubmissionRepository = mock(TaskSubmissionRepository.class);
        LearningTaskRepository learningTaskRepository = mock(LearningTaskRepository.class);
        AiHomeworkGradingService service = new AiHomeworkGradingService(
                TestAiRouter.router(difyGatewayService), TestAiRouter.history(),
                taskSubmissionRepository,
                learningTaskRepository
        );
        TestAiRouter.set(service, "dify.base-url", "http://localhost/v1");
        TestAiRouter.set(service, "dify.homework-grading-workflow-key", "app-homework-key");

        Path uploadDir = Files.createTempDirectory("smart-course-upload");
        Path imageDir = uploadDir.resolve("homework");
        Files.createDirectories(imageDir);
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(4,4,1),"jpg",imageDir.resolve("line-list.jpg").toFile());
        ReflectionTestUtils.setField(service, "uploadDir", uploadDir.toString());

        LearningTask task = new LearningTask();
        task.setId(12L);
        task.setTaskTitle("数据结构作业上传");
        task.setTaskType("HOMEWORK");
        task.setDescription("提交图片说明线性表。");
        task.setTotalScore(new BigDecimal("100"));

        TaskSubmission submission = new TaskSubmission();
        submission.setId(34L);
        submission.setTaskId(12L);
        submission.setStudentId(8L);
        submission.setSubmitFileName("微信图片.jpg");
        submission.setSubmitFileUrl("/uploads/homework/line-list.jpg");

        when(taskSubmissionRepository.findById(34L)).thenReturn(Optional.of(submission));
        when(learningTaskRepository.findById(12L)).thenReturn(Optional.of(task));
        when(difyGatewayService.uploadFile(
                eq("http://localhost/v1"),
                eq("app-homework-key"),
                org.mockito.ArgumentMatchers.argThat(path -> path.toString().endsWith("line-list.jpg")),
                eq("微信图片.jpg"),
                eq("smart-course-teacher")
        )).thenReturn("dify-file-123");
        when(difyGatewayService.runWorkflow(
                eq("http://localhost/v1"),
                eq("app-homework-key"),
                org.mockito.ArgumentMatchers.argThat(inputs ->
                        String.valueOf(inputs.get("homework_context")).contains("\"attachmentName\":\"微信图片.jpg\"")
                                && String.valueOf(inputs.get("homework_file")).contains("transfer_method=local_file")
                                && String.valueOf(inputs.get("homework_file")).contains("upload_file_id=dify-file-123")
                )
        )).thenReturn("""
                {"score":80,"comment":"图片内容基本符合要求","analysis":"视觉批改完成","improvements":[]}
                """);

        Map<String, Object> result = service.generateSuggestion(34L);

        assertThat((BigDecimal) result.get("score")).isEqualByComparingTo("80");
        assertThat(result.get("comment")).isEqualTo("图片内容基本符合要求");
    }

    @Test
    void generateSuggestionPassesDocumentAttachmentAsWordFileInput() throws Exception {
        DifyGatewayService difyGatewayService = mock(DifyGatewayService.class);
        TaskSubmissionRepository taskSubmissionRepository = mock(TaskSubmissionRepository.class);
        LearningTaskRepository learningTaskRepository = mock(LearningTaskRepository.class);
        AiHomeworkGradingService service = new AiHomeworkGradingService(
                TestAiRouter.router(difyGatewayService), TestAiRouter.history(),
                taskSubmissionRepository,
                learningTaskRepository
        );
        TestAiRouter.set(service, "dify.base-url", "http://localhost/v1");
        TestAiRouter.set(service, "dify.homework-grading-workflow-key", "app-homework-key");
        Path uploadDir = Files.createTempDirectory("smart-course-doc-upload");
        Path docDir = uploadDir.resolve("2026").resolve("07");
        Files.createDirectories(docDir);
        try(var doc=new org.apache.poi.xwpf.usermodel.XWPFDocument();var out=Files.newOutputStream(docDir.resolve("report.docx"))){
            doc.createParagraph().createRun().setText("报告正文");doc.write(out);
        }
        ReflectionTestUtils.setField(service, "uploadDir", uploadDir.toString());

        LearningTask task = new LearningTask();
        task.setId(12L);
        task.setTaskTitle("数据结构作业上传");
        task.setTaskType("HOMEWORK");
        task.setDescription("提交 Word 报告。");
        task.setTotalScore(new BigDecimal("100"));

        TaskSubmission submission = new TaskSubmission();
        submission.setId(35L);
        submission.setTaskId(12L);
        submission.setStudentId(8L);
        submission.setSubmitFileName("详细设计说明书.docx");
        submission.setSubmitFileUrl("/uploads/2026/07/report.docx");

        when(taskSubmissionRepository.findById(35L)).thenReturn(Optional.of(submission));
        when(learningTaskRepository.findById(12L)).thenReturn(Optional.of(task));
        when(difyGatewayService.uploadFile(
                eq("http://localhost/v1"),
                eq("app-homework-key"),
                org.mockito.ArgumentMatchers.argThat(path -> path.toString().endsWith("report.docx")),
                eq("详细设计说明书.docx"),
                eq("smart-course-teacher")
        )).thenReturn("dify-doc-456");
        when(difyGatewayService.runWorkflow(
                eq("http://localhost/v1"),
                eq("app-homework-key"),
                org.mockito.ArgumentMatchers.argThat(inputs ->
                        String.valueOf(inputs.get("homework_file_word")).contains("type=document")
                                && String.valueOf(inputs.get("homework_file_word")).contains("transfer_method=local_file")
                                && String.valueOf(inputs.get("homework_file_word")).contains("upload_file_id=dify-doc-456")
                                && !inputs.containsKey("homework_file")
                )
        )).thenReturn("""
                {"score":88,"comment":"Word 报告内容较完整","analysis":"文档批改完成","improvements":[]}
                """);

        Map<String, Object> result = service.generateSuggestion(35L);

        assertThat((BigDecimal) result.get("score")).isEqualByComparingTo("88");
        assertThat(result.get("comment")).isEqualTo("Word 报告内容较完整");
    }
}
