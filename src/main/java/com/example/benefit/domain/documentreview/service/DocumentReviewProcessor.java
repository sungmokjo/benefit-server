package com.example.benefit.domain.documentreview.service;

import com.example.benefit.domain.consent.entity.ConsentType;
import com.example.benefit.domain.consent.service.ConsentService;
import com.example.benefit.domain.document.entity.DocumentMaster;
import com.example.benefit.domain.document.parser.DocumentNames;
import com.example.benefit.domain.document.repository.DocumentMasterRepository;
import com.example.benefit.domain.document.repository.PolicyDocumentRepository;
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
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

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
    private final DocumentMasterRepository documentMasterRepository;
    private final PolicyDocumentRepository policyDocumentRepository;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    public void process(Long reviewId, byte[] content, DocumentFileType fileType) {
        try {
            review(reviewId, content, fileType);
        } catch (RuntimeException e) {
            // 그대로 두면 화면이 '검토 중'에 멈춘다. 원본이 남아 있지 않아 다시 올려 달라고 안내한다.
            log.error("Document review {} failed", reviewId, e);
            saveIfPresent(reviewId, null, current -> current.requireRetake(now()));
        }
    }

    private void review(Long reviewId, byte[] content, DocumentFileType fileType) {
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
            saveIfPresent(reviewId, null, current -> current.requireRetake(now()));
            return;
        }
        if (ocr.text() == null || ocr.text().isBlank() || ocr.confidence() < MIN_OCR_CONFIDENCE) {
            saveIfPresent(reviewId, null, current -> current.requireRetake(now()));
            return;
        }

        Masked masked = IdentifierMasker.mask(ocr.text());
        List<Candidate> candidates = candidates();
        Optional<Classification> classification = review.getDocumentIdHint() != null
                ? Optional.of(new Classification(review.getDocumentIdHint(), HINT_CONFIDENCE))
                : DocumentTypeClassifier.byTitle(ocr.title(), masked.text(), candidates);
        Long othersId = documentMasterRepository.findByName(DocumentNames.OTHER).map(DocumentMaster::getId).orElse(null);
        String listedName = classification.isEmpty() || classification.get().documentId().equals(othersId)
                ? listedName(review, othersId, ocr.title(), masked.text()) : null;
        if (classification.isEmpty() && listedName == null) {
            classification = classifier.classify(review.getMemberId(), ocr.title(), masked.text(), candidates);
        } else if (classification.isEmpty() && ListedDocuments.aboutHealth(listedName)) {
            // '그 밖의 서류'로 남겨 민감정보 동의를 철회하면 함께 지워지게 한다. 건강 서류가 아니면 종류 없이 이름만 알려 준다
            classification = Optional.of(new Classification(othersId, DocumentTypeClassifier.TITLE_CONFIDENCE));
        }
        if (classification.isEmpty() && listedName == null && policyDocumentRepository.existsByPolicyId(review.getPolicyId())) {
            saveIfPresent(reviewId, null, current -> current.requireTypeSelection(now()));
            return;
        }
        // 화면은 정책의 서류 목록에서 종류를 고르게 한다. 목록이 없는 정책이면 고를 것이 없으니 종류를 모르는 채로 검토를 끝낸다.
        Long documentId = classification.map(Classification::documentId).orElse(null);
        BigDecimal confidence = classification.map(Classification::confidence).orElse(null);
        String documentName = candidates.stream()
                .filter(candidate -> candidate.documentId().equals(documentId))
                .map(Candidate::name)
                .findFirst()
                .orElse(null);
        Integer householdSize = memberProfileReader.read(review.getMemberId()).map(MemberProfile::householdSize).orElse(null);
        String storedText = documentId == null ? null : storedTextOf(masked);
        LocalDateTime now = now();
        List<DocumentReviewFinding> findings = checker.check(new DocumentReviewChecker.Subject(reviewId, review.getMemberId(),
                review.getPolicyId(), documentId, documentName, listedName, masked.text(), masked.identifierCount(), householdSize, now));
        saveIfPresent(reviewId, documentId,
                current -> current.complete(documentId, confidence, storedText, findings, now));
    }

    /** 이 정책의 '그 밖의 서류'에 적힌 서류면 그 이름. 건강에 관한 서류는 민감정보 동의가 있을 때만 찾는다. 없으면 null. */
    private String listedName(DocumentReview review, Long othersId, String title, String text) {
        List<String> heads = DocumentTypeClassifier.heads(title, text);
        return policyDocumentRepository.findByPolicyIdOrderBySortOrderAsc(review.getPolicyId()).stream()
                .filter(document -> document.getDocumentId().equals(othersId))
                .findFirst()
                .flatMap(document -> ListedDocuments.find(heads, document.getSourceText()))
                .filter(name -> !ListedDocuments.aboutHealth(name)
                        || consentService.hasAgreed(review.getMemberId(), ConsentType.SENSITIVE))
                .orElse(null);
    }

    private static String storedTextOf(Masked masked) {
        return masked.text().length() > MAX_STORED_TEXT ? masked.text().substring(0, MAX_STORED_TEXT) : masked.text();
    }

    /**
     * 결과를 남긴다. 처리는 트랜잭션 밖에서 오래 걸리므로, 저장할 때 짧은 트랜잭션에서 검토를 다시 읽어 고친다.
     * 처리하는 동안 회원이 삭제했으면 다시 만들지 않고, 필요한 동의가 없으면(처리하는 동안 철회 포함) 결과를 남기지 않고 파기한다.
     *
     * @param documentId 알아낸 서류 종류. 모르면 null
     */
    private void saveIfPresent(Long reviewId, Long documentId, Consumer<DocumentReview> change) {
        transactionTemplate.executeWithoutResult(status -> reviewRepository.findForUpdateById(reviewId).ifPresent(review -> {
            if (hasConsent(review.getMemberId(), documentId)) {
                change.accept(review);
            } else {
                log.info("Document review {} purged: the member has not agreed to the processing", reviewId);
                reviewRepository.delete(review);
            }
        }));
    }

    /** 서류 업로드 동의. 건강 정보 서류면 민감정보 동의도 있어야 한다. */
    private boolean hasConsent(Long memberId, Long documentId) {
        return consentService.hasAgreed(memberId, ConsentType.DOCUMENT_UPLOAD)
                && (documentId == null || !isHealthRelated(documentId) || consentService.hasAgreed(memberId, ConsentType.SENSITIVE));
    }

    /** 알아볼 수 있는 서류. '그 밖의 서류'는 정해진 서류가 아니라서 회원이 직접 고를 때만 쓴다. */
    private List<Candidate> candidates() {
        return documentMasterRepository.findAllByOrderByIdAsc().stream()
                .filter(master -> !DocumentNames.OTHER.equals(master.getName()))
                .map(master -> new Candidate(master.getId(), master.getName()))
                .toList();
    }

    private boolean isHealthRelated(Long documentId) {
        return documentMasterRepository.findById(documentId).map(DocumentMaster::isHealthRelated).orElse(false);
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }
}
