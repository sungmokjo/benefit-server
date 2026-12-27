package com.example.benefit.domain.aiexplanation.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.example.benefit.common.ai.AiFallbackReason;
import com.example.benefit.common.ai.AiProperties;
import com.example.benefit.common.ai.AiProvider;
import com.example.benefit.common.ai.StructuredAiClient;
import com.example.benefit.domain.aiexplanation.dto.AiSummaryResponse;
import com.example.benefit.domain.aiexplanation.entity.PolicyAiSummary;
import com.example.benefit.domain.aiexplanation.entity.SummaryStatus;
import com.example.benefit.domain.aiexplanation.repository.PolicyAiSummaryRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** 여러 사람이 한꺼번에 열 때. 결과를 저장하고 읽는 부분은 AiExplanationApiTest가 DB로 확인한다. */
class AiSummaryServiceTest {

    private static final PolicySource SOURCE = new PolicySource("청년 월세 지원", Map.of("target", "청년"), false);

    private final PolicySourceReader sourceReader = mock(PolicySourceReader.class);
    private final PolicyAiSummaryRepository repository = mock(PolicyAiSummaryRepository.class);
    private final AiSummaryGenerator generator = mock(AiSummaryGenerator.class);
    private final StructuredAiClient aiClient = mock(StructuredAiClient.class);
    /** 아직 실행하지 않고 쌓아 둔 작업들. */
    private final List<Runnable> waiting = new ArrayList<>();

    @BeforeEach
    void setUp() {
        given(sourceReader.read(anyLong())).willReturn(SOURCE);
        given(aiClient.available()).willReturn(true);
        given(repository.findById(anyLong())).willReturn(Optional.empty());
        given(repository.claim(anyLong(), anyString(), any(), any())).willReturn(true);
    }

    @Test
    void 같은_정책을_여럿이_열면_한_번만_만들어_함께_본다() throws Exception {
        CountDownLatch finish = new CountDownLatch(1);
        willAnswer(invocation -> {
            finish.await(10, TimeUnit.SECONDS);
            PolicyAiSummary ready = ready();
            given(repository.findById(1L)).willReturn(Optional.of(ready));
            return null;
        }).given(generator).generate(anyLong(), any(), anyString());
        try (ExecutorService threads = Executors.newFixedThreadPool(2)) {
            AiSummaryService service = service(threads);

            CompletableFuture<AiSummaryResponse> first = service.summary(1L);
            CompletableFuture<AiSummaryResponse> second = service.summary(1L);
            assertThat(first).isNotDone();
            assertThat(second).isSameAs(first);
            finish.countDown();

            assertThat(second.get(10, TimeUnit.SECONDS).summary3Lines()).containsExactly("하나", "둘", "셋");
        }
        verify(generator, times(1)).generate(anyLong(), any(), anyString());
    }

    @Test
    void 기다리는_설명이_스무_개면_더_받지_않고_차례가_비면_다시_받는다() {
        AiSummaryService service = service(waiting::add);
        for (long policyId = 1; policyId <= 20; policyId++) {
            assertThat(service.summary(policyId)).isNotDone();
        }

        assertThat(service.summary(21L)).isCompletedWithValueMatching(
                answer -> answer.fallbackReason() == AiFallbackReason.GENERATING);
        assertThat(waiting).hasSize(20);
        verify(repository, never()).claim(anyLong(), anyString(), any(), any());

        waiting.getFirst().run();
        assertThat(service.summary(21L)).isNotDone();
    }

    @Test
    void 만들다_오류가_나도_기다리던_사람에게_답하고_다음_사람이_다시_만들_수_있다() {
        willThrow(new IllegalStateException("예상하지 못한 오류")).given(generator).generate(anyLong(), any(), anyString());
        AiSummaryService service = service(Runnable::run);

        for (int i = 0; i < 2; i++) {
            assertThat(service.summary(1L)).isCompletedWithValueMatching(
                    answer -> !answer.available() && answer.fallbackReason() == AiFallbackReason.GENERATING);
        }
        verify(generator, times(2)).generate(anyLong(), any(), anyString());
    }

    @Test
    void 예시를_보여_줄_때도_진짜_AI가_만들어_둔_설명이_있으면_그것을_준다() {
        given(aiClient.available()).willReturn(false);
        AiSummaryService service = service(Runnable::run, AiProvider.MOCK);
        assertThat(service.summary(1L).join().label()).isEqualTo("예시 설명");

        PolicyAiSummary ready = ready();
        given(repository.findById(1L)).willReturn(Optional.of(ready));

        assertThat(service.summary(1L).join())
                .returns("AI 설명", AiSummaryResponse::label)
                .returns(List.of("하나", "둘", "셋"), AiSummaryResponse::summary3Lines);
        verify(repository, never()).claim(anyLong(), anyString(), any(), any());
    }

    private AiSummaryService service(Executor executor) {
        return service(executor, AiProvider.CLAUDE);
    }

    private AiSummaryService service(Executor executor, AiProvider provider) {
        AiProperties properties = new AiProperties(true, provider, "claude", Duration.ofSeconds(1), 100, 20, 20, 20);
        return new AiSummaryService(sourceReader, repository, generator, aiClient, properties, executor, JsonMapper.builder().build(),
                Clock.fixed(Instant.parse("2026-12-17T01:00:00Z"), ZoneId.of("Asia/Seoul")));
    }

    private static PolicyAiSummary ready() {
        PolicyAiSummary summary = mock(PolicyAiSummary.class);
        given(summary.getSourceHash()).willReturn(AiSummaryService.hashOf(SOURCE));
        given(summary.getStatus()).willReturn(SummaryStatus.READY);
        given(summary.getContentJson()).willReturn("{\"summary3Lines\": [\"하나\", \"둘\", \"셋\"], \"cautions\": [], \"citedSpans\": []}");
        given(summary.getGeneratedAt()).willReturn(LocalDateTime.of(2026, 12, 17, 10, 0));
        return summary;
    }
}
