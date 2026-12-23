package com.example.benefit.domain.documentreview.service;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.error.FieldErrorReason;
import com.example.benefit.common.time.KoreanTime;
import com.example.benefit.domain.consent.entity.ConsentType;
import com.example.benefit.domain.consent.service.ConsentService;
import com.example.benefit.domain.document.entity.DocumentMaster;
import com.example.benefit.domain.document.repository.DocumentMasterRepository;
import com.example.benefit.domain.documentreview.dto.DocumentReviewResponse.DocumentType;
import com.example.benefit.domain.documentreview.dto.DocumentReviewResponse.Finding;
import com.example.benefit.domain.documentreview.dto.DocumentReviewResponse;
import com.example.benefit.domain.documentreview.dto.DocumentReviewSubmitResponse;
import com.example.benefit.domain.documentreview.entity.DocumentReview;
import com.example.benefit.domain.documentreview.repository.DocumentReviewRepository;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * AI 서류 사전 검토(DOC-02, API-045~047). 제출 대행이나 '서류 적합' 판정은 하지 않는다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DocumentReviewService {

    static final long MAX_FILE_BYTES = 10L * 1024 * 1024;
    static final int DEFAULT_RETENTION_DAYS = 30;
    static final int MAX_RETENTION_DAYS = 365;

    private final DocumentReviewRepository reviewRepository;
    private final PolicyRepository policyRepository;
    private final ConsentService consentService;
    private final ApplicationEventPublisher eventPublisher;
    private final DocumentMasterRepository documentMasterRepository;
    private final Clock clock;

    /** API-045 업로드. 검토는 커밋 뒤 비동기로 진행한다. */
    @Transactional
    public DocumentReviewSubmitResponse submit(Long memberId, MultipartFile file, Long policyId, Long documentIdHint,
                                               Integer retentionDays) {
        policyRepository.verifyExists(policyId);
        int retention = retentionDays == null ? DEFAULT_RETENTION_DAYS : retentionDays;
        if (retention < 1 || retention > MAX_RETENTION_DAYS) {
            throw ApiException.invalidField("retentionDays", FieldErrorReason.RANGE, "보관 기간은 1~365일로 정해 주세요");
        }
        Optional<Boolean> hintHealthRelated = documentIdHint == null ? Optional.empty() : healthRelated(documentIdHint);
        if (documentIdHint != null && hintHealthRelated.isEmpty()) {
            throw ApiException.invalidField("documentIdHint", FieldErrorReason.FORMAT, "없는 서류 유형이에요");
        }
        if (!consentService.hasAgreed(memberId, ConsentType.DOCUMENT_UPLOAD)) {
            throw new ApiException(ErrorCode.UPLOAD_CONSENT_REQUIRED);
        }
        if (hintHealthRelated.orElse(false) && !consentService.hasAgreed(memberId, ConsentType.SENSITIVE)) {
            throw new ApiException(ErrorCode.SENSITIVE_CONSENT_REQUIRED);
        }
        if (file == null || file.isEmpty()) {
            throw ApiException.invalidField("file", FieldErrorReason.REQUIRED, "필수 입력값이에요");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new ApiException(ErrorCode.FILE_TOO_LARGE);
        }
        byte[] content = bytesOf(file);
        DocumentFileType fileType = DocumentFileType.detect(content)
                .orElseThrow(() -> new ApiException(ErrorCode.UNSUPPORTED_FILE_TYPE));

        DocumentReview review = reviewRepository.save(
                DocumentReview.submit(memberId, policyId, documentIdHint, retention, LocalDateTime.now(clock)));
        eventPublisher.publishEvent(new DocumentReviewSubmittedEvent(review.getId(), content, fileType));
        return new DocumentReviewSubmitResponse(review.getId(), review.getStatus());
    }

    /** API-046 결과 조회. 없거나 보관 기간이 지났으면 404. */
    public DocumentReviewResponse get(Long memberId, Long reviewId) {
        DocumentReview review = reviewRepository.findByIdAndMemberId(reviewId, memberId)
                .filter(found -> !found.isExpired(LocalDateTime.now(clock)))
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        DocumentType documentType = review.getDocumentId() == null ? null
                : new DocumentType(review.getDocumentId(), documentName(review.getDocumentId()), review.getDocumentConfidence());
        return new DocumentReviewResponse(review.getId(), review.getStatus(), documentType, review.getReviewResult(),
                review.getFindings().stream().map(f -> new Finding(f.checkType(), f.reviewResult(), f.message())).toList(),
                review.isMasked(), KoreanTime.toOffset(review.getExpiresAt()));
    }

    public List<DocumentReviewResponse> getAll(Long memberId){
        LocalDateTime now = LocalDateTime.now(clock);

        return reviewRepository.findByMemberIdOrderByCreatedAtDesc(memberId).stream()
                .filter(review -> !review.isExpired(now))
                .map(review -> {
                    DocumentType documentType = review.getDocumentId() == null ? null
                            : new DocumentType(
                                    review.getDocumentId(),
                                    documentName(review.getDocumentId()),
                                    review.getDocumentConfidence()
                    );
                    return new DocumentReviewResponse(
                            review.getId(),
                            review.getStatus(),
                            documentType,
                            review.getReviewResult(),
                            review.getFindings().stream()
                                    .map(f -> new Finding(
                                            f.checkType(),
                                            f.reviewResult(),
                                            f.message()
                                    ))
                                    .toList(),
                            review.isMasked(),
                            KoreanTime.toOffset(review.getExpiresAt())
                    );
                })
                .toList();
    }

    /** API-047 즉시 삭제. */
    @Transactional
    public void delete(Long memberId, Long reviewId) {
        if (reviewRepository.deleteOwned(reviewId, memberId) == 0) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
    }

    private Optional<Boolean> healthRelated(Long documentId) {
        return documentMasterRepository.findById(documentId).map(DocumentMaster::isHealthRelated);
    }

    private String documentName(Long documentId) {
        return documentMasterRepository.findById(documentId).map(DocumentMaster::getName).orElse(null);
    }

    private static byte[] bytesOf(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
