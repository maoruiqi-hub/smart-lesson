package com.smartcourse.backend.service;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReportExerciseTest {
    @Test void checkBeforeFirstChunk(){
        var router=mock(AiRouter.class);
        when(router.generate(eq(AiScene.CHAT),anyString(),anyString())).thenReturn("目标：累加\n**参考写法**\nprint(366)");
        var chunks=new ArrayList<String>();
        new AiChatService(router).chatStream("出练习","本班学习报告（当前统计）",chunks::add);
        assertEquals(1,chunks.size());
        assertTrue(chunks.get(0).contains("练习目标"));
        assertFalse(chunks.get(0).contains("366"));
        assertEquals("输入：整数。要求：求和。",AiChatService.exercise("输入：整数。要求：求和。"));
    }
}
