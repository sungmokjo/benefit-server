package com.example.benefit.privacy;

import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.privacy.dto.AdminSuspensionRequest;
import com.example.benefit.privacy.dto.SuspensionRequestProcessRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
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
    public ApiResponse<List<AdminSuspensionRequest>> list(@RequestParam(required = false) SuspensionRequestStatus status,
                                                          @RequestParam(defaultValue = "0") int page,
                                                          @RequestParam(defaultValue = "20") int size) {
        PrivacySuspensionService.AdminPage result = service.adminList(status, page, size);
        return ApiResponse.of(result.items(), result.meta());
    }

    /**
     * 처리(COMPLETED 또는 REJECTED + 안내 문구). COMPLETED면 그 회원의 맞춤 판정과 새 맞춤 정책 알림이 바로 멈추고
     * 만들어 둔 판정 결과가 지워진다. 회원이 다시 켤 때까지 이어진다.
     */
    @PutMapping("/{requestId}/process")
    public ApiResponse<AdminSuspensionRequest> process(@PathVariable Long requestId,
                                                       @Valid @RequestBody SuspensionRequestProcessRequest request,
                                                       Principal operator) {
        return ApiResponse.of(service.process(requestId, request, operator.getName()));
    }
}
