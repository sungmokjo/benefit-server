package com.example.benefit.domain.documentreview.service;

import com.example.benefit.domain.consent.entity.ConsentType;
import com.example.benefit.domain.consent.service.ConsentService;
import com.example.benefit.domain.documentreview.entity.DocumentReview;
import com.example.benefit.domain.documentreview.entity.DocumentReviewFinding;
import com.example.benefit.domain.documentreview.repository.DocumentReviewRepository;
import com.example.benefit.domain.documentreview.service.DocumentTypeClassifier.Candidate;
import com.example.benefit.domain.documentreview.service.DocumentTypeClassifier.Classification;
import com.example.benefit.domain.documentreview.service.IdentifierMasker.Masked;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.domain.profile.service.MemberProfileReader;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * 업로드한 서류 검토. 외부 호출(OCR·AI) 동안 DB 트랜잭션을 잡지 않도록 트랜잭션 없이 돌고, 저장만 짧게 한다.
 * 원본 바이트는 이 메서드가 끝나면 버려진다(검토 직후 삭제).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocumentReviewProcessor {

    static final double MIN_OCR_CONFIDENCE = 0.6;
    /** 가린 텍스트는 검사에 필요한 만큼만 둔다. */
    static final int MAX_STORED_TEXT = 20_000;
    static final BigDecimal HINT_CONFIDENCE = new BigDecimal("1.000");

    private final DocumentReviewRepository reviewRepository;
    private final DocumentTextReader textReader;
    private final DocumentTypeClassifier classifier;
    private final DocumentReviewChecker checker;
    private final ConsentService consentService;
    private final MemberProfileReader memberProfileReader;
    private final JdbcClient jdbcClient;
    private final Clock clock;

    public void process(Long reviewId, byte[] content, DocumentFileType fileType) {
        Optional<DocumentReview> found = reviewRepository.findById(reviewId);
        if (found.isEmpty()) {
            return; // 처리 전에 삭제됨
        }
        DocumentReview review = found.get();

        OcrResult ocr;
        try {
            ocr = textReader.read(content, fileType);
        } catch (OcrUnavailableException e) {
            log.warn("Document review {} could not be read: {}", reviewId, e.getMessage());
            saveIfPresent(review, () -> review.requireRetake(now()));
            return;
        }
        if (ocr.text() == null || ocr.text().isBlank() || ocr.confidence() < MIN_OCR_CONFIDENCE) {
            saveIfPresent(review, () -> review.requireRetake(now()));
            return;
        }

        Masked masked = IdentifierMasker.mask(ocr.text());
        List<Candidate> candidates = candidates();
        Optional<Classification> classification = review.getDocumentIdHint() != null
                ? Optional.of(new Classification(review.getDocumentIdHint(), HINT_CONFIDENCE))
                : classifier.classify(masked.text(), candidates);
        if (classification.isEmpty()) {
            saveIfPresent(review, () -> review.requireTypeSelection(now()));
            return;
        }
        Long documentId = classification.get().documentId();
        if (isHealthRelated(documentId) && !consentService.hasAgreed(review.getMemberId(), ConsentType.SENSITIVE)) {
            // 민감정보 동의 없이 건강 정보 서류가 올라왔다 — 검토하지 않고 바로 파기한다.
            log.info("Document review {} purged: health-related document without sensitive consent", reviewId);
            reviewRepository.deleteOwned(reviewId, review.getMemberId());
            return;
        }

        String documentName = candidates.stream()
                .filter(candidate -> candidate.documentId().equals(documentId))
                .map(Candidate::name)
                .findFirst()
                .orElse(null);
        Integer householdSize = memberProfileReader.read(review.getMemberId()).map(MemberProfile::householdSize).orElse(null);
        String storedText = masked.text().length() > MAX_STORED_TEXT ? masked.text().substring(0, MAX_STORED_TEXT) : masked.text();
        LocalDateTime now = now();
        List<DocumentReviewFinding> findings = checker.check(new DocumentReviewChecker.Subject(reviewId, review.getMemberId(),
                review.getPolicyId(), documentId, documentName, masked.text(), masked.identifierCount(), householdSize, now));
        saveIfPresent(review, () -> review.complete(documentId, classification.get().confidence(), storedText, findings, now));
    }

    /** 처리하는 동안 회원이 삭제했으면 다시 만들지 않는다. */
    private void saveIfPresent(DocumentReview review, Runnable change) {
        if (!reviewRepository.existsById(review.getId())) {
            return;
        }
        change.run();
        reviewRepository.save(review);
    }

    private List<Candidate> candidates() {
        return jdbcClient.sql("SELECT id AS document_id, name FROM document_masters ORDER BY id")
                .query(Candidate.class)
                .list();
    }

    private boolean isHealthRelated(Long documentId) {
        return jdbcClient.sql("SELECT health_related FROM document_masters WHERE id = :id")
                .param("id", documentId)
                .query(Boolean.class)
                .optional()
                .orElse(false);
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }
}
