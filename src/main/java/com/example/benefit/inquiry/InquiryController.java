package com.example.benefit.inquiry;

import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.security.CurrentMember;
import com.example.benefit.inquiry.dto.Inquiry;
import com.example.benefit.inquiry.dto.InquiryCreateRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.List;

/**
 * 1:1 문의 API (S16·S12, 회원) / 담당: 이다원.
 * API-124 POST, API-125 GET (/api/v1/me/inquiries).
 */
@RestController
@RequestMapping("/api/v1/me/inquiries")
public class InquiryController {

    private final InquiryService inquiryService;

    public InquiryController(InquiryService inquiryService) {
        this.inquiryService = inquiryService;
    }

    /** API-124: 1:1 문의 등록. */
    @PostMapping
    public ResponseEntity<ApiResponse<Inquiry>> create(@Valid @RequestBody InquiryCreateRequest request) {
        Inquiry created = inquiryService.create(CurrentMember.id(), request);
        URI location = UriComponentsBuilder.fromPath("/api/v1/me/inquiries/{id}")
                .buildAndExpand(created.inquiryId()).toUri();
        return ResponseEntity.created(location).body(ApiResponse.of(created));
    }

    /** API-125: 내 문의 내역. page는 0부터, size 기본 20·최대 50. */
    @GetMapping
    public ApiResponse<List<Inquiry>> list(@RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size) {
        InquiryService.InquiryPage result = inquiryService.list(CurrentMember.id(), page, size);
        return ApiResponse.of(result.items(), result.meta());
    }
}
