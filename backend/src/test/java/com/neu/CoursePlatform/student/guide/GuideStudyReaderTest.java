package com.neu.CoursePlatform.student.guide;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.neu.CoursePlatform.student.guide.service.GuideStudyReader;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.function.BiFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GuideStudyReaderTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @SuppressWarnings("unchecked")
    @Test
    void missingBeanReturnsUnavailableWithoutThrowing() {
        ObjectProvider<BiFunction<String, String, JsonNode>> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        GuideStudyReader.ReadResult result = new GuideStudyReader(provider, mapper, null).read("7701", "1");
        assertFalse(result.available());
        assertEquals(null, result.snapshot());
        assertTrue(result.message().contains("暂未"));
    }

    @SuppressWarnings("unchecked")
    @Test
    void parsesSnapshotAndPreservesStringIds() throws Exception {
        ObjectProvider<BiFunction<String, String, JsonNode>> provider = mock(ObjectProvider.class);
        JsonNode node = mapper.readTree("{\"courseCode\":\"1\",\"evidenceVersion\":\"e12\",\"nodes\":[{\"kpId\":\"00102\",\"name\":\"切片\",\"mastery\":55,\"canDrill\":true}],\"behavior\":[]}");
        when(provider.getIfAvailable()).thenReturn((s, c) -> node);
        GuideStudyReader.ReadResult result = new GuideStudyReader(provider, mapper, null).read("7701", "1");
        assertTrue(result.available());
        assertEquals("00102", result.snapshot().nodes().get(0).kpId());
        assertEquals(55, result.snapshot().nodes().get(0).mastery());
        assertTrue(result.snapshot().behavior() != null && result.snapshot().behavior().isEmpty());
    }

    @SuppressWarnings("unchecked")
    @Test
    void nullOrInvalidSnapshotDegrades() {
        ObjectProvider<BiFunction<String, String, JsonNode>> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn((s, c) -> null);
        GuideStudyReader reader = new GuideStudyReader(provider, mapper, null);
        assertFalse(reader.read("7701", "1").available());

        when(provider.getIfAvailable()).thenReturn((s, c) -> {
            throw new IllegalStateException("boom");
        });
        GuideStudyReader.ReadResult failed = reader.read("7701", "1");
        assertFalse(failed.available());
        assertTrue(failed.message().contains("解析失败"));
    }
}
