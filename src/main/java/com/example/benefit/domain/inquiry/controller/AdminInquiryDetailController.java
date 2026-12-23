package com.example.benefit.domain.inquiry.controller;

import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.domain.inquiry.dto.AdminInquiryDetail;
import com.example.benefit.domain.inquiry.service.InquiryAdminService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "운영자 - 1:1 문의")
@RestController
@RequiredArgsConstructor
public class AdminInquiryDetailController {

    private final InquiryAdminService inquiryAdminService;

    /** API-150 문의 상세 (운영자 EDITOR). 개인정보를 가려서 주고, 열람한 기록이 감사 로그에 남는다 */
    @GetMapping("/api/v1/admin/inquiries/{inquiryId}")
    public ApiResponse<AdminInquiryDetail> view(@PathVariable Long inquiryId, Principal operator) {
        return ApiResponse.of(inquiryAdminService.view(inquiryId, operator.getName()));
    }
}
