package com.example.benefit.domain.documentreview.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.example.benefit.common.ai.AiDailyQuota;
import com.example.benefit.common.ai.AiPrompt;
import com.example.benefit.common.ai.AiProperties;
import com.example.benefit.common.ai.StructuredAiClient;
import com.example.benefit.domain.documentreview.service.DocumentTypeClassifier.Candidate;
import com.example.benefit.domain.documentreview.service.DocumentTypeClassifier.TypeAnswer;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class DocumentTypeClassifierTest {

    private static final List<Candidate> CANDIDATES = List.of(new Candidate(1L, "재학증명서"), new Candidate(2L, "소득금액증명"));

    private final StructuredAiClient aiClient = mock(StructuredAiClient.class);
    private final DocumentTypeClassifier classifier = new DocumentTypeClassifier(aiClient, new AiDailyQuota(Clock.systemUTC()),
            new AiProperties(true, "claude", Duration.ofSeconds(1), 1, 1, 1));

    @Test
    void 제목으로_알_수_없을_때만_AI에_묻고_회원마다_하루_한도까지만_묻는다() {
        given(aiClient.available()).willReturn(true);
        given(aiClient.generate(any(AiPrompt.class), eq(TypeAnswer.class))).willReturn(new TypeAnswer(2L, 0.9));

        assertThat(classifier.classify(1L, "재 학 증 명 서", CANDIDATES)).get()
                .extracting(DocumentTypeClassifier.Classification::documentId).isEqualTo(1L);
        assertThat(classifier.classify(1L, "소득을 증명하는 서류", CANDIDATES)).get()
                .extracting(DocumentTypeClassifier.Classification::documentId).isEqualTo(2L);
        assertThat(classifier.classify(1L, "소득을 증명하는 서류", CANDIDATES)).isEmpty();
        assertThat(classifier.classify(2L, "소득을 증명하는 서류", CANDIDATES)).isPresent();
        verify(aiClient, times(2)).generate(any(AiPrompt.class), eq(TypeAnswer.class));
    }
}
