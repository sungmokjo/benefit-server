package com.example.benefit.privacy;

import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.security.CurrentMember;
import com.example.benefit.privacy.dto.SuspensionRequest;
import com.example.benefit.privacy.dto.SuspensionRequestCreateRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 개인정보 처리 정지 요청 API (PRF-02, S12 개인정보 관리, 회원) / 담당: 이다원.
 * 명세 외 추가: POST·GET /api/v1/me/privacy/suspension-requests, POST /api/v1/me/privacy/suspension-requests/resume
 */
@RestController
@RequestMapping("/api/v1/me/privacy/suspension-requests")
public class PrivacySuspensionController {

    private final PrivacySuspensionService service;

    public PrivacySuspensionController(PrivacySuspensionService service) {
        this.service = service;
    }

    /** 처리 정지 요청 접수. 처리 전 요청이 있으면 409 SUSPENSION_REQUEST_IN_PROGRESS. */
    @PostMapping
    public ResponseEntity<ApiResponse<SuspensionRequest>> create(@Valid @RequestBody SuspensionRequestCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.of(service.create(CurrentMember.id(), request)));
    }

    /** 내 처리 정지 요청 내역(최신순). */
    @GetMapping
    public ApiResponse<List<SuspensionRequest>> myRequests() {
        return ApiResponse.of(service.myRequests(CurrentMember.id()));
    }

    /** 정지된 처리를 다시 켜고 내 요청 내역(최신순)을 준다. 상황 입력을 마쳤으면 바로 다시 판정한다. 정지 중이 아니면 그대로다. */
    @PostMapping("/resume")
    public ApiResponse<List<SuspensionRequest>> resume() {
        return ApiResponse.of(service.resume(CurrentMember.id()));
    }
}
