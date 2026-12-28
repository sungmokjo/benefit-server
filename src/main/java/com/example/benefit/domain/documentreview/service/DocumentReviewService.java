package com.example.benefit.domain.documentreview.service;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.error.FieldErrorReason;
import com.example.benefit.common.time.KoreanTime;
import com.example.benefit.domain.consent.entity.ConsentType;
import com.example.benefit.domain.consent.service.ConsentService;
import com.example.benefit.domain.consent.service.ConsentedProfileReader;
import com.example.benefit.domain.document.entity.DocumentMaster;
import com.example.benefit.domain.document.entity.DocumentRequirement;
import com.example.benefit.domain.document.entity.PolicyDocument;
import com.example.benefit.domain.document.repository.DocumentMasterRepository;
import com.example.benefit.domain.document.repository.PolicyDocumentRepository;
import com.example.benefit.domain.document.service.DocumentNeedJudge;
import com.example.benefit.domain.documentreview.dto.DocumentReviewListResponse;
import com.example.benefit.domain.documentreview.dto.DocumentReviewListResponse.MissingDocument;
import com.example.benefit.domain.documentreview.dto.DocumentReviewResponse.DocumentType;
import com.example.benefit.domain.documentreview.dto.DocumentReviewResponse.Finding;
import com.example.benefit.domain.documentreview.dto.DocumentReviewResponse;
import com.example.benefit.domain.documentreview.dto.DocumentReviewSubmitResponse;
import com.example.benefit.domain.documentreview.entity.DocumentReview;
import com.example.benefit.domain.documentreview.entity.DocumentReviewFinding;
import com.example.benefit.domain.documentreview.entity.DocumentReviewResult;
import com.example.benefit.domain.documentreview.entity.ReviewCheck;
import com.example.benefit.domain.documentreview.entity.ReviewStatus;
import com.example.benefit.domain.documentreview.repository.DocumentReviewRepository;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import com.example.benefit.domain.profile.dto.MemberProfile;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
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
    /** 서류 사전 검토 화면처럼 정책마다 보관 중인 서류는 5개까지. */
    static final int MAX_FILES_PER_POLICY = 5;
    /**
     * 동시에 검토할 수 있는 서류 수(회원 한 명, 서버 전체). 검토를 기다리는 원본은 메모리에 있어 쌓이지 않게 한다.
     * 서버 전체 수는 잠그지 않고 센다. 여러 회원이 똑같은 때에 올리면 조금 넘을 수 있지만, 세고 저장하는 동안 DB 연결을
     * 하나씩 쓰므로 연결 수보다 많이 넘지는 않는다.
     */
    static final int MAX_IN_PROGRESS_PER_MEMBER = 5;
    static final int MAX_IN_PROGRESS = 20;
    static final String PROCESSING_NOTE = "검토 중이에요. 잠시 뒤 결과가 표시돼요.";
    static final String RETAKE_NOTE = "글자를 읽지 못했어요. 밝은 곳에서 서류 전체가 보이게 다시 찍어 올려 주세요.";
    /** 글자 인식 프로그램이 없는 서버. 다시 찍어도 읽을 수 없으므로 읽을 수 있는 방법을 알려 준다. */
    static final String PDF_ONLY_NOTE = "지금은 사진 속 글자를 읽을 수 없어요. 발급받은 PDF 파일로 올려 주세요.";
    static final String TYPE_SELECTION_NOTE = "어떤 서류인지 알아보지 못했어요. 서류 종류를 골라 다시 올려 주세요.";
    static final String TYPE_ONLY_NOTE = "서류 종류만 확인했어요. 내용이 맞는지는 공고를 보고 직접 확인해 주세요.";
    /** 발급처 칸이 '본인 보관'처럼 끝나면 발급처가 아니라서 '발급'을 붙이지 않는다. */
    private static final String SELF_KEPT_SUFFIX = "보관";

    private final DocumentReviewRepository reviewRepository;
    private final PolicyRepository policyRepository;
    private final ConsentService consentService;
    private final ApplicationEventPublisher eventPublisher;
    private final DocumentMasterRepository documentMasterRepository;
    private final PolicyDocumentRepository policyDocumentRepository;
    private final DocumentNeedJudge documentNeedJudge;
    private final ConsentedProfileReader profileReader;
    private final OcrEngine ocrEngine;
    private final Clock clock;

    /**
     * API-045 업로드. 검토는 커밋 뒤 비동기로 진행한다.
     * 동의 행을 잠가 같은 회원의 업로드를 하나씩 처리하고, 앞 업로드까지 센 수로 제한을 보려고 READ_COMMITTED로 읽는다.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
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
        if (!consentService.lockAgreed(memberId, ConsentType.DOCUMENT_UPLOAD)) {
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
        if (reviewRepository.countByMemberIdAndPolicyIdAndExpiresAtAfter(memberId, policyId, LocalDateTime.now(clock))
                >= MAX_FILES_PER_POLICY) {
            throw new ApiException(ErrorCode.REVIEW_FILE_LIMIT_EXCEEDED);
        }
        if (reviewRepository.countByMemberIdAndStatus(memberId, ReviewStatus.PROCESSING) >= MAX_IN_PROGRESS_PER_MEMBER
                || reviewRepository.countByStatus(ReviewStatus.PROCESSING) >= MAX_IN_PROGRESS) {
            throw new ApiException(ErrorCode.RATE_LIMITED);
        }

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

    /**
     * 내 검토 목록(서류 사전 검토 화면). 보관 기간이 남은 것만, 최근에 올린 순. policyId를 주면 그 정책 것만 주고,
     * 그 정책의 필수 서류 중 아직 올리지 않은 것을 '누락'으로 함께 준다.
     */
    public DocumentReviewListResponse list(Long memberId, Long policyId) {
        LocalDateTime now = LocalDateTime.now(clock);
        if (policyId == null) {
            return new DocumentReviewListResponse(null, null,
                    reviewRepository.findByMemberIdAndExpiresAtAfterOrderByCreatedAtDescIdDesc(memberId, now).stream()
                            .map(this::toResponse).toList(),
                    List.of());
        }
        Policy policy = policyRepository.getById(policyId);
        List<DocumentReview> reviews =
                reviewRepository.findByMemberIdAndPolicyIdAndExpiresAtAfterOrderByCreatedAtDescIdDesc(memberId, policyId, now);
        return new DocumentReviewListResponse(policy.getId(), policy.getName(), reviews.stream().map(this::toResponse).toList(),
                missingDocuments(memberId, policyId, reviews));
    }

    /**
     * 내게 필요한 서류(필수, 그리고 내게 해당하거나 해당하는지 모르는 조건부) 중
     * 올린 서류(판별한 유형, 아직 판별 전이면 고른 유형)에 없는 것.
     * 행정정보 공동이용으로 담당 공무원이 확인하는 서류는 올리지 않아도 돼서 뺀다(서류 체크리스트 준비율과 같은 기준).
     */
    private List<MissingDocument> missingDocuments(Long memberId, Long policyId, List<DocumentReview> reviews) {
        Set<Long> uploaded = reviews.stream()
                .map(review -> review.getDocumentId() != null ? review.getDocumentId() : review.getDocumentIdHint())
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        List<PolicyDocument> candidates = policyDocumentRepository.findByPolicyIdOrderBySortOrderAsc(policyId).stream()
                .filter(document -> document.getRequirement() != DocumentRequirement.OPTIONAL)
                .filter(document -> !document.isGovCheck())
                .filter(document -> !uploaded.contains(document.getDocumentId()))
                .toList();
        MemberProfile profile = candidates.stream().anyMatch(document -> document.getRequirement() == DocumentRequirement.CONDITIONAL)
                ? profileReader.read(memberId).orElse(null) : null;
        List<PolicyDocument> missing = candidates.stream()
                .filter(document -> documentNeedJudge.needs(document, profile))
                .toList();
        if (missing.isEmpty()) {
            return List.of();
        }
        Map<Long, DocumentMaster> masters = documentMasterRepository
                .findByIdIn(missing.stream().map(PolicyDocument::getDocumentId).toList()).stream()
                .collect(Collectors.toMap(DocumentMaster::getId, Function.identity()));
        Set<Long> seen = new HashSet<>();
        return missing.stream()
                .filter(document -> seen.add(document.getDocumentId()))
                .map(document -> {
                    DocumentMaster master = masters.get(document.getDocumentId());
                    return new MissingDocument(document.getDocumentId(), master == null ? null : master.getName(),
                            DocumentReviewResult.MISSING, missingNote(document, master));
                })
                .toList();
    }

    /**
     * "이 정책의 필수 서류예요 · 발급일로부터 3개월 이내 · 정부24 발급".
     * 조건부면 "조건에 따라 필요할 수 있어요 · 부모와 주민등록이 분리된 경우 · 대법원 전자가족관계등록시스템 발급".
     * 발급처 대신 '본인 보관'처럼 적힌 서류는 '발급'을 붙이지 않는다("이 정책의 필수 서류예요 · 본인 보관").
     */
    static String missingNote(PolicyDocument document, DocumentMaster master) {
        List<String> parts = new ArrayList<>();
        if (document.getRequirement() == DocumentRequirement.CONDITIONAL) {
            parts.add("조건에 따라 필요할 수 있어요");
            if (document.getConditionText() != null && !document.getConditionText().isBlank()) {
                parts.add(document.getConditionText().strip());
            }
        } else {
            parts.add("이 정책의 필수 서류예요");
        }
        if (document.getValidityText() != null && !document.getValidityText().isBlank()) {
            parts.add(document.getValidityText().strip());
        }
        if (master != null && master.getIssuer() != null && !master.getIssuer().isBlank()) {
            String issuer = master.getIssuer().strip();
            parts.add(issuer.endsWith(SELF_KEPT_SUFFIX) ? issuer : issuer + " 발급");
        }
        return String.join(" · ", parts);
    }

    /** API-047 즉시 삭제. */
    @Transactional
    public void delete(Long memberId, Long reviewId) {
        reviewRepository.lockAllOfMember(memberId);
        if (reviewRepository.deleteOwned(reviewId, memberId) == 0) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
    }

    private DocumentReviewResponse toResponse(DocumentReview review) {
        DocumentType documentType = review.getDocumentId() == null ? null
                : new DocumentType(review.getDocumentId(), documentName(review.getDocumentId()), review.getDocumentConfidence());
        List<DocumentReviewFinding> findings = review.getFindings().stream().filter(finding -> !legacyMissingSummary(finding)).toList();
        DocumentReviewResult result = resultOf(review.getStatus(), findings);
        return new DocumentReviewResponse(review.getId(), review.getPolicyId(), review.getFileName(), review.getStatus(),
                documentType, result, noteOf(review.getStatus(), result, findings),
                findings.stream().map(f -> new Finding(f.checkType(), f.reviewResult(), f.message())).toList(),
                review.getStatus() != ReviewStatus.PROCESSING, KoreanTime.toOffset(review.getCreatedAt()),
                KoreanTime.toOffset(review.getExpiresAt()));
    }

    /**
     * 예전 검사기는 올린 서류마다 '다른 필수 서류 누락/모두 준비'를 결과에 섞었다. 이제 누락은 목록의 누락 행으로만 보여주므로
     * 보관 기간(최대 365일)이 남은 예전 검토에서 그 항목을 빼고 결과를 다시 계산한다.
     */
    private static boolean legacyMissingSummary(DocumentReviewFinding finding) {
        return finding.checkType() == ReviewCheck.MISSING_FROM_CHECKLIST && finding.reviewResult() != DocumentReviewResult.NEEDS_CHECK;
    }

    /** 화면의 결과 세 가지. 처리 중·다시 찍기·유형 선택이 필요하거나, 종류만 알아내고 검사한 것이 없으면 확인 필요. */
    static DocumentReviewResult resultOf(ReviewStatus status, List<DocumentReviewFinding> findings) {
        return status == ReviewStatus.DONE && !findings.isEmpty()
                ? DocumentReviewResult.worst(findings.stream().map(DocumentReviewFinding::reviewResult).toList())
                : DocumentReviewResult.NEEDS_CHECK;
    }

    /** 확인할 점 한 줄: 결과와 같은 등급의 검사 문장을 잇는다. */
    private String noteOf(ReviewStatus status, DocumentReviewResult result, List<DocumentReviewFinding> findings) {
        return switch (status) {
            case PROCESSING -> PROCESSING_NOTE;
            case RETAKE_REQUIRED -> ocrEngine.available() ? RETAKE_NOTE : PDF_ONLY_NOTE;
            case TYPE_SELECTION_REQUIRED -> TYPE_SELECTION_NOTE;
            case DONE -> {
                String joined = findings.stream().filter(finding -> finding.reviewResult() == result)
                        .map(DocumentReviewFinding::message).collect(Collectors.joining(" · ")).replace(". · ", " · ");
                yield joined.isEmpty() ? TYPE_ONLY_NOTE : joined;
            }
        };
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
