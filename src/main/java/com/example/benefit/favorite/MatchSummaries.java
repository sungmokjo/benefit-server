package com.example.benefit.favorite;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.common.enums.UnknownReason;
import com.example.benefit.domain.eligibility.dto.EligibilityReason;
import com.example.benefit.domain.eligibility.entity.PolicyMatch;
import com.example.benefit.domain.eligibility.entity.RuleResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * 판정 결과를 정책 카드용 요약(status·statusLabel·primaryReason)으로 바꾼다.
 * primaryReason은 상태에 맞는 근거 문장 하나: 신청 가능성 높음 → 충족, 대상 아님·일부 미충족·중복 확인 → 미충족,
 * 추가 정보 필요·공고 확인 필요 → 판단 불가. 추가 정보 필요는 회원에게 물을 조건을 먼저 쓴다: 상태를 정한 기준과 같은 값
 * ({@link EligibilityReason#missingField})으로 골라야 '정보 더 입력하기' 버튼과 말이 어긋나지 않는다. 공고 확인 필요는 공고에
 * 글로만 있는 조건을 '모름'으로 답한 조건보다 먼저 쓴다. 맞는 문장이 없으면 첫 근거 문장.
 */
@Component
public class MatchSummaries {

    private static final Logger log = LoggerFactory.getLogger(MatchSummaries.class);

    private final FavoriteMatchReader matchReader;
    private final JsonMapper jsonMapper;

    public MatchSummaries(FavoriteMatchReader matchReader, JsonMapper jsonMapper) {
        this.matchReader = matchReader;
        this.jsonMapper = jsonMapper;
    }

    public record Summary(MatchStatus status, String statusLabel, String primaryReason) {
    }

    /** 정책 ID → 요약. 판정 결과가 없는 정책은 빠진다. */
    public Map<Long, Summary> of(Long memberId, Collection<Long> policyIds) {
        Map<Long, Summary> out = new HashMap<>();
        if (policyIds.isEmpty()) {
            return out;
        }
        for (PolicyMatch match : matchReader.findByMemberIdAndPolicyIdIn(memberId, policyIds)) {
            if (match.getStatus() != null) {
                out.put(match.getPolicyId(), new Summary(match.getStatus(), match.getStatus().label(),
                        primaryReason(match.getStatus(), reasons(match))));
            }
        }
        return out;
    }

    static String primaryReason(MatchStatus status, List<EligibilityReason> reasons) {
        List<Predicate<EligibilityReason>> wanted = switch (status) {
            case LIKELY -> List.of(r -> r.result() == RuleResult.PASS);
            case NOT_ELIGIBLE, PARTIAL, DUPLICATE_CHECK -> List.of(r -> r.result() == RuleResult.FAIL);
            case NEEDS_INFO -> List.of(r -> r.missingField() != null, r -> r.result() == RuleResult.UNKNOWN);
            case NOTICE_CHECK -> List.of(r -> r.unknownReason() == UnknownReason.U3_UNSTRUCTURED_RULE,
                    r -> r.result() == RuleResult.UNKNOWN);
            default -> List.of();
        };
        List<EligibilityReason> withSentence = reasons.stream()
                .filter(r -> r.sentence() != null && !r.sentence().isBlank())
                .toList();
        return wanted.stream()
                .flatMap(reason -> withSentence.stream().filter(reason))
                .findFirst()
                .or(() -> withSentence.stream().findFirst())
                .map(EligibilityReason::sentence)
                .orElse(null);
    }

    private List<EligibilityReason> reasons(PolicyMatch match) {
        if (match.getReasonsJson() == null || match.getReasonsJson().isBlank()) {
            return List.of();
        }
        try {
            return Arrays.stream(jsonMapper.readValue(match.getReasonsJson(), EligibilityReason[].class))
                    .filter(Objects::nonNull)
                    .toList();
        } catch (RuntimeException e) {
            log.warn("Unreadable eligibility reasons memberId={} policyId={}", match.getMemberId(), match.getPolicyId(), e);
            return List.of();
        }
    }
}
