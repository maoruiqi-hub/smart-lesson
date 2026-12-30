package com.smartcourse.backend.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.dto.AiCourseCatalogDraft;
import com.smartcourse.backend.dto.AiKnowledgeGraphDraft;
import com.smartcourse.backend.repository.AiResultRepository;
import com.smartcourse.backend.service.AiCourseCatalogService;
import com.smartcourse.backend.service.AiKnowledgeGraphService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class AiControllerTest {

    @Test
    void generateKnowledgeGraphDraftReturnsStructuredDraft() {
        AiResultRepository aiResultRepository = mock(AiResultRepository.class);
        AiKnowledgeGraphService aiKnowledgeGraphService = mock(AiKnowledgeGraphService.class);
        AiCourseCatalogService aiCourseCatalogService = mock(AiCourseCatalogService.class);
        AiController controller = new AiController(aiResultRepository, aiKnowledgeGraphService, aiCourseCatalogService);

        AiKnowledgeGraphDraft draft = new AiKnowledgeGraphDraft(
                List.of(new AiKnowledgeGraphDraft.Node("函数定义", "KN-01", "desc", "基础", 0, null)),
                List.of()
        );
        when(aiKnowledgeGraphService.generateDraft(9L)).thenReturn(draft);

        ApiResponse<AiKnowledgeGraphDraft> response =
                controller.generateKnowledgeGraphDraft(new AiController.KnowledgeGraphDraftRequest(9L));

        assertThat(response.getData().nodes()).hasSize(1);
        assertThat(response.getData().nodes().get(0).name()).isEqualTo("函数定义");
        assertThat(response.getData().nodes().get(0).code()).isEqualTo("KN-01");
    }

    @Test
    void generateKnowledgeGraphDraftPropagatesBusinessException() {
        AiResultRepository aiResultRepository = mock(AiResultRepository.class);
        AiKnowledgeGraphService aiKnowledgeGraphService = mock(AiKnowledgeGraphService.class);
        AiCourseCatalogService aiCourseCatalogService = mock(AiCourseCatalogService.class);
        AiController controller = new AiController(aiResultRepository, aiKnowledgeGraphService, aiCourseCatalogService);

        when(aiKnowledgeGraphService.generateDraft(9L))
                .thenThrow(new BusinessException(500, "AI 生成结果解析失败，请重试"));

        assertThatThrownBy(() ->
                controller.generateKnowledgeGraphDraft(new AiController.KnowledgeGraphDraftRequest(9L)))
                .hasMessageContaining("AI 生成结果解析失败");
    }

    @Test
    void generateCourseCatalogDraftReturnsStructuredDraft() {
        AiResultRepository aiResultRepository = mock(AiResultRepository.class);
        AiKnowledgeGraphService aiKnowledgeGraphService = mock(AiKnowledgeGraphService.class);
        AiCourseCatalogService aiCourseCatalogService = mock(AiCourseCatalogService.class);
        AiController controller = new AiController(aiResultRepository, aiKnowledgeGraphService, aiCourseCatalogService);

        MockMultipartFile file = new MockMultipartFile("file", "outline.txt", "text/plain", "第一章".getBytes());
        AiCourseCatalogDraft draft = new AiCourseCatalogDraft(List.of(
                new AiCourseCatalogDraft.Node("第1章 函数与极限", "章", "1", null, List.of("函数概念"))
        ));
        when(aiCourseCatalogService.generateDraft(9L, file)).thenReturn(draft);

        ApiResponse<AiCourseCatalogDraft> response = controller.generateCourseCatalogDraft(9L, file);

        assertThat(response.getData().nodes()).hasSize(1);
        assertThat(response.getData().nodes().get(0).code()).isEqualTo("1");
        assertThat(response.getData().nodes().get(0).nodeType()).isEqualTo("章");
    }
}
