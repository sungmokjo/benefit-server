package com.example.benefit.favorite;

import com.example.benefit.common.enums.MatchStatus;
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
import java.util.Optional;

/**
 * 판정 결과를 정책 카드용 요약(status·statusLabel·primaryReason)으로 바꾼다.
 * primaryReason은 상태에 맞는 근거 문장 하나: 신청 가능성 높음 → 충족, 대상 아님·일부 미충족·중복 확인 → 미충족,
 * 추가 정보 필요 → 판단 불가. 맞는 문장이 없으면 첫 근거 문장.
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
        Optional<RuleResult> wanted = switch (status) {
            case LIKELY -> Optional.of(RuleResult.PASS);
            case NOT_ELIGIBLE, PARTIAL, DUPLICATE_CHECK -> Optional.of(RuleResult.FAIL);
            case NEEDS_INFO -> Optional.of(RuleResult.UNKNOWN);
            default -> Optional.empty();
        };
        List<EligibilityReason> withSentence = reasons.stream()
                .filter(r -> r.sentence() != null && !r.sentence().isBlank())
                .toList();
        return wanted.flatMap(result -> withSentence.stream().filter(r -> r.result() == result).findFirst())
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
