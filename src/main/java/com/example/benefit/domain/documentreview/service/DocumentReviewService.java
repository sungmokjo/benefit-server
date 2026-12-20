package com.example.benefit.domain.documentreview.service;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.error.FieldErrorReason;
import com.example.benefit.common.time.KoreanTime;
import com.example.benefit.domain.consent.entity.ConsentType;
import com.example.benefit.domain.consent.service.ConsentService;
import com.example.benefit.domain.documentreview.dto.DocumentReviewResponse.DocumentType;
import com.example.benefit.domain.documentreview.dto.DocumentReviewResponse.Finding;
import com.example.benefit.domain.documentreview.dto.DocumentReviewListResponse;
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
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * AI 서류 사전 검토(DOC-02, API-045~047, 내 검토 목록). 제출 대행이나 '서류 적합' 판정은 하지 않는다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DocumentReviewService {

    static final long MAX_FILE_BYTES = 10L * 1024 * 1024;
    static final int DEFAULT_RETENTION_DAYS = 30;
    static final int MAX_RETENTION_DAYS = 365;
    static final int MAX_FILE_NAME_LENGTH = 100;

    private final DocumentReviewRepository reviewRepository;
    private final PolicyRepository policyRepository;
    private final ConsentService consentService;
    private final ApplicationEventPublisher eventPublisher;
    private final JdbcClient jdbcClient;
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
                DocumentReview.submit(memberId, policyId, documentIdHint, displayFileName(file.getOriginalFilename()),
                        retention, LocalDateTime.now(clock)));
        eventPublisher.publishEvent(new DocumentReviewSubmittedEvent(review.getId(), content, fileType));
        return new DocumentReviewSubmitResponse(review.getId(), review.getStatus());
    }

    /** API-046 결과 조회. 없거나 보관 기간이 지났으면 404. */
    public DocumentReviewResponse get(Long memberId, Long reviewId) {
        DocumentReview review = reviewRepository.findByIdAndMemberId(reviewId, memberId)
                .filter(found -> !found.isExpired(LocalDateTime.now(clock)))
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        return toResponse(review);
    }

    /** 내 검토 목록(서류 사전 검토 화면). 보관 기간이 남은 것만, 최근에 올린 순. policyId를 주면 그 정책 것만. */
    public DocumentReviewListResponse list(Long memberId, Long policyId) {
        LocalDateTime now = LocalDateTime.now(clock);
        List<DocumentReview> reviews = policyId == null
                ? reviewRepository.findByMemberIdAndExpiresAtAfterOrderByCreatedAtDescIdDesc(memberId, now)
                : reviewRepository.findByMemberIdAndPolicyIdAndExpiresAtAfterOrderByCreatedAtDescIdDesc(memberId, policyId, now);
        return new DocumentReviewListResponse(reviews.stream().map(this::toResponse).toList());
    }

    /** API-047 즉시 삭제. */
    @Transactional
    public void delete(Long memberId, Long reviewId) {
        if (reviewRepository.deleteOwned(reviewId, memberId) == 0) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
    }

    private DocumentReviewResponse toResponse(DocumentReview review) {
        DocumentType documentType = review.getDocumentId() == null ? null
                : new DocumentType(review.getDocumentId(), documentName(review.getDocumentId()), review.getDocumentConfidence());
        return new DocumentReviewResponse(review.getId(), review.getPolicyId(), review.getFileName(), review.getStatus(),
                documentType, review.getReviewResult(),
                review.getFindings().stream().map(f -> new Finding(f.checkType(), f.reviewResult(), f.message())).toList(),
                review.isMasked(), KoreanTime.toOffset(review.getCreatedAt()), KoreanTime.toOffset(review.getExpiresAt()));
    }

    /**
     * 목록에 보여줄 파일 이름. 브라우저가 붙인 경로를 떼고, 제어 문자를 지우고, 이름에 들어간 주민등록번호 등을 가린다.
     * 비어 있으면 null.
     */
    static String displayFileName(String originalFilename) {
        if (originalFilename == null) {
            return null;
        }
        String name = originalFilename.substring(Math.max(originalFilename.lastIndexOf('/'), originalFilename.lastIndexOf('\\')) + 1)
                .replaceAll("\\p{Cntrl}", "")
                .strip();
        if (name.isEmpty()) {
            return null;
        }
        name = IdentifierMasker.mask(name).text();
        return name.length() > MAX_FILE_NAME_LENGTH ? name.substring(0, MAX_FILE_NAME_LENGTH) : name;
    }

    private Optional<Boolean> healthRelated(Long documentId) {
        return jdbcClient.sql("SELECT health_related FROM document_masters WHERE id = :id")
                .param("id", documentId)
                .query(Boolean.class)
                .optional();
    }

    private String documentName(Long documentId) {
        return jdbcClient.sql("SELECT name FROM document_masters WHERE id = :id")
                .param("id", documentId)
                .query(String.class)
                .optional()
                .orElse(null);
    }

    private static byte[] bytesOf(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
