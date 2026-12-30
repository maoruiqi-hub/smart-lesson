package com.smartcourse.backend.controller;

import com.smartcourse.backend.service.ClassAccess;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.common.PageResult;
import com.smartcourse.backend.dto.ApiRequests.CreateKnowledgeEdgeRequest;
import com.smartcourse.backend.dto.ApiRequests.CreateKnowledgeNodeRequest;
import com.smartcourse.backend.dto.ApiRequests.CreateQuestionRequest;
import com.smartcourse.backend.dto.ApiRequests.CreateTaskRequest;
import com.smartcourse.backend.dto.ApiRequests.ExamAnswer;
import com.smartcourse.backend.dto.ApiRequests.GeneratePaperRequest;
import com.smartcourse.backend.dto.ApiRequests.GradeSubmissionRequest;
import com.smartcourse.backend.dto.ApiRequests.SubmitExamRequest;
import com.smartcourse.backend.dto.ApiRequests.SubmitTaskRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateKnowledgeEdgeRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateKnowledgeNodeRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateQuestionRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateTaskRequest;
import com.smartcourse.backend.entity.CourseVideo;
import com.smartcourse.backend.entity.ExamAttempt;
import com.smartcourse.backend.entity.ExamPaper;
import com.smartcourse.backend.entity.ExamPaperQuestion;
import com.smartcourse.backend.entity.GradeItem;
import com.smartcourse.backend.entity.KnowledgeEdge;
import com.smartcourse.backend.entity.KnowledgeNode;
import com.smartcourse.backend.entity.LearningTask;
import com.smartcourse.backend.entity.Question;
import com.smartcourse.backend.entity.QuestionKnowledge;
import com.smartcourse.backend.entity.TaskSubmission;
import com.smartcourse.backend.entity.TeachingClass;
import com.smartcourse.backend.entity.VideoLearningLog;
import com.smartcourse.backend.repository.CourseVideoRepository;
import com.smartcourse.backend.repository.ClassStudentRepository;
import com.smartcourse.backend.repository.ExamAttemptRepository;
import com.smartcourse.backend.repository.ExamPaperQuestionRepository;
import com.smartcourse.backend.repository.ExamPaperRepository;
import com.smartcourse.backend.repository.GradeItemRepository;
import com.smartcourse.backend.repository.KnowledgeEdgeRepository;
import com.smartcourse.backend.repository.KnowledgeNodeRepository;
import com.smartcourse.backend.repository.LearningTaskRepository;
import com.smartcourse.backend.repository.QuestionKnowledgeRepository;
import com.smartcourse.backend.repository.QuestionRepository;
import com.smartcourse.backend.repository.TaskSubmissionRepository;
import com.smartcourse.backend.repository.TeachingClassRepository;
import com.smartcourse.backend.repository.VideoLearningLogRepository;
import com.smartcourse.backend.service.AiExamGradingService;
import com.smartcourse.backend.service.AiHomeworkGradingService;
import com.smartcourse.backend.service.AiLearningRecommendationService;
import com.smartcourse.backend.service.AiPaperGenerateService;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class LearningCoreControllerTest {

    @Test
    void taskControllerCoversLifecycleFilteringGradingAndExamPaperLookup() {
        LearningTaskRepository learningTaskRepository = mock(LearningTaskRepository.class);
        TaskSubmissionRepository taskSubmissionRepository = mock(TaskSubmissionRepository.class);
        GradeItemRepository gradeItemRepository = mock(GradeItemRepository.class);
        ClassStudentRepository classStudentRepository = mock(ClassStudentRepository.class);
        ExamAttemptRepository examAttemptRepository = mock(ExamAttemptRepository.class);
        ExamPaperRepository examPaperRepository = mock(ExamPaperRepository.class);
        ExamPaperQuestionRepository examPaperQuestionRepository = mock(ExamPaperQuestionRepository.class);
        QuestionRepository questionRepository = mock(QuestionRepository.class);
        TeachingClassRepository teachingClassRepository = mock(TeachingClassRepository.class);
        AiHomeworkGradingService aiHomeworkGradingService = mock(AiHomeworkGradingService.class);
        TaskController controller = new TaskController(
                learningTaskRepository,
                taskSubmissionRepository,
                gradeItemRepository,
                classStudentRepository,
                examAttemptRepository,
                examPaperRepository,
                examPaperQuestionRepository,
                questionRepository,
                teachingClassRepository,
                aiHomeworkGradingService
        );

        when(learningTaskRepository.save(any(LearningTask.class))).thenAnswer(invocation -> {
            LearningTask task = invocation.getArgument(0);
            if (task.getId() == null) {
                task.setId(10L);
            }
            return task;
        });
        when(taskSubmissionRepository.save(any(TaskSubmission.class))).thenAnswer(invocation -> {
            TaskSubmission submission = invocation.getArgument(0);
            if (submission.getId() == null) {
                submission.setId(20L);
            }
            return submission;
        });
        when(gradeItemRepository.save(any(GradeItem.class))).thenAnswer(invocation -> invocation.getArgument(0));

        LearningTask created = controller.createTask(new CreateTaskRequest(
                1L,
                null,
                2L,
                "Homework 1",
                "HOMEWORK",
                "Practice",
                List.of(3L),
                List.of(4L),
                null,
                LocalDateTime.now().minusDays(1),
                LocalDateTime.now().plusDays(2),
                "TEXT",
                new BigDecimal("100"),
                "Homework",
                true,
                "PUBLISHED"
        )).getData();

        assertThat(created.getId()).isEqualTo(10L);
        assertThat(created.getTaskTitle()).isEqualTo("Homework 1");
        assertThat(created.getAllowLateSubmit()).isTrue();
        assertThat(created.getResourceIdsJson()).contains("3");

        LearningTask deleted = new LearningTask();
        deleted.setId(11L);
        deleted.setClassId(1L);
        deleted.setTaskTitle("Deleted");
        deleted.setTaskType("HOMEWORK");
        deleted.setStatus("PUBLISHED");
        deleted.setDeleted(true);

        LearningTask otherType = new LearningTask();
        otherType.setId(12L);
        otherType.setClassId(1L);
        otherType.setTaskTitle("Exam");
        otherType.setTaskType("EXAM");
        otherType.setStatus("PUBLISHED");

        when(learningTaskRepository.findAll()).thenReturn(List.of(created, deleted, otherType));
        PageResult<LearningTask> page = controller.listTasks(1L, "HOMEWORK", "PUBLISHED", "Home", 1, 10).getData();
        assertThat(page.getRecords()).containsExactly(created);
        assertThat(page.getTotal()).isEqualTo(1L);

        ControllerSecurityFixtures.tasks(controller, learningTaskRepository, 2L, 5L);
        when(learningTaskRepository.findById(10L)).thenReturn(Optional.of(created));
        var originalMethod = created.getSubmitMethod();
        created.setSubmitMethod("仅上传文件");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> controller.submitTask(10L,
                new SubmitTaskRequest(5L, "answer", null, null))).hasMessageContaining("仅接收文件");
        created.setSubmitMethod("仅填写文字");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> controller.submitTask(10L,
                new SubmitTaskRequest(5L, "text", "/uploads/x.pdf", "x.pdf"))).hasMessageContaining("仅接收文字");
        created.setSubmitMethod(originalMethod);
        TaskSubmission submitted = controller.submitTask(10L, new SubmitTaskRequest(
                5L,
                "answer",
                "/uploads/users/5/2026/12/00000000000000000000000000000000.txt",
                "a.txt"
        )).getData();
        assertThat(submitted.getTaskId()).isEqualTo(10L);
        assertThat(submitted.getStudentId()).isEqualTo(5L);
        assertThat(submitted.getStatus()).isEqualTo("SUBMITTED");
        assertThat(controller.getTask(10L).getData()).isSameAs(created);

        submitted.setTaskId(10L);
        submitted.setStudentId(5L);
        when(taskSubmissionRepository.findById(20L)).thenReturn(Optional.of(submitted));
        TaskSubmission graded = controller.gradeSubmission(20L, new GradeSubmissionRequest(
                new BigDecimal("91"),
                "good",
                2L
        )).getData();
        assertThat(graded.getStatus()).isEqualTo("GRADED");
        assertThat(graded.getScore()).isEqualByComparingTo("91");
        when(taskSubmissionRepository.findByTaskIdAndDeletedFalse(10L)).thenReturn(List.of(graded));
        when(examAttemptRepository.findByTaskIdOrderBySubmittedAtDesc(10L)).thenReturn(List.of());
        var enrolled = new com.smartcourse.backend.entity.ClassStudent();
        enrolled.setClassId(1L);
        enrolled.setStudentId(5L);
        enrolled.setStatus("ACTIVE");
        when(classStudentRepository.findByClassIdAndDeletedFalse(1L)).thenReturn(List.of(enrolled));
        var scope = (com.smartcourse.backend.service.TeachingScope)
                org.springframework.test.util.ReflectionTestUtils.getField(controller,"scope");
        var access = (com.smartcourse.backend.service.ClassAccess)
                org.springframework.test.util.ReflectionTestUtils.getField(controller,"access");
        var publication = new com.smartcourse.backend.service.GradePublicationService(
                learningTaskRepository,classStudentRepository,taskSubmissionRepository,
                examAttemptRepository,gradeItemRepository,null,null,scope,access,null);
        org.springframework.test.util.ReflectionTestUtils.setField(controller,"gradePublication",publication);
        when(learningTaskRepository.lockTask(10L)).thenReturn(Optional.of(created));
        controller.publishTaskGrades(10L);
        verify(gradeItemRepository).save(any(GradeItem.class));

        ExamPaper paper = new ExamPaper();
        paper.setId(30L);
        paper.setClassId(1L);
        paper.setPaperTitle("Paper A");
        paper.setGenerateType("MANUAL");
        paper.setTotalScore(new BigDecimal("100"));
        paper.setDurationMinutes(60);
        assertThatThrownBy(() -> controller.getTaskExamPaper(10L)).isInstanceOf(BusinessException.class);
        created.setTaskType("EXAM");
        created.setPaperId(30L);
        when(examPaperRepository.findById(30L)).thenReturn(Optional.of(paper));

        ExamPaperQuestion relation = new ExamPaperQuestion();
        relation.setPaperId(30L);
        relation.setQuestionId(40L);
        relation.setQuestionScore(new BigDecimal("5"));
        relation.setSortOrder(1);
        when(examPaperQuestionRepository.findByPaperIdOrderBySortOrderAsc(30L)).thenReturn(List.of(relation));

        Question question = new Question();
        question.setId(40L);
        question.setQuestionType("SINGLE");
        question.setStem("1+1=?");
        question.setOptionsJson("[\"2\"]");
        question.setDifficulty("EASY");
        question.setScore(new BigDecimal("5"));
        when(questionRepository.findById(40L)).thenReturn(Optional.of(question));

        org.springframework.test.util.ReflectionTestUtils.setField(controller, "publications", mock(com.smartcourse.backend.service.ExamPublicationService.class));
        Map<String, Object> paperData = controller.getTaskExamPaper(10L).getData();
        assertThat(paperData).containsEntry("id", 30L).containsEntry("paperTitle", "Paper A");
        assertThat((List<?>) paperData.get("questions")).hasSize(1);

        LearningTask updated = controller.updateTask(10L, new UpdateTaskRequest(
                null,
                "Homework 1 updated",
                "EXAM",
                "Updated",
                List.of(9L),
                List.of(8L),
                null,
                LocalDateTime.now(),
                LocalDateTime.now().plusDays(5),
                "FILE",
                new BigDecimal("120"),
                "Exam",
                false,
                "CLOSED"
        )).getData();
        assertThat(updated.getTaskTitle()).isEqualTo("Homework 1 updated");
        assertThat(updated.getStatus()).isEqualTo("CLOSED");

        controller.deleteTask(10L);
        assertThat(created.getDeleted()).isTrue();

        when(learningTaskRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> controller.getTask(99L)).isInstanceOf(BusinessException.class);
    }

    @Test
    void questionControllerCoversQuestionPaperAttemptAndDeleteFlow() {
        QuestionRepository questionRepository = mock(QuestionRepository.class);
        QuestionKnowledgeRepository questionKnowledgeRepository = mock(QuestionKnowledgeRepository.class);
        ExamPaperRepository examPaperRepository = mock(ExamPaperRepository.class);
        ExamPaperQuestionRepository examPaperQuestionRepository = mock(ExamPaperQuestionRepository.class);
        ExamAttemptRepository examAttemptRepository = mock(ExamAttemptRepository.class);
        LearningTaskRepository learningTaskRepository = mock(LearningTaskRepository.class);
        AiExamGradingService aiExamGradingService = mock(AiExamGradingService.class);
        QuestionController controller = new QuestionController(
                questionRepository,
                questionKnowledgeRepository,
                examPaperRepository,
                examPaperQuestionRepository,
                examAttemptRepository,
                learningTaskRepository,
                aiExamGradingService
        );

        when(questionRepository.save(any(Question.class))).thenAnswer(invocation -> {
            Question question = invocation.getArgument(0);
            if (question.getId() == null) {
                question.setId(100L);
            }
            return question;
        });
        when(questionKnowledgeRepository.save(any(QuestionKnowledge.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(examPaperRepository.save(any(ExamPaper.class))).thenAnswer(invocation -> {
            ExamPaper paper = invocation.getArgument(0);
            paper.setId(200L);
            return paper;
        });
        when(examPaperQuestionRepository.save(any(ExamPaperQuestion.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(examAttemptRepository.save(any(ExamAttempt.class))).thenAnswer(invocation -> {
            ExamAttempt attempt = invocation.getArgument(0);
            attempt.setId(300L);
            return attempt;
        });

        ControllerSecurityFixtures.bindings(controller, questionKnowledgeRepository);
        when(questionKnowledgeRepository.findByQuestionIdIn(List.of(100L))).thenReturn(List.of(
                ControllerSecurityFixtures.link(100L, 11L), ControllerSecurityFixtures.link(100L, 12L)));
        Question saved = controller.createQuestion(new CreateQuestionRequest(
                1L,
                null,
                "SINGLE",
                "2+2=?",
                List.of("A.4", "B.5"),
                "A",
                "basic math",
                "EASY",
                new BigDecimal("5"),
                null,
                null,
                List.of(11L, 12L),
                2L
        )).getData();

        assertThat(saved.getId()).isEqualTo(100L);
        assertThat(saved.getStatus()).isEqualTo("PUBLISHED");
        verify(questionKnowledgeRepository, times(2)).save(any(QuestionKnowledge.class));

        Question other = new Question();
        other.setId(101L);
        other.setClassId(2L);
        other.setQuestionType("SHORT");
        other.setDifficulty("HARD");
        other.setStem("Other");
        when(questionRepository.findAll()).thenReturn(List.of(saved, other));
        PageResult<Map<String, Object>> filtered = controller.listQuestions(1, 10, 1L, "single", "easy").getData();
        assertThat(filtered.getRecords()).extracting(item -> item.get("id")).containsExactly(saved.getId());

        ExamPaper generated = controller.generatePaper(new GeneratePaperRequest(
                1L,
                "Generated",
                "RANDOM",
                new BigDecimal("100"),
                60,
                1,
                0,
                0,
                0,
                0,
                List.of(11L),
                new BigDecimal("1"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                2L
        )).getData();
        assertThat(generated.getId()).isEqualTo(200L);
        assertThat(generated.getRuleJson()).contains("singleCount");

        when(examPaperRepository.findById(200L)).thenReturn(Optional.of(generated));
        ExamPaperQuestion generatedRelation = new ExamPaperQuestion();
        generatedRelation.setPaperId(200L);
        generatedRelation.setQuestionId(100L);
        generatedRelation.setQuestionScore(new BigDecimal("5"));
        generatedRelation.setSortOrder(1);
        when(examPaperQuestionRepository.findByPaperIdOrderBySortOrderAsc(200L)).thenReturn(List.of(generatedRelation));
        when(questionRepository.findById(100L)).thenReturn(Optional.of(saved));
        when(examAttemptRepository.findByTaskIdAndStudentId(10L, 5L)).thenReturn(Optional.empty());
        ExamAttempt attempt = controller.submitExam(200L, new SubmitExamRequest(
                10L,
                5L,
                List.of(new ExamAnswer(100L, "A"))
        )).getData();
        assertThat(attempt.getStatus()).isEqualTo("SUBMITTED");
        assertThat(attempt.getAnswerJson()).contains("A");
        when(examAttemptRepository.findByTaskIdAndStudentId(10L, 5L)).thenReturn(Optional.of(attempt));
        assertThatThrownBy(() -> controller.submitExam(200L, new SubmitExamRequest(
                10L,
                5L,
                List.of(new ExamAnswer(100L, "A"))
        ))).isInstanceOf(BusinessException.class);

        when(questionRepository.findById(100L)).thenReturn(Optional.of(saved));
        assertThat(controller.getQuestion(100L).getData()).isSameAs(saved);

        Question updated = controller.updateQuestion(100L, new UpdateQuestionRequest(
                null,
                "MULTIPLE",
                "updated stem",
                List.of("A", "B"),
                "AB",
                "updated analysis",
                "MEDIUM",
                new BigDecimal("10"),
                "java",
                "[]",
                List.of(99L)
        )).getData();
        assertThat(updated.getQuestionType()).isEqualTo("MULTIPLE");
        assertThat(updated.getScore()).isEqualByComparingTo("10");
        verify(questionKnowledgeRepository).deleteByQuestionId(100L);

        controller.deleteQuestion(100L);
        assertThat(saved.getDeleted()).isTrue();

        when(questionRepository.findAll()).thenReturn(List.of());
        assertThatThrownBy(() -> controller.generatePaper(new GeneratePaperRequest(
                1L, "Empty", "RANDOM", BigDecimal.TEN, 30,
                null, null, null, null, null, null, null, null, null, 2L
        ))).isInstanceOf(BusinessException.class);
    }

    @Test
    void knowledgeControllerCoversGraphCrudAndTeacherCourses() {
        var course = mock(com.smartcourse.backend.service.PythonCourseService.class);
        var identity = mock(com.smartcourse.backend.service.ClassAccess.class);
        var locked = mock(com.smartcourse.backend.repository.CourseRepository.class);
        var chapterRepo = mock(com.smartcourse.backend.repository.CourseChapterRepository.class);
        var usage = mock(com.smartcourse.backend.service.KnowledgeUsageService.class);
        var nodeRepository = mock(KnowledgeNodeRepository.class);
        var edgeRepository = mock(KnowledgeEdgeRepository.class);
        var official = new com.smartcourse.backend.entity.Course();
        official.setId(88L);
        official.setStatus("ACTIVE");
        var chapter = new com.smartcourse.backend.entity.CourseChapter();
        chapter.setId(3L);
        when(locked.lockByCode("PYTHON-DA-001")).thenReturn(Optional.of(official));
        when(chapterRepo.findByCourseIdAndDeletedFalseOrderBySortOrderAscIdAsc(88L)).thenReturn(List.of(chapter));
        when(course.courseId()).thenReturn(88L);
        when(identity.isTeacher()).thenReturn(true);
        when(identity.teacherId()).thenReturn(7L);
        var graphService = new com.smartcourse.backend.service.KnowledgeGraphService(locked, chapterRepo,
                nodeRepository, edgeRepository, usage, course, identity);
        var controller = new KnowledgeController(course,identity,graphService,usage,null,nodeRepository,edgeRepository);
        var saved = new java.util.ArrayList<KnowledgeNode>();
        var links = new java.util.ArrayList<KnowledgeEdge>();
        when(nodeRepository.findByCourseIdAndDeletedFalse(88L)).thenAnswer(i -> saved.stream().filter(n -> !n.getDeleted()).toList());
        when(edgeRepository.findBySourceNodeIdInAndDeletedFalse(any())).thenAnswer(i -> links.stream().filter(e -> !e.getDeleted()).toList());
        when(nodeRepository.save(any(KnowledgeNode.class))).thenAnswer(invocation -> {
            KnowledgeNode n = invocation.getArgument(0);
            saved.add(n);
            n.setId((long)saved.size());
            return n;
        });
        when(edgeRepository.save(any(KnowledgeEdge.class))).thenAnswer(invocation -> {
            KnowledgeEdge e = invocation.getArgument(0);
            links.add(e);
            e.setId(9L + links.size());
            return e;
        });
        var form = new com.smartcourse.backend.service.KnowledgeGraphService.Form();
        form.catalogNodeId = 3L;
        form.nodeName = "Variables";
        form.nodeCode = "PY-01";
        form.description = "intro";
        form.difficulty = "EASY";
        KnowledgeNode node = controller.createNode(form).getData();
        assertThat(node.getSourceType()).isEqualTo("MANUAL");
        assertThat(node.getStatus()).isEqualTo("CONFIRMED");
        form.nodeCode = "PY-03";
        form.nodeName = "Expressions";
        controller.createNode(form);
        KnowledgeEdge edge = controller.createEdge(new CreateKnowledgeEdgeRequest(1L, 2L, "RELATED", null)).getData();
        assertThat(edge.getWeight()).isEqualByComparingTo(BigDecimal.ONE);
        Map<String,Object> graph = controller.graph(88L).getData();
        assertThat((List<?>) graph.get("nodes")).hasSize(2);
        assertThat((List<KnowledgeEdge>) graph.get("edges")).containsExactly(edge);
        assertThat((List<?>) controller.graph(null).getData().get("nodes")).hasSize(2);
        form.nodeName = "Variables updated";
        form.nodeCode = "PY-02";
        form.setParentId(2L);
        KnowledgeNode updated = controller.updateNode(1L,form).getData();
        assertThat(updated.getNodeName()).isEqualTo("Variables updated");
        assertThat(updated.getParentId()).isEqualTo(2L);
        form.setParentId(1L);
        assertThatThrownBy(() -> controller.updateNode(1L,form)).isInstanceOf(BusinessException.class);
        KnowledgeEdge updatedEdge = controller.updateEdge(10L, new UpdateKnowledgeEdgeRequest("PREREQUISITE", new BigDecimal("2"))).getData();
        assertThat(updatedEdge.getRelationType()).isEqualTo("PREREQUISITE");
        controller.deleteEdge(10L);
        assertThat(edge.getDeleted()).isTrue();
        controller.deleteNode(1L);
        assertThat(node.getDeleted()).isTrue();
        assertThat(links).allMatch(KnowledgeEdge::getDeleted);

        when(identity.teacherId()).thenReturn(7L,8L).thenThrow(new BusinessException(401,"未登录"));
        when(course.describe(org.mockito.ArgumentMatchers.anyLong()))
                .thenReturn(Map.of("id",88L,"courseName","Python编程与数据分析基础"));
        List<Map<String, Object>> courses = controller.getTeacherCourses("Bearer user-7").getData();
        assertThat(courses).hasSize(1);
        assertThat(courses.get(0)).containsEntry("id",88L);
        assertThat(controller.getTeacherCourses("Bearer user-8").getData().get(0))
                .containsEntry("courseName","Python编程与数据分析基础");
        assertThatThrownBy(() -> controller.getTeacherCourses("bad-token"))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void videoExamPaperAndGradeControllersCoverCoreReadWriteBranches() throws Exception {
        CourseVideoRepository videoRepository = mock(CourseVideoRepository.class);
        VideoLearningLogRepository videoLogRepository = mock(VideoLearningLogRepository.class);
        VideoController videoController = new VideoController(videoRepository, videoLogRepository);
        var videoAccess = ControllerSecurityFixtures.teacher(videoController, 2L, 1L);
        ControllerSecurityFixtures.bindings(videoController, mock(QuestionKnowledgeRepository.class));
        when(videoAccess.studentId()).thenReturn(5L);
        when(videoAccess.self(5L)).thenReturn(5L);
        Path uploadDir = Files.createTempDirectory(Path.of("target"), "video-uploads-");
        setField(videoController, "uploadDir", uploadDir.toString());

        when(videoRepository.save(any(CourseVideo.class))).thenAnswer(invocation -> {
            CourseVideo video = invocation.getArgument(0);
            if (video.getId() == null) {
                video.setId(10L);
            }
            return video;
        });
        when(videoLogRepository.save(any(VideoLearningLog.class))).thenAnswer(invocation -> invocation.getArgument(0));

        MockMultipartFile file = new MockMultipartFile("file", "lesson.mp4", "video/mp4", "video".getBytes());
        CourseVideo uploaded = videoController.uploadVideo(file, 1L, 2L, "Lesson 1", "desc", "Chapter 1", 300, 1).getData();
        assertThat(uploaded.getId()).isEqualTo(10L);
        assertThat(uploaded.getFileUrl()).startsWith("/uploads/");

        Path notDirectory = uploadDir.resolve("plain-file");
        Files.writeString(notDirectory, "not a directory");
        setField(videoController, "uploadDir", notDirectory.toString());
        assertThatThrownBy(() -> videoController.uploadVideo(
                new MockMultipartFile("file", "broken.mp4", "video/mp4", "video".getBytes()),
                1L, 2L, "Broken", null, null, null, 0
        )).isInstanceOf(BusinessException.class);
        setField(videoController, "uploadDir", uploadDir.toString());

        CourseVideo deletedVideo = new CourseVideo();
        deletedVideo.setId(11L);
        deletedVideo.setDeleted(true);
        when(videoRepository.findByClassIdAndDeletedFalseOrderBySortOrderAsc(1L)).thenReturn(List.of(uploaded, deletedVideo));
        assertThat(videoController.listVideos(null).getData()).containsExactly(uploaded);

        when(videoRepository.findByClassIdAndDeletedFalseOrderBySortOrderAsc(1L)).thenReturn(List.of(uploaded));
        assertThat(videoController.listVideos(1L).getData()).containsExactly(uploaded);

        when(videoRepository.findById(10L)).thenReturn(Optional.of(uploaded));
        assertThat(videoController.getVideo(10L).getData()).isSameAs(uploaded);
        CourseVideo updated = videoController.updateVideo(10L, Map.of(
                "title", "Lesson 1 updated",
                "description", "new desc",
                "chapterTitle", "Chapter 2",
                "durationSeconds", 360,
                "sortOrder", 2
        )).getData();
        assertThat(updated.getTitle()).isEqualTo("Lesson 1 updated");
        assertThat(updated.getDurationSeconds()).isEqualTo(360);

        VideoLearningLog log = videoController.createVideoLog(10L, Map.of(
                "studentId", 5L,
                "playStartSecond", 0,
                "playEndSecond", 20,
                "watchedSeconds", 20,
                "actionType", "PLAY",
                "clientSessionId", "s1"
        )).getData();
        assertThat(log.getVideoId()).isEqualTo(10L);
        assertThat(log.getStudentId()).isEqualTo(5L);

        VideoLearningLog log2 = new VideoLearningLog();
        log2.setWatchedSeconds(15);
        when(videoLogRepository.findByVideoIdAndStudentId(10L, 5L)).thenReturn(List.of(log, log2));
        Map<String, Object> progress = videoController.getVideoProgress(10L, "Bearer user-5").getData();
        assertThat(progress).containsEntry("watchedSeconds", 35);
        assertThatThrownBy(() -> videoController.getVideoProgress(10L, "bad-token"))
                .isInstanceOf(BusinessException.class);

        videoController.deleteVideo(10L);
        assertThat(uploaded.getDeleted()).isTrue();

        assertThatThrownBy(() -> videoController.uploadVideo(
                new MockMultipartFile("file", "empty.mp4", "video/mp4", new byte[0]),
                1L, 2L, "Empty", null, null, null, 0
        )).isInstanceOf(BusinessException.class);

        ExamPaperRepository examPaperRepository = mock(ExamPaperRepository.class);
        ExamPaperQuestionRepository paperQuestionRepository = mock(ExamPaperQuestionRepository.class);
        QuestionRepository questionRepository = mock(QuestionRepository.class);
        AiPaperGenerateService aiPaperGenerateService = mock(AiPaperGenerateService.class);
        ExamPaperController examPaperController = new ExamPaperController(
                examPaperRepository,
                paperQuestionRepository,
                questionRepository,
                aiPaperGenerateService
        );
        when(examPaperRepository.save(any(ExamPaper.class))).thenAnswer(invocation -> {
            ExamPaper paper = invocation.getArgument(0);
            paper.setId(50L);
            return paper;
        });
        when(paperQuestionRepository.save(any(ExamPaperQuestion.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var identity = ControllerSecurityFixtures.teacher(examPaperController, 2L, 1L);
        var services = ControllerSecurityFixtures.bindings(examPaperController, mock(QuestionKnowledgeRepository.class));
        var paperTasks = mock(LearningTaskRepository.class);
        setField(examPaperController, "tasks", paperTasks);
        var paperKnowledge = mock(com.smartcourse.backend.service.PaperKnowledgeService.class);
        setField(examPaperController, "paperKnowledge", paperKnowledge);
        when(paperKnowledge.prepare(any())).thenReturn(Map.of(
                100L, new com.smartcourse.backend.service.PaperKnowledgeService.Prepared(List.of(11L),"{}",null),
                101L, new com.smartcourse.backend.service.PaperKnowledgeService.Prepared(List.of(12L),"{}",null)));
        var shared = mock(com.smartcourse.backend.service.PythonCourseService.class);
        when(shared.courseId()).thenReturn(3L);
        setField(examPaperController, "editor", new com.smartcourse.backend.service.PaperEditingService(
                examPaperRepository, paperQuestionRepository, paperTasks, paperKnowledge, services, null, shared, identity));
        assertThatThrownBy(() -> examPaperController.createPaper(Map.of(
                "totalScore", 100, "questions", List.of(Map.of("id",100L,"score",5)))))
                .isInstanceOf(BusinessException.class).hasMessageContaining("总分");
        ExamPaper paper = examPaperController.createPaper(Map.of(
                "classId", 1L,
                "paperTitle", "Manual Paper",
                "totalScore", 5,
                "durationMinutes", 60,
                "createdBy", 2L,
                "questions", List.of(Map.of("id", 100L, "score", 5))
        )).getData();
        assertThat(paper.getId()).isEqualTo(50L);
        verify(paperQuestionRepository).save(any(ExamPaperQuestion.class));
        examPaperController.createPaper(Map.of(
                "questions", List.of(Map.of("id", 101L))
        ));
        verify(paperQuestionRepository, times(2)).save(any(ExamPaperQuestion.class));

        Question paperQuestion = new Question();
        paperQuestion.setId(100L);
        paperQuestion.setStem("stem");
        paperQuestion.setQuestionType("SINGLE");
        paperQuestion.setDifficulty("EASY");
        paperQuestion.setScore(new BigDecimal("5"));
        ExamPaperQuestion paperRelation = new ExamPaperQuestion();
        paperRelation.setQuestionId(100L);
        paperRelation.setQuestionScore(new BigDecimal("5"));
        paperRelation.setSortOrder(1);
        when(examPaperRepository.findByClassIdAndDeletedFalse(1L)).thenReturn(List.of(paper));
        ExamPaper deletedPaper = new ExamPaper();
        deletedPaper.setId(51L);
        deletedPaper.setDeleted(true);
        when(examPaperRepository.findByCreatedByAndDeletedFalse(2L)).thenReturn(List.of(paper, deletedPaper));
        paperRelation.setId(1L);
        paperRelation.setPaperId(50L);
        when(paperKnowledge.authorizedQuestions(List.of(100L))).thenReturn(Map.of(100L, paperQuestion));
        when(paperQuestionRepository.findByPaperIdInOrderBySortOrderAsc(List.of(50L))).thenReturn(List.of(paperRelation));
        when(questionRepository.findById(100L)).thenReturn(Optional.of(paperQuestion));
        assertThat((List<?>) examPaperController.listPapers(1L).getData().get(0).get("questions")).hasSize(1);
        assertThat(examPaperController.listPapers(null).getData()).hasSize(1);

        when(examPaperRepository.findById(50L)).thenReturn(Optional.of(paper));
        examPaperController.deletePaper(50L);
        assertThat(paper.getDeleted()).isTrue();

        GradeItemRepository gradeItemRepository = mock(GradeItemRepository.class);
        LearningTaskRepository gradeTaskRepository = mock(LearningTaskRepository.class);
        AiLearningRecommendationService recommendationService = mock(AiLearningRecommendationService.class);
        ClassAccess gradeAccess = mock(ClassAccess.class);
        when(gradeAccess.isTeacher()).thenReturn(true);
        GradeController gradeController = GradeControllerTest.controller(gradeItemRepository,
                gradeTaskRepository,gradeAccess,recommendationService,List.of(5L,6L),List.of());
        LearningTask released = new LearningTask();
        released.setId(35L);
        released.setTaskType("HOMEWORK");
        released.setStatus("GRADED");
        released.setClassId(1L);
        when(gradeTaskRepository.findByClassIdAndDeletedFalse(1L)).thenReturn(List.of(released));
        GradeItem gradeA = new GradeItem();
        gradeA.setClassId(1L);
        gradeA.setTaskId(35L);
        gradeA.setTotalScore(new BigDecimal("100"));
        gradeA.setStudentId(5L);
        gradeA.setScore(new BigDecimal("80"));
        GradeItem gradeB = new GradeItem();
        gradeB.setClassId(1L);
        gradeB.setTaskId(35L);
        gradeB.setTotalScore(new BigDecimal("100"));
        gradeB.setStudentId(6L);
        gradeB.setScore(new BigDecimal("100"));
        when(gradeItemRepository.findByClassIdAndStudentId(1L, 5L)).thenReturn(List.of(gradeA));
        when(gradeItemRepository.findByClassId(1L)).thenReturn(List.of(gradeA, gradeB));

        assertThat(gradeController.listGrades(1L, 5L, 1, 10).getData().getRecords()).containsExactly(gradeA);
        Map<String, Object> summary = gradeController.summary(1L).getData();
        assertThat(summary).containsEntry("averageScore", new BigDecimal("90.00"));
        assertThat(summary).containsEntry("maxScore", new BigDecimal("100.00"));
        assertThat(summary).containsEntry("minScore", new BigDecimal("80.00"));
        when(gradeItemRepository.findByClassId(99L)).thenReturn(List.of());
        assertThat(gradeController.summary(99L).getData()).containsEntry("averageScore", null).containsEntry("count", 0);
    }

    private void setField(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
