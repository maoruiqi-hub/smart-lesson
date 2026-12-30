package com.smartcourse.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.smartcourse.backend.dto.AiCourseCatalogDraft;
import com.smartcourse.backend.entity.TeachingClass;
import com.smartcourse.backend.repository.TeachingClassRepository;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class AiCourseCatalogServiceTest {

    @Test
    void generateDraftParsesAiCatalogJson() {
        AiChatService aiChatService = mock(AiChatService.class);
        TeachingClassRepository teachingClassRepository = mock(TeachingClassRepository.class);
        AiCourseCatalogService service = new AiCourseCatalogService(aiChatService, teachingClassRepository);

        TeachingClass teachingClass = new TeachingClass();
        teachingClass.setId(9L);
        teachingClass.setClassName("高等数学");
        teachingClass.setSemester("2025-2026学年春季学期");
        teachingClass.setCourseInfoJson("{\"name\":\"高等数学\"}");
        when(teachingClassRepository.findById(9L)).thenReturn(Optional.of(teachingClass));

        when(aiChatService.generateCourseCatalogDraft(contains("函数与极限")))
                .thenReturn("""
                        {
                          "nodes": [
                            {
                              "title": "第1章 函数与极限",
                              "nodeType": "章",
                              "code": "1",
                              "parentCode": null,
                              "knowledgePoints": ["函数概念", "极限定义"]
                            },
                            {
                              "title": "1.1 函数概念",
                              "nodeType": "节",
                              "code": "1.1",
                              "parentCode": "1",
                              "knowledgePoints": ["定义域", "值域"]
                            }
                          ]
                        }
                        """);

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "outline.txt",
                "text/plain",
                "第一章 函数与极限\n第一节 函数概念".getBytes(StandardCharsets.UTF_8)
        );

        AiCourseCatalogDraft draft = service.generateDraft(9L, file);

        assertThat(draft.nodes()).hasSize(2);
        assertThat(draft.nodes().get(0).title()).isEqualTo("第1章 函数与极限");
        assertThat(draft.nodes().get(0).nodeType()).isEqualTo("章");
        assertThat(draft.nodes().get(1).parentCode()).isEqualTo("1");
        assertThat(draft.nodes().get(1).knowledgePoints()).containsExactly("定义域", "值域");
    }
}
