package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.AiResult;
import com.smartcourse.backend.entity.LearningTask;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static com.smartcourse.backend.service.ReviewLedger.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GradingFeedbackTest {
    private final LearningTask task = new LearningTask();
    private final GradebookService book = mock(GradebookService.class);
    private final ReviewLedger ledger = mock(ReviewLedger.class);
    private final GradingResults results = new GradingResults(ledger, book, null, null, null);
    private final AiResult event = new AiResult();

    @BeforeEach void setup() {
        var access = mock(ClassAccess.class);
        var scope = mock(TeachingScope.class);
        task.setClassId(10L);
        task.setTaskType("EXAM");
        when(ledger.access()).thenReturn(access);
        when(access.studentId()).thenReturn(42L);
        when(ledger.scope()).thenReturn(scope);
        when(scope.read(9L)).thenReturn(task);
        when(ledger.entries(task, 77L, 42L)).thenReturn(List.of(event));
        event.setResultType(type("CONFIRMED"));
    }

    @Test void unpublishedGradeNeverLoadsAiHistory() {
        when(book.record(10L, 9L, 42L)).thenThrow(new BusinessException(409, "成绩暂未发布"));
        assertEquals(409, assertThrows(BusinessException.class, () -> results.feedback(9L)).getCode());
        verify(ledger, never()).entries(task, 77L, 42L);
    }

    @Test void examShowsOnlyConfirmedPointScoresForTheSameSubmission() {
        Map<String,Object> record = Map.of("sourceId", 77L, "score", 4, "submittedAt", "t1", "questions",
                List.of(Map.of("questionId", 3, "score", 4, "maxScore", 5)));
        when(book.record(10L, 9L, 42L)).thenReturn(record);
        var point = Map.of("name", "私密参考答案", "reason", "私密说明", "evidence", "私密原文",
                "score", 4, "maxScore", 5);
        var approved = Map.of("questions", List.of(Map.of("questionId", 3, "score", 4, "gradingPoints",
                List.of(point), "comment", "私密评语")));
        event.setResultJson(encode(Map.of("review", Map.of("share", true), "submittedAt", "t1",
                "teacherReply", "私密教师回复", "approved", approved)));
        var out = results.feedback(9L);
        assertEquals("得分点 1", JSON.valueToTree(out).at("/points/0/name").asText());
        assertEquals(4, JSON.valueToTree(out).at("/points/0/score").asInt());
        assertFalse(encode(out).contains("私密"));

        event.setResultJson(encode(Map.of("review", Map.of("share", false), "submittedAt", "t1", "approved", approved)));
        assertEquals(record, results.feedback(9L));
        event.setResultJson(encode(Map.of("review", Map.of("share", true), "submittedAt", "t0", "approved", approved)));
        assertEquals(record, results.feedback(9L));
    }

    @Test void reportReturnsApprovedFeedbackButNoPrivateDiscussionOrScoringAdjustments() {
        task.setTaskType("HOMEWORK");
        when(book.record(10L, 9L, 42L)).thenReturn(Map.of("sourceId", 77L, "score", 45, "submittedAt", "t1"));
        var approved = Map.of("reviewFlags", List.of("私密标记"), "dimensions", List.of(
                Map.of("dimensionCode", "R", "reason", "目标明确", "evidence", "私密原文", "score", 20)));
        var review = Map.of("share", true, "adjustment", "私密调分理由",
                "dimensions", Map.of("R", 90, "L", 90, "K", 90, "I", 90));
        event.setResultJson(encode(Map.of("review", review, "approved", approved, "submittedAt", "t1",
                "teacherNote", "私密要求", "teacherReply", "私密回复", "weighted", 45,
                "rubric", GradingRules.defaults())));
        var out = results.feedback(9L);
        assertEquals(90, JSON.valueToTree(out).at("/dimensions/0/score").asInt());
        assertEquals("目标明确", JSON.valueToTree(out).at("/dimensions/0/reason").asText());
        assertFalse(encode(out).contains("私密"));
    }
}
