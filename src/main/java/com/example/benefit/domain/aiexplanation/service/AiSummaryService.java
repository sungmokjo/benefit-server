package com.example.benefit.domain.aiexplanation.service;

import com.example.benefit.common.ai.AiFallbackReason;
import com.example.benefit.common.ai.AiProperties;
import com.example.benefit.common.ai.StructuredAiClient;
import com.example.benefit.common.time.KoreanTime;
import com.example.benefit.domain.aiexplanation.dto.AiSummaryResponse;
import com.example.benefit.domain.aiexplanation.dto.SummaryContent;
import com.example.benefit.domain.aiexplanation.entity.PolicyAiSummary;
import com.example.benefit.domain.aiexplanation.entity.SummaryStatus;
import com.example.benefit.domain.aiexplanation.repository.PolicyAiSummaryRepository;
import com.example.benefit.domain.policy.service.SourceHash;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/**
 * 정책 AI 설명(AI-01, API-038). 원문 해시로 캐시하고, 없으면 만든다.
 * 화면은 한 번만 부르고 다시 묻지 않으므로 만드는 동안 기다리게 했다가 다 되면 답한다.
 * AI를 부르는 동안 DB 트랜잭션을 잡지 않는다.
 */
@Slf4j
@Service
public class AiSummaryService {

    /** 프롬프트·검증 규칙·원문 묶음을 바꾸면 올린다. 해시가 달라져 모두 다시 만든다. */
    static final String PROMPT_VERSION = "summary-v2";
    /** GENERATING이 이보다 오래되면(서버 재시작 등) 다시 잡는다. LLM_UNAVAILABLE도 이 간격으로 재시도한다. */
    static final Duration RETRY_AFTER = Duration.ofMinutes(10);
    /** 만드는 중이거나 차례를 기다리는 설명 수. 누구나 볼 수 있는 화면이라, 한꺼번에 열려도 끝없이 쌓이지 않게 한다. */
    static final int MAX_PENDING = 20;

    private final PolicySourceReader sourceReader;
    private final PolicyAiSummaryRepository summaryRepository;
    private final AiSummaryGenerator generator;
    private final StructuredAiClient aiClient;
    private final AiProperties aiProperties;
    private final Executor executor;
    private final JsonMapper jsonMapper;
    private final Clock clock;
    /** 이 서버가 만들고 있는 설명. 같은 정책을 연 사람들은 같은 결과를 기다린다. */
    private final Map<Long, CompletableFuture<AiSummaryResponse>> pending = new ConcurrentHashMap<>();

    AiSummaryService(PolicySourceReader sourceReader, PolicyAiSummaryRepository summaryRepository,
                     AiSummaryGenerator generator, StructuredAiClient aiClient, AiProperties aiProperties,
                     @Qualifier("aiSummaryExecutor") Executor executor, JsonMapper jsonMapper, Clock clock) {
        this.sourceReader = sourceReader;
        this.summaryRepository = summaryRepository;
        this.generator = generator;
        this.aiClient = aiClient;
        this.aiProperties = aiProperties;
        this.executor = executor;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    /** 지금 답할 수 있으면 끝난 결과, 만들어야 하면 다 만들었을 때 끝나는 결과. 만들지 못해도 예외 없이 이유를 담아 끝난다. */
    public CompletableFuture<AiSummaryResponse> summary(Long policyId) {
        PolicySource source = sourceReader.read(policyId);
        CompletableFuture<AiSummaryResponse> running = pending.get(policyId);
        if (running != null) {
            return running;
        }
        Optional<AiSummaryResponse> saved = saved(policyId, source);
        if (saved.isPresent()) {
            return CompletableFuture.completedFuture(saved.get());
        }
        if (pending.size() >= MAX_PENDING) {
            return CompletableFuture.completedFuture(AiSummaryResponse.unavailable(AiFallbackReason.GENERATING));
        }
        return start(policyId, source, executor);
    }

    /** 설명이 없거나 다시 만들 때가 된 정책인지. */
    boolean needsSummary(Long policyId) {
        return saved(policyId, sourceReader.read(policyId)).isEmpty();
    }

    /** 부른 스레드에서 끝까지 만든다. 그동안 화면에서 같은 정책을 열면 이 결과를 함께 기다린다. */
    void create(Long policyId) {
        start(policyId, sourceReader.read(policyId), Runnable::run);
    }

    /** 만들기 시작한다. 그사이 다른 요청이 먼저 시작했으면 그 결과를 함께 기다린다. */
    private CompletableFuture<AiSummaryResponse> start(Long policyId, PolicySource source, Executor runner) {
        CompletableFuture<AiSummaryResponse> mine = new CompletableFuture<>();
        CompletableFuture<AiSummaryResponse> running = pending.putIfAbsent(policyId, mine);
        if (running != null) {
            return running;
        }
        runner.execute(() -> {
            AiSummaryResponse answer = AiSummaryResponse.unavailable(AiFallbackReason.GENERATING);
            try {
                answer = generate(policyId, source).orElse(answer);
            } catch (RuntimeException e) {
                log.error("AI summary for policy {} failed", policyId, e);
            } finally {
                pending.remove(policyId);
                mine.complete(answer);
            }
        });
        return mine;
    }

    private Optional<AiSummaryResponse> generate(Long policyId, PolicySource source) {
        LocalDateTime now = LocalDateTime.now(clock);
        String hash = hashOf(source);
        if (summaryRepository.claim(policyId, hash, now, now.minus(RETRY_AFTER))) {
            generator.generate(policyId, source, hash);
        }
        return saved(policyId, source);
    }

    /** 저장된 상태로 할 수 있는 답. 새로 만들어야 하면 빈 값. */
    private Optional<AiSummaryResponse> saved(Long policyId, PolicySource source) {
        if (source.tooShort()) {
            return Optional.of(AiSummaryResponse.unavailable(AiFallbackReason.SOURCE_TOO_SHORT));
        }
        PolicyAiSummary summary = summaryRepository.findById(policyId)
                .filter(found -> found.getSourceHash().equals(hashOf(source)))
                .orElse(null);
        SummaryStatus status = summary == null ? null : summary.getStatus();
        if (status == SummaryStatus.READY) {
            return Optional.of(AiSummaryResponse.of(jsonMapper.readValue(summary.getContentJson(), SummaryContent.class),
                    KoreanTime.toOffset(summary.getGeneratedAt())));
        }
        if (aiProperties.mock()) { // 저장하지 않는다. 진짜 AI를 켜면 바로 새로 만든다
            return Optional.of(AiSummaryResponse.mock(MockExplanations.summary(source),
                    KoreanTime.toOffset(LocalDateTime.now(clock))));
        }
        if (status == SummaryStatus.VALIDATION_FAILED) {
            return Optional.of(AiSummaryResponse.unavailable(AiFallbackReason.VALIDATION_FAILED));
        }
        if (!aiClient.available()) {
            return Optional.of(AiSummaryResponse.unavailable(AiFallbackReason.LLM_UNAVAILABLE));
        }
        if (summary == null || summary.getUpdatedAt().isBefore(LocalDateTime.now(clock).minus(RETRY_AFTER))) {
            return Optional.empty();
        }
        return Optional.of(AiSummaryResponse.unavailable(status == SummaryStatus.GENERATING
                ? AiFallbackReason.GENERATING : AiFallbackReason.LLM_UNAVAILABLE));
    }

    static String hashOf(PolicySource source) {
        return SourceHash.of(PROMPT_VERSION + "\u0000" + source.fingerprint());
    }
}
