package com.example.benefit.application;

import com.example.benefit.application.dto.ApplicationCreateRequest;
import com.example.benefit.application.dto.ApplicationResponse;
import com.example.benefit.application.dto.ApplicationUpdateRequest;
import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.response.PageMeta;
import com.example.benefit.common.security.CurrentMember;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.List;

/**
 * 신청 이력 API — MY-01 (2단계) / 담당: 박정혁.
 * API-060 GET, API-061 POST, API-062 PATCH, API-063 DELETE (/api/v1/me/applications).
 */
@RestController
@RequestMapping("/api/v1/me/applications")
public class ApplicationController {

    private static final int DEFAULT_SIZE = 20;
    private static final int MAX_SIZE = 50;

    private final ApplicationService applicationService;

    public ApplicationController(ApplicationService applicationService) {
        this.applicationService = applicationService;
    }

    /** API-060: 신청 이력 목록(페이지). */
    @GetMapping
    public ApiResponse<List<ApplicationResponse>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int p = Math.max(page, 0);
        int s = Math.min(Math.max(size, 1), MAX_SIZE);
        Long memberId = CurrentMember.id();
        List<ApplicationResponse> items = applicationService.list(memberId, p, s);
        return ApiResponse.of(items, PageMeta.of(p, s, applicationService.count(memberId)));
    }

    /** API-061: 신청 이력 추가. */
    @PostMapping
    public ResponseEntity<ApiResponse<ApplicationResponse>> create(
            @Valid @RequestBody ApplicationCreateRequest request) {
        ApplicationResponse created = applicationService.create(CurrentMember.id(), request);
        URI location = UriComponentsBuilder.fromPath("/api/v1/me/applications/{id}")
                .buildAndExpand(created.applicationId()).toUri();
        return ResponseEntity.created(location).body(ApiResponse.of(created));
    }

    /** API-062: 신청 상태 변경. */
    @PatchMapping("/{applicationId}")
    public ApiResponse<ApplicationResponse> update(
            @PathVariable Long applicationId,
            @Valid @RequestBody ApplicationUpdateRequest request) {
        return ApiResponse.of(applicationService.update(CurrentMember.id(), applicationId, request));
    }

    /** API-063: 신청 이력 삭제. */
    @DeleteMapping("/{applicationId}")
    public ResponseEntity<Void> delete(@PathVariable Long applicationId) {
        applicationService.delete(CurrentMember.id(), applicationId);
        return ResponseEntity.noContent().build();
    }
}
