package com.smartcourse.backend.dto;

import java.math.BigDecimal;
import java.util.List;

/** These objects describe teaching proposals only. They never create a task, a grade or an exam. */
public final class AssistantRequests {
    private AssistantRequests() {}
    public record GrantRequest(String label, Integer hours, Boolean drafts, Boolean previewOnly) {
        public GrantRequest(String label,Integer hours,Boolean drafts) { this(label,hours,drafts,false); }
        public GrantRequest { drafts = Boolean.TRUE.equals(drafts); }
    }
    public record SourceLine(String source, String location, String role, String text, String fingerprint) {}
    public record QuestionDraft(String type, String stem, List<String> options, String answer,
                                String analysis, BigDecimal points, List<Long> knowledgeNodeIds,
                                String source, Boolean selected, String reviewNote, Integer estimatedMinutes) {
        public QuestionDraft { selected = Boolean.TRUE.equals(selected); }
    }
    public record Proposal(String kind, String title, Long classId, Long graphVersion, String description,
                           String taskType, List<Long> knowledgeNodeIds, List<QuestionDraft> questions,
                           List<SourceLine> sources, String aiPolicy, String probe, Integer minutes,
                           String expiresOn, Boolean share) {
        public Proposal { share = Boolean.TRUE.equals(share); }
    }
    public record CreateDraft(String requestId, Proposal proposal) {}
    public record ReviewDraft(Long revision, String action, Proposal proposal, String reason) {}
    public record Outcome(Long courseId, Long classId, Long graphVersion, Long referenceId, Long draftRevision,
                          String externalTaskId, String taskVersion, String roundId,
                          Long knowledgeNodeId, String stage, Integer enrolled, Integer responded,
                          Integer assessed, Integer correct, Integer missedUnmatched, Integer missedRepeat,
                          String action) {}
}
