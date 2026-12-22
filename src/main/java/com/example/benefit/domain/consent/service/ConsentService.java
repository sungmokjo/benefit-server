package com.example.benefit.domain.consent.service;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.error.FieldErrorReason;
import com.example.benefit.common.time.KoreanTime;
import com.example.benefit.domain.consent.dto.ConsentState;
import com.example.benefit.domain.consent.dto.ConsentUpdateRequest;
import com.example.benefit.domain.consent.dto.ConsentUpdateResponse.Effects;
import com.example.benefit.domain.consent.dto.ConsentUpdateResponse.ReJudgment;
import com.example.benefit.domain.consent.dto.ConsentUpdateResponse;
import com.example.benefit.domain.consent.dto.MyConsentsResponse;
import com.example.benefit.domain.consent.dto.TermsResponse;
import com.example.benefit.domain.consent.entity.Consent;
import com.example.benefit.domain.consent.entity.ConsentTerm;
import com.example.benefit.domain.consent.entity.ConsentType;
import com.example.benefit.domain.consent.repository.ConsentRepository;
import com.example.benefit.domain.consent.repository.ConsentTermRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 약관·개인정보 동의 관리(ONB-02, API-010~012).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ConsentService {

    /** 민감정보 동의가 없으면 비활성화하는 입력 필드(ONB-03 질문 key). */
    public static final List<String> SENSITIVE_FIELDS = List.of("disability", "veteran", "multicultural", "northKoreanDefector");

    private final ConsentTermRepository consentTermRepository;
    private final ConsentRepository consentRepository;
    private final List<ConsentWithdrawalHandler> withdrawalHandlers;
    private final ReJudgmentRequester reJudgmentRequester;
    private final Clock clock;

    /** API-010 현재 버전의 동의 항목. */
    public TermsResponse terms() {
        List<TermsResponse.Item> items = currentTerms().values().stream()
                .map(term -> new TermsResponse.Item(term.getConsentType(), term.getTitle(), term.isMandatory(), term.getVersion(),
                        term.getVersionLabel(), term.getSummary(), term.getLeadText(),
                        term.rows().stream().map(row -> new TermsResponse.Row(row.items(), row.purpose(), row.retention())).toList(),
                        term.getNoticeTitle() == null ? null : new TermsResponse.Notice(term.getNoticeTitle(), term.getNoticeBody()),
                        "/terms/" + term.getConsentType() + "/" + term.getVersion()))
                .toList();
        return new TermsResponse(items);
    }

    /** API-011 내 동의 현황. */
    public MyConsentsResponse myConsents(Long memberId) {
        Map<ConsentType, ConsentTerm> current = currentTerms();
        Map<ConsentType, Consent> latest = consentRepository.findLatest(memberId);

        List<ConsentState> states = current.values().stream()
                .map(term -> stateOf(term, latest.get(term.getConsentType())))
                .toList();
        // 예전 버전에 동의한 필수 항목이 있거나, 이미 가입한 회원에게 새 필수 항목(예: 만 14세 이상 확인)이 생겼으면 재동의
        boolean reconsentRequired = current.values().stream()
                .filter(ConsentTerm::isMandatory)
                .anyMatch(term -> {
                    Consent consent = latest.get(term.getConsentType());
                    if (consent == null) {
                        return !latest.isEmpty();
                    }
                    return consent.isAgreed() && consent.getVersion().isBefore(term.getVersion());
                });
        return new MyConsentsResponse(states, reconsentRequired, disabledFields(latest.get(ConsentType.SENSITIVE)));
    }

    /**
     * API-012 동의 변경. 이력은 바뀐 항목만 행을 추가한다.
     * 저장 뒤에도 필수 항목이 현재 버전으로 동의돼 있지 않으면 403 CONSENT_REQUIRED.
     */
    @Transactional
    public ConsentUpdateResponse update(Long memberId, ConsentUpdateRequest request) {
        Map<ConsentType, ConsentTerm> current = currentTerms();
        validateItems(request.consents(), current);

        Map<ConsentType, Consent> latest = consentRepository.findLatest(memberId);
        requireMandatoryAgreed(request.consents(), current, latest);

        LocalDateTime now = LocalDateTime.now(clock);
        List<ConsentState> states = new ArrayList<>();
        Set<String> purgedFields = new LinkedHashSet<>();
        int cancelledNotifications = 0;
        Set<ConsentType> withdrawn = EnumSet.noneOf(ConsentType.class);

        for (ConsentUpdateRequest.Item item : request.consents()) {
            Consent previous = latest.get(item.type());
            boolean changed = previous == null || previous.isAgreed() != item.agreed() || !previous.getVersion().equals(item.version());
            if (changed) {
                consentRepository.append(memberId, item.type(), item.version(), item.agreed(), now);
            }
            LocalDateTime agreedAt = item.agreed() ? (changed ? now : previous.getCreatedAt()) : null;
            ConsentTerm term = current.get(item.type());
            states.add(new ConsentState(item.type(), term.getTitle(), term.isMandatory(), item.agreed(), item.version(),
                    term.getVersionLabel(), KoreanTime.toOffset(agreedAt)));

            if (previous != null && previous.isAgreed() && !item.agreed()) {
                withdrawn.add(item.type());
                for (ConsentWithdrawalHandler handler : withdrawalHandlers) {
                    if (handler.supports(item.type())) {
                        WithdrawalEffect effect = handler.onWithdrawn(memberId, item.type());
                        purgedFields.addAll(effect.purgedFields());
                        cancelledNotifications += effect.cancelledNotifications();
                    }
                }
            }
        }

        ReJudgment reJudgment = withdrawn.contains(ConsentType.SENSITIVE)
                ? reJudgmentRequester.request(memberId, "SENSITIVE_CONSENT_WITHDRAWN").orElse(null)
                : null;
        return new ConsentUpdateResponse(states, new Effects(List.copyOf(purgedFields), cancelledNotifications, reJudgment));
    }

    /** 다른 기능이 쓰는 동의 확인. 가장 최근 이력이 동의면 true(버전 무관). */
    public boolean hasAgreed(Long memberId, ConsentType type) {
        return consentRepository.findLatest(memberId, type).map(Consent::isAgreed).orElse(false);
    }

    private void validateItems(List<ConsentUpdateRequest.Item> items, Map<ConsentType, ConsentTerm> current) {
        Set<ConsentType> seen = EnumSet.noneOf(ConsentType.class);
        for (int i = 0; i < items.size(); i++) {
            ConsentUpdateRequest.Item item = items.get(i);
            if (!seen.add(item.type())) {
                throw ApiException.invalidField("consents[" + i + "].type", FieldErrorReason.DUPLICATE, "같은 항목이 두 번 들어 있어요");
            }
            ConsentTerm term = current.get(item.type());
            if (term == null || !term.getVersion().equals(item.version())) {
                throw ApiException.invalidField("consents[" + i + "].version", FieldErrorReason.OUTDATED,
                        "현재 약관 버전이 아니에요. 최신 약관을 다시 확인해 주세요");
            }
        }
    }

    private static void requireMandatoryAgreed(List<ConsentUpdateRequest.Item> items, Map<ConsentType, ConsentTerm> current,
                                               Map<ConsentType, Consent> latest) {
        for (ConsentTerm term : current.values()) {
            if (!term.isMandatory()) {
                continue;
            }
            boolean agreedAfter = items.stream()
                    .filter(item -> item.type() == term.getConsentType())
                    .findFirst()
                    .map(ConsentUpdateRequest.Item::agreed)
                    .orElseGet(() -> {
                        Consent consent = latest.get(term.getConsentType());
                        return consent != null && consent.isAgreed() && consent.getVersion().equals(term.getVersion());
                    });
            if (!agreedAfter) {
                throw new ApiException(ErrorCode.CONSENT_REQUIRED);
            }
        }
    }

    /** 화면 표시 버전은 동의한 버전이 현재 버전일 때만 준다. */
    private static ConsentState stateOf(ConsentTerm term, Consent consent) {
        if (consent == null) {
            return new ConsentState(term.getConsentType(), term.getTitle(), term.isMandatory(), false, term.getVersion(),
                    term.getVersionLabel(), null);
        }
        return new ConsentState(term.getConsentType(), term.getTitle(), term.isMandatory(), consent.isAgreed(),
                consent.getVersion(), consent.getVersion().equals(term.getVersion()) ? term.getVersionLabel() : null,
                consent.isAgreed() ? KoreanTime.toOffset(consent.getCreatedAt()) : null);
    }

    private static List<String> disabledFields(Consent sensitive) {
        return sensitive != null && sensitive.isAgreed() ? List.of() : SENSITIVE_FIELDS;
    }

    private Map<ConsentType, ConsentTerm> currentTerms() {
        return consentTermRepository.findCurrent(LocalDate.now(clock));
    }
}
