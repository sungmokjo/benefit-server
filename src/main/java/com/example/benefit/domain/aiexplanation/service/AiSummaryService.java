package com.example.benefit.domain.aiexplanation.service;

import com.example.benefit.domain.aiexplanation.dto.AiSummaryResponse;
import com.example.benefit.domain.aiexplanation.dto.SummaryContent;
import com.example.benefit.domain.aiexplanation.entity.PolicyAiSummary;
import com.example.benefit.domain.aiexplanation.repository.PolicyAiSummaryRepository;
import com.example.benefit.domain.aiexplanation.entity.SummaryStatus;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import com.example.benefit.domain.policy.service.SourceHash;
import com.example.benefit.common.ai.AiFallbackReason;
import com.example.benefit.common.ai.StructuredAiClient;
import com.example.benefit.common.time.KoreanTime;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * 정책 AI 설명 조회(AI-01, API-038). 원문 해시로 캐시하고, 없으면 비동기로 만들며 그동안은 원문만 보여주게 한다.
 */
@Service
@RequiredArgsConstructor
public class AiSummaryService {

    /** 프롬프트·검증 규칙을 바꾸면 올린다. 해시가 달라져 모두 다시 만든다. */
    static final String PROMPT_VERSION = "summary-v1";
    /** GENERATING이 이보다 오래되면(서버 재시작 등) 다시 잡는다. LLM_UNAVAILABLE도 이 간격으로 재시도한다. */
    static final Duration RETRY_AFTER = Duration.ofMinutes(10);

    private final PolicyRepository policyRepository;
    private final PolicyAiSummaryRepository summaryRepository;
    private final StructuredAiClient aiClient;
    private final ApplicationEventPublisher eventPublisher;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    @Transactional
    public AiSummaryResponse summary(Long policyId) {
        PolicySource source = PolicySource.of(policyRepository.getById(policyId));
        if (source.tooShort()) {
            return AiSummaryResponse.unavailable(AiFallbackReason.SOURCE_TOO_SHORT);
        }
        String hash = hashOf(source);
        Optional<PolicyAiSummary> cached = summaryRepository.findById(policyId)
                .filter(summary -> summary.getSourceHash().equals(hash));
        if (cached.isPresent()) {
            PolicyAiSummary summary = cached.get();
            switch (summary.getStatus()) {
                case READY -> {
                    return AiSummaryResponse.of(jsonMapper.readValue(summary.getContentJson(), SummaryContent.class),
                            KoreanTime.toOffset(summary.getGeneratedAt()));
                }
                case VALIDATION_FAILED -> {
                    return AiSummaryResponse.unavailable(AiFallbackReason.VALIDATION_FAILED);
                }
                case GENERATING, LLM_UNAVAILABLE -> {
                    // 오래된 경우에만 아래에서 다시 잡는다
                }
            }
        }
        if (!aiClient.available()) {
            return AiSummaryResponse.unavailable(AiFallbackReason.LLM_UNAVAILABLE);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        if (summaryRepository.claim(policyId, hash, now, now.minus(RETRY_AFTER))) {
            eventPublisher.publishEvent(new AiSummaryRequestedEvent(policyId, hash));
            return AiSummaryResponse.unavailable(AiFallbackReason.GENERATING);
        }
        return cached.filter(summary -> summary.getStatus() == SummaryStatus.LLM_UNAVAILABLE)
                .map(summary -> AiSummaryResponse.unavailable(AiFallbackReason.LLM_UNAVAILABLE))
                .orElseGet(() -> AiSummaryResponse.unavailable(AiFallbackReason.GENERATING));
    }

    static String hashOf(PolicySource source) {
        return SourceHash.of(PROMPT_VERSION + "\u0000" + source.fingerprint());
    }
}
