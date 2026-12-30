package com.smartcourse.backend.controller;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.service.GradebookService;
import com.smartcourse.backend.service.GradeMath.Weight;
import com.smartcourse.backend.service.GradeWorkbook;
import java.util.*;
import org.springframework.http.*;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/gradebook")
public class GradebookController {
    private final GradebookService books;
    public GradebookController(GradebookService books) { this.books=books; }

    @GetMapping
    public ApiResponse<GradebookService.Book> book(@RequestParam Long classId, @ParameterObject @ModelAttribute GradebookService.Filter filters) {
        return ApiResponse.success(books.read(classId,filters));
    }

    @GetMapping("/record")
    public ApiResponse<Map<String,Object>> detail(@RequestParam Long classId,@RequestParam Long taskId,
                                                 @RequestParam(required=false) Long studentId) {
        return ApiResponse.success(books.record(classId,taskId,studentId));
    }

    public record WeightInput(String label, java.math.BigDecimal value) {}
    public record Settings(List<WeightInput> weights,Integer version) {}
    @PutMapping("/weights")
    public ApiResponse<GradebookService.Book> save(@RequestParam Long classId,@RequestBody Settings body) {
        List<Weight> values=body.weights()==null ? List.of() : body.weights().stream()
                .map(row->row==null ? null : new Weight(row.label(),row.value(),0)).toList();
        return ApiResponse.success(books.save(classId,values,body.version()));
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam Long classId,@ParameterObject @ModelAttribute GradebookService.Filter filters) {
        return GradeWorkbook.download(books.read(classId,filters,true), filters);
    }
}
