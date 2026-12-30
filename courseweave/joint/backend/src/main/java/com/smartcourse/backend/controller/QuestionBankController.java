package com.smartcourse.backend.controller;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.entity.Question;
import com.smartcourse.backend.service.QuestionBankService;
import com.smartcourse.backend.service.QuestionWorkbook;
import java.util.List;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/questions")
public class QuestionBankController {
    private final QuestionBankService bank;
    public QuestionBankController(QuestionBankService bank) { this.bank=bank; }

    @PostMapping("/initialize")
    public ApiResponse<QuestionBankService.BankResult> initialize() {
        return ApiResponse.success(bank.initialize());
    }

    @PostMapping("/{id}/copy")
    public ApiResponse<Question> copy(@PathVariable Long id) {
        return ApiResponse.success(bank.copy(id));
    }

    @PutMapping("/batch")
    public ApiResponse<Map<String,Integer>> update(@RequestBody QuestionBankService.Batch batch) {
        return ApiResponse.success(Map.of("updatedCount",bank.update(batch)));
    }

    @PostMapping(value="/import",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<QuestionBankService.ImportReport> upload(@RequestPart MultipartFile file,
            @RequestParam(defaultValue="false") boolean confirm) {
        return ApiResponse.success(bank.upload(file,confirm));
    }

    @GetMapping("/template")
    public ResponseEntity<byte[]> template() {
        return workbook("python-template",QuestionWorkbook.write(List.of()));
    }

    public record ExportRequest(List<Long> questionIds) {}
    @PostMapping("/export")
    public ResponseEntity<byte[]> export(@RequestBody ExportRequest export) {
        return workbook("python-questions",bank.export(export.questionIds()));
    }

    private ResponseEntity<byte[]> workbook(String name,byte[] data) {
        return ResponseEntity.ok().header("Content-Disposition","attachment; filename="+name+".xlsx")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(data);
    }
}
