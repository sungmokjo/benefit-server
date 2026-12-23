package com.example.benefit.domain.referencevalue.controller;

import com.example.benefit.domain.referencevalue.dto.ReferenceValueApproveResponse;
import com.example.benefit.domain.referencevalue.dto.ReferenceValueCreateRequest;
import com.example.benefit.domain.referencevalue.dto.ReferenceValueCreateResponse;
import com.example.benefit.domain.referencevalue.dto.ReferenceValueListResponse;
import com.example.benefit.domain.referencevalue.entity.ReferenceStatus;
import com.example.benefit.domain.referencevalue.entity.ReferenceType;
import com.example.benefit.domain.referencevalue.service.ReferenceValueAdminService;
import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.domain.referencevalue.dto.ReferenceValueDetailResponse;
import jakarta.validation.Valid;
import java.security.Principal;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 운영자 식별자는 운영자 토큰의 이름(Authentication#getName)이다. 등록자·승인자 비교(2인 검수)에 쓴다.
 */
@Tag(name = "운영자 - 기준값", description = "판정 기준값(기준중위소득·학자금 지원구간 경곗값) 등록·승인. 등록한 운영자가 아닌 다른 운영자가 승인한다")
@RestController
@RequiredArgsConstructor
public class AdminReferenceValueController {

    private final ReferenceValueAdminService referenceValueAdminService;

    /**
     * API-076 기준값 목록 (운영자)
     *
     * @param refType 기준값 유형으로 거른다
     * @param year    연도로 거른다
     * @param status  상태로 거른다(DRAFT 승인 전, ACTIVE 승인됨, RETIRED 안 씀)
     */
    @GetMapping("/api/v1/admin/reference-values")
    public ApiResponse<ReferenceValueListResponse> listReferenceValues(
            @RequestParam(required = false) ReferenceType refType,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) ReferenceStatus status) {
        return ApiResponse.of(referenceValueAdminService.list(refType, year, status));
    }

    /** 기준값 상세 (운영자, 승인 담당 포함). 가구원 수별 금액까지 준다. 승인은 되돌릴 수 없으니 먼저 확인한다 */
    @GetMapping("/api/v1/admin/reference-values/{referenceId}")
    public ApiResponse<ReferenceValueDetailResponse> getReferenceValue(@PathVariable Long referenceId) {
        return ApiResponse.of(referenceValueAdminService.get(referenceId));
    }

    /** API-077 기준값 등록 (운영자) */
    @PostMapping("/api/v1/admin/reference-values")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ReferenceValueCreateResponse> createReferenceValue(
            Principal operator,
            @Valid @RequestBody ReferenceValueCreateRequest request) {
        return ApiResponse.of(referenceValueAdminService.create(request, operator.getName()));
    }

    /** API-078 기준값 승인 (운영자 승인 권한) */
    @PostMapping("/api/v1/admin/reference-values/{referenceId}/approve")
    public ApiResponse<ReferenceValueApproveResponse> approveReferenceValue(
            Principal approver,
            @PathVariable Long referenceId) {
        return ApiResponse.of(referenceValueAdminService.approve(referenceId, approver.getName()));
    }
}
