package com.example.benefit.domain.collection.controller;

import com.example.benefit.domain.collection.dto.CollectionRunListResponse;
import com.example.benefit.domain.collection.dto.CollectionRunRequest;
import com.example.benefit.domain.collection.dto.CollectionRunResponse;
import com.example.benefit.domain.collection.service.CollectionRunService;
import com.example.benefit.common.response.ApiResponse;
import jakarta.validation.Valid;
import java.security.Principal;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "운영자 - 수집", description = "정책 데이터 수동 수집과 진행 상태")
@RestController
@RequiredArgsConstructor
public class CollectionAdminController {

    private final CollectionRunService collectionRunService;

    /**
     * API-083 수동 수집 실행 (운영자)
     *
     * @param source 수집 원천: GOV24, BOKJIRO_CENTRAL, BOKJIRO_LOCAL, YOUTH_CENTER, KOSAF
     */
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PostMapping("/api/v1/admin/collection/sources/{source}/runs")
    public ApiResponse<CollectionRunResponse> run(@PathVariable String source, @Valid @RequestBody CollectionRunRequest request,
                                                  Principal principal) {
        return ApiResponse.of(collectionRunService.start(source, request, principal.getName()));
    }

    /** 최근 수집 실행 20건 (운영자). 시작한 수집이 끝났는지, 몇 건 받았는지, 실패했다면 왜인지 본다 */
    @GetMapping("/api/v1/admin/collection/runs")
    public ApiResponse<CollectionRunListResponse> recentRuns() {
        return ApiResponse.of(collectionRunService.recentRuns());
    }
}
