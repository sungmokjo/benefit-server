package com.example.benefit.domain.aiexplanation.controller;

import com.example.benefit.domain.aiexplanation.dto.AiExampleResponse;
import com.example.benefit.domain.aiexplanation.dto.AiSummaryResponse;
import com.example.benefit.domain.aiexplanation.dto.GlossaryResponse;
import com.example.benefit.domain.aiexplanation.service.AiExampleService;
import com.example.benefit.domain.aiexplanation.service.AiSummaryService;
import com.example.benefit.domain.aiexplanation.service.GlossaryService;
import com.example.benefit.common.ai.AiFallbackReason;
import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.security.CurrentMemberId;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.async.DeferredResult;

@Tag(name = "AI 설명", description = "AI 쉬운 설명, 용어 풀이, 내 상황 기반 생활 예시")
@RestController
@RequiredArgsConstructor
public class AiExplanationController {

    /** 설명을 만드는 동안 기다리게 하는 시간. nginx가 응답을 기다리는 60초보다 짧게 둔다. */
    private static final Duration SUMMARY_WAIT = Duration.ofSeconds(40);

    private final AiSummaryService aiSummaryService;
    private final GlossaryService glossaryService;
    private final AiExampleService aiExampleService;

    /**
     * API-038 AI 쉬운 설명 (공개). 아직 없으면 만들어질 때까지 기다렸다 답한다(기다리는 동안 서버 스레드는 쓰지 않는다).
     * 너무 오래 걸리면 GENERATING으로 답하고, 만들던 설명은 다음에 열 때 보여준다.
     */
    @GetMapping("/api/v1/policies/{policyId}/ai-summary")
    public DeferredResult<ApiResponse<AiSummaryResponse>> getSummary(@PathVariable Long policyId) {
        DeferredResult<ApiResponse<AiSummaryResponse>> response = new DeferredResult<>(SUMMARY_WAIT.toMillis(),
                () -> ApiResponse.of(AiSummaryResponse.unavailable(AiFallbackReason.GENERATING)));
        aiSummaryService.summary(policyId).thenAccept(summary -> response.setResult(ApiResponse.of(summary)));
        return response;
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
