package com.example.benefit.domain.documentreview.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.example.benefit.common.ai.AiDailyQuota;
import com.example.benefit.common.ai.AiPrompt;
import com.example.benefit.common.ai.AiProperties;
import com.example.benefit.common.ai.AiProvider;
import com.example.benefit.common.ai.AiUnavailableException;
import com.example.benefit.common.ai.StructuredAiClient;
import com.example.benefit.domain.consent.entity.ConsentType;
import com.example.benefit.domain.consent.service.ConsentService;
import com.example.benefit.domain.documentreview.service.DocumentTypeClassifier.Candidate;
import com.example.benefit.domain.documentreview.service.DocumentTypeClassifier.Classification;
import com.example.benefit.domain.documentreview.service.DocumentTypeClassifier.TypeAnswer;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class DocumentTypeClassifierTest {

    private static final List<Candidate> CANDIDATES =
            List.of(new Candidate(1L, "재학증명서"), new Candidate(2L, "소득금액증명"), new Candidate(3L, "진단서"));

    private final StructuredAiClient aiClient = mock(StructuredAiClient.class);
    private final ConsentService consentService = mock(ConsentService.class);
    private final DocumentTypeClassifier classifier = new DocumentTypeClassifier(aiClient, consentService,
            new AiDailyQuota(Clock.systemUTC()), new AiProperties(true, AiProvider.CLAUDE, "claude", Duration.ofSeconds(1), 1, 1, 1, 1));

    @BeforeEach
    void setUp() {
        given(aiClient.available()).willReturn(true);
        answer(2L, 0.9);
    }

    @Test
    void 제목으로_알_수_없을_때만_AI에_묻고_회원마다_하루_한도까지만_묻는다() {
        assertThat(classify(1L, "재 학 증 명 서")).hasValue(1L);
        assertThat(classify(1L, "소득을 증명하는 서류")).hasValue(2L);
        assertThat(classify(1L, "소득을 증명하는 서류")).isEmpty();
        assertThat(classify(2L, "소득을 증명하는 서류")).hasValue(2L);
        verify(aiClient, times(2)).generate(any(AiPrompt.class), eq(TypeAnswer.class));
    }

    @Test
    void 따로_읽은_제목으로도_찾고_조금_잘못_읽은_제목은_신뢰도를_낮춘다() {
        assertThat(classifier.classify(1L, "소득금액증명", "읽기 어려운 글", CANDIDATES))
                .hasValue(new Classification(2L, DocumentTypeClassifier.TITLE_CONFIDENCE));
        assertThat(classifier.classify(1L, "", "소득금액증몀", CANDIDATES))
                .hasValue(new Classification(2L, DocumentTypeClassifier.SIMILAR_TITLE_CONFIDENCE));
        verify(aiClient, never()).generate(any(), any());
    }

    @Test
    void AI에는_정해_둔_낱말만_보내고_이름이나_번호는_보내지_않는다() {
        classify(1L, "소득 신고 확인\n성명 홍길동 900101-1******\n서울시 마포구 월드컵로 1\n급여 3,200,000원 국민은행 계좌 110-123-456789");

        ArgumentCaptor<AiPrompt> prompt = ArgumentCaptor.forClass(AiPrompt.class);
        verify(aiClient).generate(prompt.capture(), eq(TypeAnswer.class));
        assertThat(prompt.getValue().user()).endsWith("<words>\n소득, 급여, 은행, 계좌\n</words>")
                .doesNotContain("홍길동", "900101", "마포", "3,200,000", "110-123");
    }

    @Test
    void 정해_둔_낱말이_하나도_없으면_AI에_묻지_않는다() {
        assertThat(classify(1L, "홍길동 010-1234-5678")).isEmpty();
        verify(aiClient, never()).generate(any(), any());
    }

    @Test
    void 건강에_관한_낱말이_있으면_민감정보_동의가_있어야_AI에_묻는다() {
        answer(3L, 0.9);

        assertThat(classify(1L, "의료기관 소견\n병명 생략")).isEmpty();
        verify(aiClient, never()).generate(any(), any());

        given(consentService.hasAgreed(1L, ConsentType.SENSITIVE)).willReturn(true);
        assertThat(classify(1L, "의료기관 소견\n병명 생략")).hasValue(3L);
    }

    @Test
    void AI가_확신하지_못하거나_없는_종류를_답하거나_실패하면_모르는_것으로_본다() {
        answer(2L, 0.6);
        assertThat(classify(1L, "소득을 증명하는 서류")).isEmpty();
        answer(99L, 0.9);
        assertThat(classify(2L, "소득을 증명하는 서류")).isEmpty();
        answer(null, 0);
        assertThat(classify(3L, "소득을 증명하는 서류")).isEmpty();
        given(aiClient.generate(any(AiPrompt.class), eq(TypeAnswer.class))).willThrow(new AiUnavailableException("timeout"));
        assertThat(classify(4L, "소득을 증명하는 서류")).isEmpty();
    }

    private Optional<Long> classify(long memberId, String text) {
        return classifier.classify(memberId, "", text, CANDIDATES).map(Classification::documentId);
    }

    private void answer(Long documentId, double confidence) {
        given(aiClient.generate(any(AiPrompt.class), eq(TypeAnswer.class))).willReturn(new TypeAnswer(documentId, confidence));
    }
}
