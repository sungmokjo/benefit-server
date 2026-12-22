package com.example.benefit.domain.aiexplanation.controller;

import com.example.benefit.domain.aiexplanation.dto.AiExampleResponse;
import com.example.benefit.domain.aiexplanation.dto.AiSummaryResponse;
import com.example.benefit.domain.aiexplanation.dto.GlossaryResponse;
import com.example.benefit.domain.aiexplanation.service.AiExampleService;
import com.example.benefit.domain.aiexplanation.service.AiSummaryService;
import com.example.benefit.domain.aiexplanation.service.GlossaryService;
import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.security.CurrentMemberId;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "AI 설명", description = "AI 쉬운 설명, 용어 풀이, 내 상황 기반 생활 예시")
@RestController
@RequiredArgsConstructor
public class AiExplanationController {

    private final AiSummaryService aiSummaryService;
    private final GlossaryService glossaryService;
    private final AiExampleService aiExampleService;

    /** API-038 AI 쉬운 설명 (공개) */
    @GetMapping("/api/v1/policies/{policyId}/ai-summary")
    public ApiResponse<AiSummaryResponse> getSummary(@PathVariable Long policyId) {
        return ApiResponse.of(aiSummaryService.summary(policyId));
    }

    /** API-039 용어 풀이 (공개) */
    @GetMapping("/api/v1/policies/{policyId}/glossary")
    public ApiResponse<GlossaryResponse> getGlossary(@PathVariable Long policyId) {
        return ApiResponse.of(glossaryService.glossary(policyId));
    }

    /** API-040 내 상황 기반 생활 예시 (회원) */
    @PostMapping("/api/v1/me/policies/{policyId}/ai-examples")
    public ApiResponse<AiExampleResponse> createExamples(@CurrentMemberId Long memberId, @PathVariable Long policyId) {
        return ApiResponse.of(aiExampleService.examples(memberId, policyId));
    }
}
