package com.smartcourse.backend.controller;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.service.GradePublicationService;
import com.smartcourse.backend.service.GradeReviewService;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/teacher/grades")
public class GradePublicationController {
    private final GradePublicationService publication;
    private final GradeReviewService reviews;

    public GradePublicationController(GradePublicationService publication,GradeReviewService reviews) {
        this.publication=publication;
        this.reviews=reviews;
    }

    @GetMapping("/publication")
    public ApiResponse<List<GradePublicationService.Preview>> preview(@RequestParam List<Long> taskIds) {
        return ApiResponse.success(publication.preview(taskIds));
    }

    @PostMapping("/publication")
    public ApiResponse<List<GradePublicationService.Preview>> publish(@RequestBody GradePublicationService.Request data) {
        return ApiResponse.success(publication.publish(data));
    }

    @GetMapping("/review")
    public ApiResponse<GradeReviewService.Review> review(@RequestParam Long taskId,@RequestParam Long studentId) {
        return ApiResponse.success(reviews.review(taskId,studentId));
    }

    @PostMapping("/review")
    public ApiResponse<GradeReviewService.Review> correct(@RequestBody GradeReviewService.Change data) {
        return ApiResponse.success(reviews.correct(data));
    }
}
