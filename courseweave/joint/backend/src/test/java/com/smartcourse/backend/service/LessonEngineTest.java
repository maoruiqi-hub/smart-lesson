package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class LessonEngineTest {
    @Test void explicitWorkflowRequiresConfigurationAndNeverFallsBack() {
        var router=mock(AiRouter.class);
        var extraction=new LessonExtraction(null,null,router);
        when(router.provider(AiScene.GRAPH)).thenReturn(AiRouter.Provider.DISABLED);
        assertThatThrownBy(()->extraction.engine(true,"dify")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(()->extraction.engine(false,"dify")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(()->extraction.engine(true,"invalid")).isInstanceOf(BusinessException.class);
        assertThat(extraction.engine(false,"auto")).isEqualTo("本地提取");
        when(router.provider(AiScene.GRAPH)).thenReturn(AiRouter.Provider.DIFY);
        when(router.value("dify.knowledge-graph-workflow-key")).thenReturn("", "configured");
        assertThat(extraction.difyConfigured()).isFalse();
        String method=extraction.engine(true,"dify");
        assertThat(method).isEqualTo("AI 提取");
        when(router.generate(eq(AiScene.GRAPH),anyString(),eq("正文"))).thenReturn("结果");
        assertThat(extraction.model("正文",method)).isEqualTo("结果");
        assertThatThrownBy(()->extraction.engine(true,"local")).isInstanceOf(BusinessException.class);
        assertThat(extraction.engine(true,"auto")).isEqualTo(method);
    }
}
