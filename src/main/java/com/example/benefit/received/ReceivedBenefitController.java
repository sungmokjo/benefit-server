package com.example.benefit.received;

import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.security.CurrentMember;
import com.example.benefit.received.dto.ReceivedBenefit;
import com.example.benefit.received.dto.ReceivedBenefitCreateRequest;
import com.example.benefit.received.dto.ReceivedBenefitUpdateRequest;
import com.example.benefit.received.dto.ReceivedBenefitsResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;

/**
 * 실제 수령 혜택 API — MY-02 (3단계) / 담당: 박정혁.
 * API-064 GET, API-065 POST, API-066 PATCH, API-067 DELETE (/api/v1/me/received-benefits).
 */
@RestController
@RequestMapping("/api/v1/me/received-benefits")
public class ReceivedBenefitController {

    private final ReceivedBenefitService receivedBenefitService;

    public ReceivedBenefitController(ReceivedBenefitService receivedBenefitService) {
        this.receivedBenefitService = receivedBenefitService;
    }

    /** API-064: 수령 혜택 목록·누적액. */
    @GetMapping
    public ApiResponse<ReceivedBenefitsResponse> list() {
        return ApiResponse.of(receivedBenefitService.list(CurrentMember.id()));
    }

    /** API-065: 수령 혜택 추가. */
    @PostMapping
    public ResponseEntity<ApiResponse<ReceivedBenefit>> create(
            @Valid @RequestBody ReceivedBenefitCreateRequest request) {
        ReceivedBenefit created = receivedBenefitService.create(CurrentMember.id(), request);
        URI location = UriComponentsBuilder.fromPath("/api/v1/me/received-benefits/{id}")
                .buildAndExpand(created.receivedId()).toUri();
        return ResponseEntity.created(location).body(ApiResponse.of(created));
    }

    /** API-066: 수령 혜택 수정. */
    @PatchMapping("/{receivedId}")
    public ApiResponse<ReceivedBenefit> update(
            @PathVariable Long receivedId,
            @Valid @RequestBody ReceivedBenefitUpdateRequest request) {
        return ApiResponse.of(receivedBenefitService.update(CurrentMember.id(), receivedId, request));
    }

    /** API-067: 수령 혜택 삭제. */
    @DeleteMapping("/{receivedId}")
    public ResponseEntity<Void> delete(@PathVariable Long receivedId) {
        receivedBenefitService.delete(CurrentMember.id(), receivedId);
        return ResponseEntity.noContent().build();
    }
}
