package com.example.benefit.inquiry;

import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.inquiry.dto.Inquiry;
import com.example.benefit.inquiry.dto.InquiryAnswerRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 운영자 1:1 문의 API (명세 외, ADMIN 전용) / 담당: 이다원.
 * GET /api/v1/admin/inquiries?status=, PUT /api/v1/admin/inquiries/{inquiryId}/answer
 */
@RestController
@RequestMapping("/api/v1/admin/inquiries")
public class AdminInquiryController {

    private final InquiryService inquiryService;

    public AdminInquiryController(InquiryService inquiryService) {
        this.inquiryService = inquiryService;
    }

    /** 문의 목록. status: RECEIVED / ANSWERED (빼면 전체), 최신순. */
    @GetMapping
    public ApiResponse<List<Inquiry>> list(@RequestParam(required = false) InquiryStatus status,
                                           @RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size) {
        InquiryService.InquiryPage result = inquiryService.adminList(status, page, size);
        return ApiResponse.of(result.items(), result.meta());
    }

    /** 답변 등록·수정. 첫 답변이면 회원 알림함에 INQUIRY_ANSWERED 알림이 남는다. */
    @PutMapping("/{inquiryId}/answer")
    public ApiResponse<Inquiry> answer(@PathVariable Long inquiryId, @Valid @RequestBody InquiryAnswerRequest request) {
        return ApiResponse.of(inquiryService.answer(inquiryId, request.answer()));
    }
}
