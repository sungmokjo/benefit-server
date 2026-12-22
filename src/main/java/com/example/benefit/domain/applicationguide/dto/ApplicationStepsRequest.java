package com.example.benefit.domain.applicationguide.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * API-089 신청 단계 검수본 저장. sourceUrl 누락은 400이 아니라 422 EVIDENCE_REQUIRED라서 여기서 검사하지 않는다.
 */
public record ApplicationStepsRequest(
        @NotNull @Size(max = 30) List<@NotNull @Valid StepRequest> steps,
        @Size(max = 20) List<@NotBlank @Size(max = 500) String> afterApply,
        @NotNull Boolean verified
) {

    public record StepRequest(
            @NotNull @Min(1) Integer no,
            @NotBlank @Size(max = 200) String title,
            @Size(max = 500) String description,
            @Size(max = 1000) String sourceUrl
    ) {
    }
}
