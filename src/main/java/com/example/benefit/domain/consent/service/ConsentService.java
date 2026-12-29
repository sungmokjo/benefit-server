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
import com.example.benefit.domain.member.repository.MemberRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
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

    /**
     * 민감정보 동의가 없으면 비활성화하는 입력 필드(ONB-03 질문 key)와, 그 항목이 처음 적힌 동의 문구의 버전.
     * 그보다 예전 문구에 동의한 회원은 그 항목에 동의한 것이 아니다. 항목을 더하려면 동의 문구의 새 버전부터 등록한다.
     */
    static final Map<String, LocalDate> SENSITIVE_FIELDS = sensitiveFields();

    private final ConsentTermRepository consentTermRepository;
    private final ConsentRepository consentRepository;
    private final List<ConsentWithdrawalHandler> withdrawalHandlers;
    private final ReJudgmentRequester reJudgmentRequester;
    private final MemberRepository memberRepository;
    private final Clock clock;

    /** API-010 현재 버전의 동의 항목. */
    public TermsResponse terms() {
        List<TermsResponse.Item> items = currentTerms().values().stream()
                .map(term -> new TermsResponse.Item(term.getConsentType(), term.getTitle(), term.isMandatory(), term.getVersion(),
                        term.getSummary(), term.getPurpose(), term.collectedItemList(), term.getRetention(),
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
        boolean reconsentRequired = current.values().stream()
                .filter(ConsentTerm::isMandatory)
                .anyMatch(term -> {
                    Consent consent = latest.get(term.getConsentType());
                    return consent != null && consent.isAgreed() && consent.getVersion().isBefore(term.getVersion());
                });
        return new MyConsentsResponse(states, reconsentRequired, disabledFields(latest.get(ConsentType.SENSITIVE)));
    }

    /**
     * API-012 동의 변경. 이력은 바뀐 항목만 행을 추가한다.
     * 저장 뒤에도 필수 항목이 현재 버전으로 동의돼 있지 않으면 403 CONSENT_REQUIRED.
     * 선택 동의를 철회하기만 할 때는 예전 버전에 동의한 것으로 충분하다. 새 약관에 동의하지 않아도 철회는 언제든 할 수 있어야 한다.
     */
    @Transactional
    public ConsentUpdateResponse update(Long memberId, ConsentUpdateRequest request) {
        // 답을 저장하는 요청과 겹치면 차례로 처리한다. 겹치면 방금 저장한 답을 철회가 못 보고 남긴다
        memberRepository.lock(memberId);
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
            states.add(new ConsentState(item.type(), item.agreed(), item.version(), KoreanTime.toOffset(agreedAt)));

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

    /** 민감정보 처리에 동의하지 않아 받거나 쓸 수 없는 입력 필드. 동의했어도 그때의 문구에 없던 항목은 들어간다. */
    public List<String> disabledFields(Long memberId) {
        return disabledFields(consentRepository.findLatest(memberId, ConsentType.SENSITIVE).orElse(null));
    }

    /** 다른 기능이 쓰는 동의 확인. 가장 최근 이력이 동의면 true(버전 무관). */
    public boolean hasAgreed(Long memberId, ConsentType type) {
        return consentRepository.findLatest(memberId, type).map(Consent::isAgreed).orElse(false);
    }

    /**
     * {@link #hasAgreed}와 같고, 동의 행을 트랜잭션이 끝날 때까지 잠근다. 개수 제한처럼 같은 회원의 요청을
     * 하나씩 처리해야 할 때 쓴다(동시에 보내 제한을 넘기지 못하게).
     */
    public boolean lockAgreed(Long memberId, ConsentType type) {
        return consentRepository.findTopByMemberIdAndConsentTypeOrderByIdDesc(memberId, type)
                .map(Consent::isAgreed).orElse(false);
    }

    /** 필수 항목에 모두 동의했는지(버전 무관 — 새 약관의 재동의는 {@link #myConsents}가 따로 알린다). */
    public boolean hasAgreedMandatory(Long memberId) {
        Map<ConsentType, Consent> latest = consentRepository.findLatest(memberId);
        return currentTerms().values().stream()
                .filter(ConsentTerm::isMandatory)
                .map(term -> latest.get(term.getConsentType()))
                .allMatch(consent -> consent != null && consent.isAgreed());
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
        boolean onlyWithdraws = items.stream().noneMatch(ConsentUpdateRequest.Item::agreed);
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
                        return consent != null && consent.isAgreed()
                                && (onlyWithdraws || consent.getVersion().equals(term.getVersion()));
                    });
            if (!agreedAfter) {
                throw new ApiException(ErrorCode.CONSENT_REQUIRED);
            }
        }
    }

    private static ConsentState stateOf(ConsentTerm term, Consent consent) {
        if (consent == null) {
            return new ConsentState(term.getConsentType(), false, term.getVersion(), null);
        }
        return new ConsentState(term.getConsentType(), consent.isAgreed(), consent.getVersion(),
                consent.isAgreed() ? KoreanTime.toOffset(consent.getCreatedAt()) : null);
    }

    private static List<String> disabledFields(Consent sensitive) {
        return SENSITIVE_FIELDS.entrySet().stream()
                .filter(field -> sensitive == null || !sensitive.isAgreed() || sensitive.getVersion().isBefore(field.getValue()))
                .map(Map.Entry::getKey)
                .toList();
    }

    private static Map<String, LocalDate> sensitiveFields() {
        Map<String, LocalDate> fields = new LinkedHashMap<>();
        for (String field : List.of("disability", "veteran", "multicultural", "northKoreanDefector")) {
            fields.put(field, LocalDate.of(2026, 12, 1));
        }
        fields.put("pregnancyStatus", LocalDate.of(2026, 12, 29));
        return Collections.unmodifiableMap(fields);
    }

    private Map<ConsentType, ConsentTerm> currentTerms() {
        return consentTermRepository.findCurrent(LocalDate.now(clock));
    }
}
