package com.smartcourse.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.dto.AiKnowledgeGraphDraft;
import com.smartcourse.backend.entity.CourseResource;
import com.smartcourse.backend.entity.CourseVideo;
import com.smartcourse.backend.entity.LearningTask;
import com.smartcourse.backend.entity.TeachingClass;
import com.smartcourse.backend.repository.CourseResourceRepository;
import com.smartcourse.backend.repository.CourseVideoRepository;
import com.smartcourse.backend.repository.LearningTaskRepository;
import com.smartcourse.backend.repository.TeachingClassRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class AiKnowledgeGraphServiceTest {

    @Test
    void generateDraftBuildsContextFromCourseMaterials() {
        Fixture fixture = fixture(9L, "{\"courseName\":\"Python Basics\"}", "Python Spring Class");
        when(fixture.aiChatService.generateKnowledgeGraphDraft(contains("Variables")))
                .thenReturn("""
                        {
                          "nodes": [
                            {
                              "name": "Variable",
                              "code": "KN-01",
                              "description": "Understand variables.",
                              "difficulty": "基础",
                              "level": 0,
                              "parentCode": null
                            }
                          ],
                          "edges": []
                        }
                        """);

        AiKnowledgeGraphDraft draft = fixture.service.generateDraft(9L);

        assertThat(draft.nodes()).hasSize(1);
        assertThat(draft.nodes().get(0).name()).isEqualTo("Variable");
    }

    @Test
    void generateDraftAcceptsValidEnumsAndPlainJsonWhenCourseInfoIsBlank() {
        Fixture fixture = fixture(1L, " ", "Class A");
        when(fixture.aiChatService.generateKnowledgeGraphDraft(contains("Class A"))).thenReturn("""
                {
                  "nodes": [
                    {"name": "Root", "code": "N1", "description": "root", "difficulty": "入门", "level": 0, "parentCode": null},
                    {"name": "Child", "code": "N2", "description": "child", "difficulty": "基础", "level": 1, "parentCode": "N1"}
                  ],
                  "edges": [
                    {"sourceCode": "N1", "targetCode": "N2", "relationType": "CONTAINS", "weight": 2}
                  ]
                }
                """);

        AiKnowledgeGraphDraft draft = fixture.service.generateDraft(1L);

        assertThat(draft.nodes()).hasSize(2);
        assertThat(draft.nodes().get(0).difficulty()).isEqualTo("入门");
        assertThat(draft.edges()).hasSize(1);
        assertThat(draft.edges().get(0).relationType()).isEqualTo("CONTAINS");
    }

    @Test
    void generateDraftFallsBackToClassNameWhenCourseInfoJsonIsInvalid() {
        Fixture fixture = fixture(1L, "{bad-json", "Class A");
        when(fixture.aiChatService.generateKnowledgeGraphDraft(contains("Class A"))).thenReturn(validDraftJson());

        assertThat(fixture.service.generateDraft(1L).nodes()).hasSize(1);
    }

    @Test
    void generateDraftRejectsInvalidAiPayloads() {
        Fixture emptyNodes = fixture(1L, "{}", "Class A");
        when(emptyNodes.aiChatService.generateKnowledgeGraphDraft(org.mockito.ArgumentMatchers.anyString()))
                .thenReturn("{\"nodes\":[],\"edges\":[]}");
        assertThatThrownBy(() -> emptyNodes.service.generateDraft(1L)).isInstanceOf(BusinessException.class);

        Fixture blankCode = fixture(1L, "{}", "Class A");
        when(blankCode.aiChatService.generateKnowledgeGraphDraft(org.mockito.ArgumentMatchers.anyString()))
                .thenReturn("""
                        {"nodes":[{"name":"No code","code":" ","description":"","difficulty":"BAD","level":0}],"edges":[]}
                        """);
        assertThatThrownBy(() -> blankCode.service.generateDraft(1L)).isInstanceOf(BusinessException.class);

        Fixture malformed = fixture(1L, "{}", "Class A");
        when(malformed.aiChatService.generateKnowledgeGraphDraft(org.mockito.ArgumentMatchers.anyString()))
                .thenReturn("not-json");
        assertThatThrownBy(() -> malformed.service.generateDraft(1L)).isInstanceOf(BusinessException.class);
    }

    private Fixture fixture(Long classId, String courseInfoJson, String className) {
        AiChatService aiChatService = mock(AiChatService.class);
        TeachingClassRepository classRepository = mock(TeachingClassRepository.class);
        CourseVideoRepository videoRepository = mock(CourseVideoRepository.class);
        CourseResourceRepository resourceRepository = mock(CourseResourceRepository.class);
        LearningTaskRepository taskRepository = mock(LearningTaskRepository.class);
        AiKnowledgeGraphService service = new AiKnowledgeGraphService(
                aiChatService,
                classRepository,
                videoRepository,
                resourceRepository,
                taskRepository
        );

        TeachingClass teachingClass = new TeachingClass();
        teachingClass.setId(classId);
        teachingClass.setClassName(className);
        teachingClass.setSemester("2026 Spring");
        teachingClass.setCourseInfoJson(courseInfoJson);
        when(classRepository.findById(classId)).thenReturn(Optional.of(teachingClass));

        CourseVideo video = new CourseVideo();
        video.setChapterTitle("Chapter 1");
        video.setTitle("Variables");
        video.setDescription("Basic syntax");
        video.setSortOrder(1);
        when(videoRepository.findByClassIdAndDeletedFalseOrderBySortOrderAsc(classId)).thenReturn(List.of(video));

        CourseResource resource = new CourseResource();
        resource.setResourceType("PDF");
        resource.setResourceTitle("Functions handout");
        resource.setFileName("functions.pdf");
        resource.setSortOrder(1);
        when(resourceRepository.findByClassIdAndDeletedFalse(classId)).thenReturn(List.of(resource));

        LearningTask task = new LearningTask();
        task.setTaskType("HOMEWORK");
        task.setTaskTitle("Variable practice");
        task.setDescription("Practice variable naming");
        task.setSubmitMethod("TEXT");
        task.setTotalScore(BigDecimal.valueOf(100));
        when(taskRepository.findByClassIdAndDeletedFalse(classId)).thenReturn(List.of(task));

        return new Fixture(service, aiChatService);
    }

    private String validDraftJson() {
        return """
                {"nodes":[{"name":"Root","code":"N1","description":"","difficulty":"BAD","level":0}],"edges":[]}
                """;
    }

    private record Fixture(AiKnowledgeGraphService service, AiChatService aiChatService) {
    }
}
