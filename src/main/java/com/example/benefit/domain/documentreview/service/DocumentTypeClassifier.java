package com.example.benefit.domain.documentreview.service;

import com.example.benefit.common.ai.AiDailyQuota;
import com.example.benefit.common.ai.AiEffort;
import com.example.benefit.common.ai.AiPrompt;
import com.example.benefit.common.ai.AiProperties;
import com.example.benefit.common.ai.AiUnavailableException;
import com.example.benefit.common.ai.StructuredAiClient;
import com.example.benefit.domain.consent.entity.ConsentType;
import com.example.benefit.domain.consent.service.ConsentService;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 서류 유형 분류(DOC-02 처리 로직 3). 서류 제목으로 먼저 찾고, 못 찾으면 AI에 맡긴다.
 * AI에는 서류의 글을 보내지 않고 정해 둔 낱말 중 서류에 나온 것만 보내며({@link DocumentWords}), 회원마다 하루에 부르는 횟수를 제한한다.
 * 민감정보 동의가 없는 회원의 서류에 건강에 관한 낱말이 있으면 AI에 묻지 않고 회원이 종류를 고르게 한다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class DocumentTypeClassifier {

    /** 제목을 찾는 앞부분. */
    static final int HEAD_LENGTH = 300;
    /** AI에 보낼 낱말을 찾는 앞부분. */
    static final int WORDS_LENGTH = 1_000;
    static final BigDecimal TITLE_CONFIDENCE = new BigDecimal("0.900");
    static final BigDecimal SIMILAR_TITLE_CONFIDENCE = new BigDecimal("0.800");
    static final double MIN_AI_CONFIDENCE = 0.7;

    private static final String SYSTEM_PROMPT = """
            당신은 한국 공공서비스 신청 서류의 유형을 분류합니다.
            개인정보를 보내지 않으려고, 서류의 글 대신 서류에서 찾은 낱말만 나온 순서대로 드립니다.
            이 낱말들로 보아 후보 목록 중 어떤 서류인지 고르세요.
            후보 중에 맞는 것이 없거나 확신할 수 없으면 documentId를 null로, confidence를 0으로 두세요.
            """;

    private final StructuredAiClient aiClient;
    private final ConsentService consentService;
    private final AiDailyQuota quota;
    private final AiProperties aiProperties;

    /**
     * @param title 제목이 잘 읽히게 따로 읽은 글({@link OcrResult#title()}). 없으면 빈 글
     * @param text  서류의 글
     */
    Optional<Classification> classify(Long memberId, String title, String text, List<Candidate> candidates) {
        Optional<Classification> byTitle = byTitle(title, text, candidates);
        if (byTitle.isPresent() || !aiClient.available()) {
            return byTitle;
        }
        List<String> words = DocumentWords.in(head(title, HEAD_LENGTH) + "\n" + head(text, WORDS_LENGTH));
        if (words.isEmpty() || DocumentWords.aboutHealth(words) && !consentService.hasAgreed(memberId, ConsentType.SENSITIVE)) {
            return Optional.empty();
        }
        if (!quota.tryUse("document:" + memberId, aiProperties.dailyDocumentLimitPerMember())) {
            return Optional.empty();
        }
        return byAi(words, candidates);
    }

    /** 제목만으로 찾는다. AI에 묻지 않는다. */
    static Optional<Classification> byTitle(String title, String text, List<Candidate> candidates) {
        List<String> heads = heads(title, text);
        return DocumentTitles.exact(heads, candidates)
                .map(candidate -> new Classification(candidate.documentId(), TITLE_CONFIDENCE))
                .or(() -> DocumentTitles.similar(heads, candidates)
                        .map(candidate -> new Classification(candidate.documentId(), SIMILAR_TITLE_CONFIDENCE)));
    }

    /** 제목이 있을 만한 앞부분 글 */
    static List<String> heads(String title, String text) {
        return List.of(head(title, HEAD_LENGTH), head(text, HEAD_LENGTH));
    }

    private static String head(String text, int length) {
        return text.length() > length ? text.substring(0, length) : text;
    }

    private Optional<Classification> byAi(List<String> words, List<Candidate> candidates) {
        String candidateList = candidates.stream()
                .map(candidate -> candidate.documentId() + ": " + candidate.name())
                .collect(Collectors.joining("\n"));
        String user = "<candidates>\n" + candidateList + "\n</candidates>\n<words>\n" + String.join(", ", words) + "\n</words>";
        try {
            TypeAnswer answer = aiClient.generate(new AiPrompt(SYSTEM_PROMPT, user, AiEffort.LOW, 2_000L), TypeAnswer.class);
            if (answer == null || answer.documentId() == null || answer.confidence() < MIN_AI_CONFIDENCE
                    || candidates.stream().noneMatch(candidate -> candidate.documentId().equals(answer.documentId()))) {
                return Optional.empty();
            }
            BigDecimal confidence = BigDecimal.valueOf(Math.min(answer.confidence(), 1.0)).setScale(3, RoundingMode.HALF_UP);
            return Optional.of(new Classification(answer.documentId(), confidence));
        } catch (AiUnavailableException e) {
            log.warn("Document type classification by AI failed: {}", e.getMessage());
            return Optional.empty();
        }
    }

    record Candidate(Long documentId, String name) {
    }

    record Classification(Long documentId, BigDecimal confidence) {
    }

    record TypeAnswer(
            @JsonPropertyDescription("후보 목록의 서류 ID. 맞는 것이 없으면 null") Long documentId,
            @JsonPropertyDescription("0~1 사이 분류 신뢰도") double confidence
    ) {
    }
}
