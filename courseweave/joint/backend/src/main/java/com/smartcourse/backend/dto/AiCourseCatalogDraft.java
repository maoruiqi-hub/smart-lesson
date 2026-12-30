package com.smartcourse.backend.dto;

import java.util.List;

public record AiCourseCatalogDraft(
        List<Node> nodes
) {
    public record Node(
            String title,
            String nodeType,
            String code,
            String parentCode,
            List<String> knowledgePoints
    ) {
    }
}
