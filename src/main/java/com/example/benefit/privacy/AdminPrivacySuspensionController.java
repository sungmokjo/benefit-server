package com.example.benefit.privacy;

import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.privacy.dto.SuspensionRequest;
import com.example.benefit.privacy.dto.SuspensionRequestProcessRequest;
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
 * 운영자 개인정보 처리 정지 요청 API (명세 외, ADMIN 전용) / 담당: 이다원.
 * GET /api/v1/admin/privacy/suspension-requests?status=, PUT /api/v1/admin/privacy/suspension-requests/{id}/process
 */
@RestController
@RequestMapping("/api/v1/admin/privacy/suspension-requests")
public class AdminPrivacySuspensionController {

    private final PrivacySuspensionService service;

    public AdminPrivacySuspensionController(PrivacySuspensionService service) {
        this.service = service;
    }

    /** 요청 목록. status: RECEIVED / COMPLETED / REJECTED (빼면 전체), 오래된 순. */
    @GetMapping
    public ApiResponse<List<SuspensionRequest>> list(@RequestParam(required = false) SuspensionRequestStatus status,
                                                     @RequestParam(defaultValue = "0") int page,
                                                     @RequestParam(defaultValue = "20") int size) {
        PrivacySuspensionService.AdminPage result = service.adminList(status, page, size);
        return ApiResponse.of(result.items(), result.meta());
    }

    /** 처리(COMPLETED 또는 REJECTED + 안내 문구). */
    @PutMapping("/{requestId}/process")
    public ApiResponse<SuspensionRequest> process(@PathVariable Long requestId,
                                                  @Valid @RequestBody SuspensionRequestProcessRequest request) {
        return ApiResponse.of(service.process(requestId, request));
    }
}
