package com.example.benefit.domain.documentreview.service;

import com.example.benefit.domain.document.entity.DocumentMaster;
import com.example.benefit.domain.document.entity.DocumentRequirement;
import com.example.benefit.domain.document.entity.PolicyDocument;
import com.example.benefit.domain.document.repository.DocumentMasterRepository;
import com.example.benefit.domain.document.repository.MemberDocumentCheckRepository;
import com.example.benefit.domain.document.repository.PolicyDocumentRepository;
import com.example.benefit.domain.document.service.ValidityPeriods;
import com.example.benefit.domain.documentreview.entity.DocumentReviewFinding;
import com.example.benefit.domain.documentreview.entity.DocumentReviewResult;
import com.example.benefit.domain.documentreview.entity.ReviewCheck;
import com.example.benefit.domain.documentreview.entity.ReviewStatus;
import com.example.benefit.domain.documentreview.repository.DocumentReviewRepository;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 서버 규칙 검사(DOC-02 처리 로직 4). 결과는 '누락' / '확인 필요' / '형식상 이상 없음'으로만 낸다.
 * 근거가 없으면(유효기간 문구 없음, 가구원 수 미입력 등) 그 검사는 하지 않는다(추정 금지).
 */
@Component
@RequiredArgsConstructor
class DocumentReviewChecker {

    static final String RESIDENT_REGISTRATION_COPY = "주민등록등본";

    private static final Pattern LABELED_ISSUE_DATE = Pattern.compile(
            "발\\s*급\\s*일\\s*(?:자)?\\s*[:：]?\\s*(\\d{4})\\s*[.\\-/년]\\s*(\\d{1,2})\\s*[.\\-/월]\\s*(\\d{1,2})");
    private static final Pattern KOREAN_DATE = Pattern.compile("(\\d{4})\\s*년\\s*(\\d{1,2})\\s*월\\s*(\\d{1,2})\\s*일");
    private static final int TRAILER_LENGTH = 300;
    private static final Pattern NAME = Pattern.compile("성\\s*명\\s*[:：]?\\s*([가-힣]{2,5})");

    private final PolicyDocumentRepository policyDocumentRepository;
    private final DocumentMasterRepository documentMasterRepository;
    private final MemberDocumentCheckRepository checkRepository;
    private final DocumentReviewRepository reviewRepository;

    List<DocumentReviewFinding> check(Subject subject) {
        List<PolicyDocumentLine> policyDocuments = policyDocuments(subject.policyId());
        List<OtherReview> others = otherReviews(subject);
        List<DocumentReviewFinding> findings = new ArrayList<>();

        policyDocuments.stream()
                .filter(line -> line.documentId().equals(subject.documentId()))
                .findFirst()
                .flatMap(line -> issueDate(subject, line.validityText()))
                .ifPresent(findings::add);
        householdSize(subject).ifPresent(findings::add);
        nameMatch(subject, others).ifPresent(findings::add);
        findings.addAll(checklist(subject, policyDocuments, others));
        return findings;
    }

    private static Optional<DocumentReviewFinding> issueDate(Subject subject, String validityText) {
        OptionalInt validDays = ValidityPeriods.toDays(validityText);
        if (validDays.isEmpty()) {
            return Optional.empty();
        }
        Optional<LocalDate> issuedOn = issueDateOf(subject.maskedText());
        if (issuedOn.isEmpty()) {
            return Optional.of(finding(ReviewCheck.ISSUE_DATE, DocumentReviewResult.NEEDS_CHECK,
                    "발급일을 찾지 못했어요. 원문 유효기간(" + validityText + ")에 맞는지 직접 확인해 주세요"));
        }
        long age = ChronoUnit.DAYS.between(issuedOn.get(), subject.today());
        if (age < 0) {
            return Optional.of(finding(ReviewCheck.ISSUE_DATE, DocumentReviewResult.NEEDS_CHECK, "발급일을 다시 확인해 주세요"));
        }
        if (age > validDays.getAsInt()) {
            return Optional.of(finding(ReviewCheck.ISSUE_DATE, DocumentReviewResult.NEEDS_CHECK,
                    "발급일이 원문 유효기간(" + validityText + ")을 지났을 수 있어요"));
        }
        return Optional.of(finding(ReviewCheck.ISSUE_DATE, DocumentReviewResult.NO_ISSUE_FOUND,
                "발급일이 원문 유효기간(" + validityText + ") 안에 있어요"));
    }

    /** '발급일' 표시가 있으면 그 날짜, 없으면 서류 끝부분의 마지막 'YYYY년 M월 D일'. */
    static Optional<LocalDate> issueDateOf(String text) {
        Matcher labeled = LABELED_ISSUE_DATE.matcher(text);
        if (labeled.find()) {
            return toDate(labeled);
        }
        String trailer = text.length() > TRAILER_LENGTH ? text.substring(text.length() - TRAILER_LENGTH) : text;
        Matcher dates = KOREAN_DATE.matcher(trailer);
        Optional<LocalDate> last = Optional.empty();
        while (dates.find()) {
            Optional<LocalDate> date = toDate(dates);
            if (date.isPresent()) {
                last = date;
            }
        }
        return last;
    }

    private static Optional<LocalDate> toDate(Matcher matcher) {
        try {
            return Optional.of(LocalDate.of(Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)),
                    Integer.parseInt(matcher.group(3))));
        } catch (DateTimeException e) {
            return Optional.empty();
        }
    }

    private static Optional<DocumentReviewFinding> householdSize(Subject subject) {
        if (!RESIDENT_REGISTRATION_COPY.equals(subject.documentName()) || subject.identifierCount() == 0
                || subject.profileHouseholdSize() == null) {
            return Optional.empty();
        }
        int onDocument = subject.identifierCount();
        int entered = subject.profileHouseholdSize();
        if (onDocument == entered) {
            return Optional.of(finding(ReviewCheck.HOUSEHOLD_SIZE, DocumentReviewResult.NO_ISSUE_FOUND,
                    "등본 세대원 수와 입력한 가구원 수가 같아요"));
        }
        return Optional.of(finding(ReviewCheck.HOUSEHOLD_SIZE, DocumentReviewResult.NEEDS_CHECK,
                "등본 세대원 수(" + onDocument + "명)와 입력한 가구원 수(" + entered + "명)가 달라요. "
                        + "정책마다 가구원 기준이 다를 수 있으니 확인해 주세요"));
    }

    private static Optional<DocumentReviewFinding> nameMatch(Subject subject, List<OtherReview> others) {
        Optional<String> name = nameOf(subject.maskedText());
        Set<String> otherNames = others.stream()
                .map(other -> nameOf(other.maskedText()))
                .flatMap(Optional::stream)
                .collect(Collectors.toSet());
        if (name.isEmpty() || otherNames.isEmpty()) {
            return Optional.empty();
        }
        if (otherNames.size() == 1 && otherNames.contains(name.get())) {
            return Optional.of(finding(ReviewCheck.NAME_MATCH, DocumentReviewResult.NO_ISSUE_FOUND, "다른 서류와 성명이 같아요"));
        }
        return Optional.of(finding(ReviewCheck.NAME_MATCH, DocumentReviewResult.NEEDS_CHECK,
                "다른 서류와 성명이 달라요. 신청인 본인의 서류인지 확인해 주세요"));
    }

    static Optional<String> nameOf(String text) {
        if (text == null) {
            return Optional.empty();
        }
        Matcher matcher = NAME.matcher(text);
        return matcher.find() ? Optional.of(matcher.group(1)) : Optional.empty();
    }

    private List<DocumentReviewFinding> checklist(Subject subject, List<PolicyDocumentLine> policyDocuments,
                                                  List<OtherReview> others) {
        List<DocumentReviewFinding> findings = new ArrayList<>();
        if (policyDocuments.isEmpty()) {
            return findings;
        }
        if (policyDocuments.stream().noneMatch(line -> line.documentId().equals(subject.documentId()))) {
            findings.add(finding(ReviewCheck.MISSING_FROM_CHECKLIST, DocumentReviewResult.NEEDS_CHECK,
                    "이 정책의 서류 목록에 없는 서류예요"));
        }
        Set<Long> prepared = new HashSet<>(checkedDocuments(subject.memberId(), subject.policyId()));
        prepared.add(subject.documentId());
        others.stream().map(OtherReview::documentId).filter(Objects::nonNull).forEach(prepared::add);
        List<String> missing = policyDocuments.stream()
                .filter(line -> line.requirement() == DocumentRequirement.REQUIRED)
                .filter(line -> !prepared.contains(line.documentId()))
                .map(PolicyDocumentLine::name)
                .toList();
        findings.add(missing.isEmpty()
                ? finding(ReviewCheck.MISSING_FROM_CHECKLIST, DocumentReviewResult.NO_ISSUE_FOUND, "필수 서류를 모두 준비했어요")
                : finding(ReviewCheck.MISSING_FROM_CHECKLIST, DocumentReviewResult.MISSING,
                        "아직 준비하지 않은 필수 서류가 있어요: " + String.join(", ", missing)));
        return findings;
    }

    private List<PolicyDocumentLine> policyDocuments(Long policyId) {
        List<PolicyDocument> documents = policyDocumentRepository.findByPolicyIdOrderBySortOrderAsc(policyId);
        Map<Long, String> names = documentMasterRepository
                .findByIdIn(documents.stream().map(PolicyDocument::getDocumentId).toList()).stream()
                .collect(Collectors.toMap(DocumentMaster::getId, DocumentMaster::getName));
        return documents.stream()
                .map(document -> new PolicyDocumentLine(document.getDocumentId(), names.get(document.getDocumentId()),
                        document.getRequirement(), document.getValidityText()))
                .toList();
    }

    private List<Long> checkedDocuments(Long memberId, Long policyId) {
        return checkRepository.findCheckedDocumentIds(memberId, policyId);
    }

    private List<OtherReview> otherReviews(Subject subject) {
        return reviewRepository.findByMemberIdAndPolicyIdAndIdNotAndStatusAndExpiresAtAfter(subject.memberId(),
                        subject.policyId(), subject.reviewId(), ReviewStatus.DONE, subject.now()).stream()
                .map(review -> new OtherReview(review.getDocumentId(), review.getMaskedText()))
                .toList();
    }

    private static DocumentReviewFinding finding(ReviewCheck check, DocumentReviewResult result, String message) {
        return new DocumentReviewFinding(check, result, message);
    }

    record Subject(Long reviewId, Long memberId, Long policyId, Long documentId, String documentName, String maskedText,
                   int identifierCount, Integer profileHouseholdSize, LocalDateTime now) {

        LocalDate today() {
            return now.toLocalDate();
        }
    }

    record PolicyDocumentLine(Long documentId, String name, DocumentRequirement requirement, String validityText) {
    }

    record OtherReview(Long documentId, String maskedText) {
    }
}
