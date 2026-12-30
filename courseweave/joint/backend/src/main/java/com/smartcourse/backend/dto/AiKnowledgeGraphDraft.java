package com.smartcourse.backend.dto;

import java.util.List;

public record AiKnowledgeGraphDraft(
        List<Node> nodes,
        List<Edge> edges
) {
    public record Node(
            String name,
            String code,
            String description,
            String difficulty,
            Integer level,
            String parentCode
    ) {
    }

    public record Edge(
            String sourceCode,
            String targetCode,
            String relationType,
            Integer weight
    ) {
    }
}
