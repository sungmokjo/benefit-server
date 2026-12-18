package com.example.benefit.domain.document.dto;

import com.example.benefit.domain.document.entity.ConditionOperator;
import com.example.benefit.domain.document.entity.DocumentRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * API-088 정책 서류 정규화. 정책 서류 전체를 통째로 교체한다.
 */
public record PolicyDocumentsRequest(
        @NotNull @Size(max = 50) List<@NotNull @Valid DocumentRequest> documents
) {

    public record DocumentRequest(
            @NotNull Long documentId,
            @NotNull DocumentRequirement requirement,
            @Size(max = 500) String conditionText,
            @Valid ConditionRuleRequest conditionRule,
            @NotNull Boolean govCheck,
            @Size(max = 200) String validityText,
            @NotBlank @Size(max = 1000) String sourceText,
            Boolean needsAgencyCheck
    ) {
    }

    public record ConditionRuleRequest(
            @NotBlank @Size(max = 100) String field,
            @NotNull ConditionOperator operator,
            Object value
    ) {
    }
}
