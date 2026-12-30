package com.smartcourse.backend.controller;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.dto.AiCourseCatalogDraft;
import com.smartcourse.backend.dto.AiKnowledgeGraphDraft;
import com.smartcourse.backend.dto.ApiRequests.AiReviewRequest;
import com.smartcourse.backend.dto.ApiRequests.KnowledgeExtractRequest;
import com.smartcourse.backend.dto.ApiRequests.RecommendationRequest;
import com.smartcourse.backend.entity.AiResult;
import com.smartcourse.backend.repository.AiResultRepository;
import com.smartcourse.backend.service.AiCourseCatalogService;
import com.smartcourse.backend.service.AiKnowledgeGraphService;
import java.time.LocalDateTime;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/ai")
public class AiController {
    @org.springframework.beans.factory.annotation.Autowired private com.smartcourse.backend.service.ClassAccess access;
    @org.springframework.beans.factory.annotation.Autowired private com.smartcourse.backend.service.TeachingScope scope;

    private final AiResultRepository aiResultRepository;
    private final AiKnowledgeGraphService aiKnowledgeGraphService;
    private final AiCourseCatalogService aiCourseCatalogService;

    public AiController(
            AiResultRepository aiResultRepository,
            AiKnowledgeGraphService aiKnowledgeGraphService,
            AiCourseCatalogService aiCourseCatalogService
    ) {
        this.aiResultRepository = aiResultRepository;
        this.aiKnowledgeGraphService = aiKnowledgeGraphService;
        this.aiCourseCatalogService = aiCourseCatalogService;
    }

    public record KnowledgeGraphDraftRequest(Long courseId) {
    }

    @PostMapping("/knowledge-extract")
    public ApiResponse<AiResult> extractKnowledge(@RequestBody KnowledgeExtractRequest request) {
        scope.readResource(request.resourceId());
        throw new BusinessException(501,"此通用功能尚未启用，请使用对应业务页面。");
    }

    @PostMapping("/knowledge-graph-draft")
    public ApiResponse<AiKnowledgeGraphDraft> generateKnowledgeGraphDraft(
            @RequestBody KnowledgeGraphDraftRequest request
    ) {
        return ApiResponse.success(aiKnowledgeGraphService.generateDraft(request.courseId()));
    }

    @PostMapping("/course-catalog-draft")
    public ApiResponse<AiCourseCatalogDraft> generateCourseCatalogDraft(
            @RequestParam Long courseId,
            @RequestParam MultipartFile file
    ) {
        return ApiResponse.success(aiCourseCatalogService.generateDraft(courseId, file));
    }

    @GetMapping("/results/{resultId}")
    public ApiResponse<AiResult> getResult(@PathVariable Long resultId) {
        AiResult result = aiResultRepository.findById(resultId)
                .orElseThrow(() -> new BusinessException(7001, "AI 结果不存在"));
        if (result.getResultType()!=null&&result.getResultType().startsWith("ADVICE"))
            throw new BusinessException(403,"请从相应的业务页面查看建议");
        if ("RESOURCE".equals(result.getTargetType())) scope.readResource(result.getTargetId());
        else if (result.getClassId() != null) access.manage(result.getClassId());
        else throw new BusinessException(403, "该记录尚未关联可管理的教学班");
        return ApiResponse.success(result);
    }

    @PostMapping("/recommendations")
    public ApiResponse<AiResult> createRecommendations(@RequestBody RecommendationRequest request) {
        access.read(request.classId());
        if (!access.isTeacher()) access.self(request.studentId());
        access.studentIn(request.classId(), request.studentId());
        throw new BusinessException(501,"此通用功能尚未启用，请使用对应业务页面。");
    }

    @PostMapping("/review")
    public ApiResponse<AiResult> review(@RequestBody AiReviewRequest request) {
        scope.reviewClass(request.targetType(),request.targetId());
        throw new BusinessException(501,"此通用功能尚未启用，请使用对应业务页面。");
    }
}
