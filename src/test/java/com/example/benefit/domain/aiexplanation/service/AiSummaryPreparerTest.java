package com.example.benefit.domain.aiexplanation.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.example.benefit.common.ai.AiDailyQuota;
import com.example.benefit.common.ai.AiPrompt;
import com.example.benefit.common.ai.AiProperties;
import com.example.benefit.common.ai.AiProvider;
import com.example.benefit.common.ai.AiUnavailableException;
import com.example.benefit.domain.aiexplanation.dto.SummaryContent;
import com.example.benefit.domain.aiexplanation.repository.PolicyAiSummaryRepository;
import com.example.benefit.support.ApiTestSupport;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;

class AiSummaryPreparerTest extends ApiTestSupport {

    private static final String TARGET = "만 19~34세 무주택 청년으로, 부모와 따로 살면서 월세를 내는 사람을 지원합니다. 소득 기준이 있습니다.";

    @Autowired
    AiSummaryService summaryService;

    @Autowired
    PolicyAiSummaryRepository summaryRepository;

    @Autowired
    Clock clock;

    @BeforeEach
    void setUp() {
        given(aiClient.available()).willReturn(true);
        given(aiClient.generate(any(AiPrompt.class), eq(SummaryContent.class))).willThrow(new AiUnavailableException("시험"));
    }

    @Test
    void 만들지_못했던_것을_먼저_다시_만들고_마감이_가까운_순으로_하루_몫만_만든다() {
        policy("마감이 먼 정책", NOW.minusDays(1), NOW.plusDays(30));
        policy("마감이 가까운 정책", null, NOW.plusDays(1));
        policy("아직 받지 않는 정책", NOW.plusDays(1), NOW.plusDays(2));
        policy("끝난 정책", null, NOW.minusDays(1));
        policy("마감일이 없는 정책", null, null);
        unfinished(policy("지난번에 못 만든 정책", null, null), NOW.minusMinutes(11));
        unfinished(policy("방금 못 만든 정책", null, null), NOW.minusMinutes(9));

        AiSummaryPreparer preparer = preparer(3);
        preparer.prepare();
        assertThat(preparedPolicies()).containsExactly("지난번에 못 만든 정책", "마감이 가까운 정책", "마감이 먼 정책");

        // 같은 날 다시 돌아도 하루 몫을 넘기지 않는다
        policy("새로 들어온 정책", null, NOW.plusDays(1));
        preparer.prepare();
        assertThat(preparedPolicies()).hasSize(3);
    }

    @Test
    void 하루_몫을_0으로_두거나_AI를_끄면_미리_만들지_않는다() {
        policy("마감이 가까운 정책", null, NOW.plusDays(1));

        preparer(0).prepare();
        given(aiClient.available()).willReturn(false);
        preparer(3).prepare();

        verify(aiClient, never()).generate(any(), any());
    }

    private AiSummaryPreparer preparer(int dailyLimit) {
        AiProperties properties = new AiProperties(true, AiProvider.CLAUDE, "claude", Duration.ofSeconds(1), 100, dailyLimit, 1, 1);
        return new AiSummaryPreparer(summaryService, summaryRepository, aiClient, new AiDailyQuota(clock), properties, clock);
    }

    private long policy(String name, LocalDateTime applyStart, LocalDateTime applyEnd) {
        long policyId = insertPolicy(name, null, applyStart, applyEnd);
        jdbcClient.sql("UPDATE policies SET target_text = :target WHERE id = :id")
                .param("target", TARGET).param("id", policyId).update();
        return policyId;
    }

    private void unfinished(long policyId, LocalDateTime updatedAt) {
        jdbcClient.sql("""
                        INSERT INTO policy_ai_summaries (policy_id, source_hash, status, updated_at)
                        VALUES (:policyId, :hash, 'LLM_UNAVAILABLE', :updatedAt)
                        """)
                .param("policyId", policyId)
                .param("hash", AiSummaryService.hashOf(sourceOf(policyId)))
                .param("updatedAt", updatedAt)
                .update();
    }

    @Autowired
    PolicySourceReader sourceReader;

    private PolicySource sourceOf(long policyId) {
        return sourceReader.read(policyId);
    }

    /** AI에 보낸 정책 이름들(보낸 순서대로). */
    private List<String> preparedPolicies() {
        ArgumentCaptor<AiPrompt> prompts = ArgumentCaptor.forClass(AiPrompt.class);
        verify(aiClient, atLeast(1)).generate(prompts.capture(), eq(SummaryContent.class));
        return prompts.getAllValues().stream().map(prompt -> prompt.user().split("\"")[1]).toList();
    }
}
