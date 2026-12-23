package com.example.benefit.domain.documentreview.service;

import com.example.benefit.domain.document.entity.DocumentMaster;
import com.example.benefit.domain.document.entity.DocumentRequirement;
import com.example.benefit.domain.document.entity.PolicyDocument;
import com.example.benefit.domain.document.parser.DocumentNames;
import com.example.benefit.domain.document.repository.DocumentMasterRepository;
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
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
    static final String FAMILY_RELATION_CERTIFICATE = "가족관계증명서";
    static final String NOT_IN_CHECKLIST = "이 정책의 서류 목록에 없는 서류예요";
    static final String UNKNOWN_TYPE = "어떤 서류인지 알아보지 못했어요. 이 정책에 내는 서류가 맞는지 공고에서 확인해 주세요.";

    private static final Pattern LABELED_ISSUE_DATE = Pattern.compile(
            "발\\s*[급행]\\s*일\\s*[자시]?\\s*[:：]?\\s*(\\d{4})\\s*[.,\\-/년]\\s*(\\d{1,2})\\s*[.,\\-/월]\\s*(\\d{1,2})");
    private static final Pattern KOREAN_DATE = Pattern.compile("(\\d{4})\\s*년\\s*(\\d{1,2})\\s*월\\s*(\\d{1,2})\\s*일");
    private static final int TRAILER_LENGTH = 300;
    /** '성명' 뒤에 적힌 이름. "성 명 : 홍길동", "성명(한자) 홍 길 동(洪吉童)" */
    private static final Pattern LABELED_NAME = Pattern.compile("성\\s*명\\s*(?:\\([^()]{1,10}\\)\\s*)?[:：]?\\s*"
            + "([가-힣]{2,5}|(?:[가-힣] ){1,3}[가-힣])(?![가-힣])");
    /** 표의 제목 줄("성명 주민등록번호")이나 안내 문장에서 '성명' 다음에 오는 말. 이름으로 보지 않는다. */
    private static final Pattern NOT_NAME = Pattern.compile(
            "(?:주민|생년|생일|출생|성별|관계|구분|한글|한자|영문|국적|외국인|전입|전화|연락|휴대|주소|서명|날인|기재|또는|직위|소속|학번|학과).*");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy.M.d");

    private final PolicyDocumentRepository policyDocumentRepository;
    private final DocumentMasterRepository documentMasterRepository;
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
        findings.addAll(checklist(subject, policyDocuments));
        return findings;
    }

    private static Optional<DocumentReviewFinding> issueDate(Subject subject, String validityText) {
        Optional<String> period = ValidityPeriods.periodOf(validityText);
        if (period.isEmpty()) {
            return Optional.empty();
        }
        Optional<LocalDate> found = issueDateOf(subject.maskedText());
        if (found.isEmpty()) {
            return Optional.of(finding(ReviewCheck.ISSUE_DATE, DocumentReviewResult.NEEDS_CHECK,
                    "발급일을 찾지 못했어요. 공고의 유효기간(" + validityText + ")에 맞는지 직접 확인해 주세요."));
        }
        LocalDate issuedOn = found.get();
        String date = DATE.format(issuedOn);
        if (issuedOn.isAfter(subject.today())) {
            return Optional.of(finding(ReviewCheck.ISSUE_DATE, DocumentReviewResult.NEEDS_CHECK,
                    "발급일이 오늘보다 뒤예요(" + date + "). 다시 확인해 주세요."));
        }
        if (ValidityPeriods.validUntil(validityText, issuedOn).filter(until -> until.isBefore(subject.today())).isPresent()) {
            return Optional.of(finding(ReviewCheck.ISSUE_DATE, DocumentReviewResult.NEEDS_CHECK,
                    "발급일이 " + withObjectParticle(period.get()) + " 넘었어요(" + date + "). 공고의 유효기간을 확인하세요."));
        }
        return Optional.of(finding(ReviewCheck.ISSUE_DATE, DocumentReviewResult.NO_ISSUE_FOUND, "발급일 " + date));
    }

    /** "3개월을", "2주를" */
    private static String withObjectParticle(String period) {
        return period + ((period.charAt(period.length() - 1) - '가') % 28 == 0 ? "를" : "을");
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

    /** 등본·가족관계증명서에 적힌 사람 수와 입력한 가구원 수. */
    private static Optional<DocumentReviewFinding> householdSize(Subject subject) {
        boolean residentCopy = RESIDENT_REGISTRATION_COPY.equals(subject.documentName());
        if (!residentCopy && !FAMILY_RELATION_CERTIFICATE.equals(subject.documentName())
                || subject.identifierCount() == 0 || subject.profileHouseholdSize() == null) {
            return Optional.empty();
        }
        int onDocument = subject.identifierCount();
        int entered = subject.profileHouseholdSize();
        if (onDocument == entered) {
            return Optional.of(finding(ReviewCheck.HOUSEHOLD_SIZE, DocumentReviewResult.NO_ISSUE_FOUND,
                    "가구원 " + entered + "명이 입력 정보와 같아요"));
        }
        if (!residentCopy) {
            return Optional.empty(); // 가족관계증명서에는 따로 사는 가족도 나와, 수가 달라도 잘못 입력한 것이 아니다
        }
        return Optional.of(finding(ReviewCheck.HOUSEHOLD_SIZE, DocumentReviewResult.NEEDS_CHECK,
                "등본 세대원 수(" + onDocument + "명)와 입력한 가구원 수(" + entered + "명)가 달라요. "
                        + "정책마다 가구원 기준이 다를 수 있으니 확인해 주세요."));
    }

    /** 같은 정책에 올린 다른 서류들과 성명 비교. 견줄 수 있는 서류가 없으면 검사하지 않는다. */
    private static Optional<DocumentReviewFinding> nameMatch(Subject subject, List<OtherReview> others) {
        Set<Boolean> compared = others.stream()
                .map(other -> samePerson(subject.maskedText(), other.maskedText()))
                .flatMap(Optional::stream)
                .collect(Collectors.toSet());
        if (compared.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(compared.contains(false)
                ? finding(ReviewCheck.NAME_MATCH, DocumentReviewResult.NEEDS_CHECK,
                        "다른 서류와 성명이 달라요. 신청인 본인의 서류인지 확인해 주세요.")
                : finding(ReviewCheck.NAME_MATCH, DocumentReviewResult.NO_ISSUE_FOUND, "다른 서류와 성명이 같아요"));
    }

    /**
     * 두 서류에 같은 사람이 나오는지. 등본의 세대주나 계약서의 임대인처럼 다른 사람도 함께 적혀 있어,
     * 한쪽에 적힌 성명 중 하나라도 다른 쪽에 있으면 같은 사람의 서류로 본다. 한쪽에라도 성명을 못 찾고 겹치지도 않으면 알 수 없다(빈 값).
     */
    static Optional<Boolean> samePerson(String text, String otherText) {
        Set<String> names = namesIn(text);
        Set<String> otherNames = namesIn(otherText);
        String squashed = DocumentTitles.squash(text == null ? "" : text);
        String otherSquashed = DocumentTitles.squash(otherText == null ? "" : otherText);
        if (names.stream().anyMatch(otherSquashed::contains) || otherNames.stream().anyMatch(squashed::contains)) {
            return Optional.of(true);
        }
        return names.isEmpty() || otherNames.isEmpty() ? Optional.empty() : Optional.of(false);
    }

    /** '성명' 뒤에 적힌 이름들(띄어 쓴 이름은 붙여서). */
    static Set<String> namesIn(String text) {
        return text == null ? Set.of() : LABELED_NAME.matcher(text).results()
                .map(match -> match.group(1).replace(" ", ""))
                .filter(name -> !NOT_NAME.matcher(name).matches())
                .collect(Collectors.toSet());
    }

    /**
     * 종류를 알아보지 못했거나 이 정책의 서류 목록에 없는 서류면 확인 필요. 목록에 '그 밖의 서류'가 있으면 원문에 적힌 서류가 더 있다는 뜻이라
     * 목록에 없는 서류라고 단정하지 않는다. 아직 올리지 않은 필수 서류는 올린 서류의 결과에 섞지 않고
     * 검토 목록에서 '누락' 행으로 따로 보여준다(DocumentReviewService.list).
     */
    private static List<DocumentReviewFinding> checklist(Subject subject, List<PolicyDocumentLine> policyDocuments) {
        if (subject.documentId() == null) {
            return List.of(finding(ReviewCheck.MISSING_FROM_CHECKLIST, DocumentReviewResult.NEEDS_CHECK, UNKNOWN_TYPE));
        }
        if (policyDocuments.isEmpty() || policyDocuments.stream().anyMatch(line ->
                line.documentId().equals(subject.documentId()) || DocumentNames.OTHER.equals(line.name()))) {
            return List.of();
        }
        return List.of(finding(ReviewCheck.MISSING_FROM_CHECKLIST, DocumentReviewResult.NEEDS_CHECK, NOT_IN_CHECKLIST));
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

    private List<OtherReview> otherReviews(Subject subject) {
        return reviewRepository.findByMemberIdAndPolicyIdAndIdNotAndStatusAndExpiresAtAfter(subject.memberId(),
                        subject.policyId(), subject.reviewId(), ReviewStatus.DONE, subject.now()).stream()
                .map(review -> new OtherReview(review.getDocumentId(), review.getMaskedText()))
                .toList();
    }

    private static DocumentReviewFinding finding(ReviewCheck check, DocumentReviewResult result, String message) {
        return new DocumentReviewFinding(check, result, message);
    }

    /** @param documentId 알아낸 서류 종류. 모르면 null */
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
