package com.example.benefit.domain.eligibility.service;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.FieldErrorReason;
import com.example.benefit.common.web.IdListParameter;
import com.example.benefit.domain.eligibility.dto.EligibilityReason;
import com.example.benefit.domain.eligibility.dto.JudgedPoliciesResponse;
import com.example.benefit.domain.eligibility.dto.JudgedPoliciesResponse.Condition;
import com.example.benefit.domain.eligibility.dto.JudgedPoliciesResponse.Item;
import com.example.benefit.domain.eligibility.entity.ConditionType;
import com.example.benefit.domain.eligibility.entity.RuleResult;
import com.example.benefit.domain.eligibility.repository.PolicyMatchRepository;
import com.example.benefit.domain.eligibility.repository.PolicyMatchRepository.JudgedRow;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** 판정한 정책 목록(맞춤 혜택 카드의 조건 표시, '조건이 맞지 않는 정책' 목록). 저장된 판정 결과를 읽기만 한다. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class JudgedPolicyService {

    static final int MAX_POLICY_IDS = 100;

    private final PolicyMatchRepository matchRepository;
    private final JsonMapper jsonMapper;

    /**
     * @param rawStatuses  쉼표 구분 판정 상태(예: "PARTIAL,NOT_ELIGIBLE"). 비우면 모두
     * @param rawPolicyIds 쉼표 구분 정책 ID(최대 100개). 비우면 모두
     */
    public JudgedPoliciesResponse judgedPolicies(Long memberId, String rawStatuses, String rawPolicyIds) {
        Set<MatchStatus> statuses = statuses(rawStatuses);
        Set<Long> policyIds = Set.copyOf(IdListParameter.parse(rawPolicyIds, "policyIds", MAX_POLICY_IDS));
        return new JudgedPoliciesResponse(matchRepository.findJudgedRows(memberId).stream()
                .filter(row -> statuses.contains(row.status()))
                .filter(row -> policyIds.isEmpty() || policyIds.contains(row.policyId()))
                .sorted(Comparator.comparingInt(row -> EligibilitySummaryService.COUNTED.indexOf(row.status())))
                .map(this::item)
                .toList());
    }

    private Item item(JudgedRow row) {
        List<EligibilityReason> reasons = Arrays.asList(jsonMapper.readValue(row.reasonsJson(), EligibilityReason[].class));
        return new Item(row.policyId(), row.policyName(), row.organization(), row.status(), row.status().label(),
                reasons.stream()
                        .filter(reason -> !EligibilityEngine.PERIOD_CONDITION.equals(reason.conditionName()))
                        .map(reason -> new Condition(reason.conditionName(), reason.criterionText(), reason.result()))
                        .toList(),
                reason(row.status(), reasons));
    }

    /** 해당하지 않음은 미충족 핵심 조건(없으면 미충족 조건), 일부 조건 미충족은 미충족 조건을 "기준 (입력: 내 값)"으로. */
    static String reason(MatchStatus status, List<EligibilityReason> reasons) {
        Optional<EligibilityReason> failed = reasons.stream().filter(reason -> reason.result() == RuleResult.FAIL).findFirst();
        Optional<EligibilityReason> cause = switch (status) {
            case NOT_ELIGIBLE -> reasons.stream()
                    .filter(reason -> reason.result() == RuleResult.FAIL && reason.conditionType() == ConditionType.CORE)
                    .findFirst()
                    .or(() -> failed);
            case PARTIAL -> failed;
            default -> Optional.empty();
        };
        return cause.map(reason -> {
            String criterion = reason.criterionText() != null ? reason.criterionText() : reason.conditionName();
            return reason.myValueSummary() == null ? criterion : criterion + " (입력: " + reason.myValueSummary() + ")";
        }).orElse(null);
    }

    private static Set<MatchStatus> statuses(String raw) {
        if (raw == null || raw.isBlank()) {
            return EnumSet.allOf(MatchStatus.class);
        }
        Set<MatchStatus> statuses = EnumSet.noneOf(MatchStatus.class);
        for (String token : raw.split(",")) {
            if (token.isBlank()) {
                continue;
            }
            try {
                statuses.add(MatchStatus.valueOf(token.strip()));
            } catch (IllegalArgumentException e) {
                throw ApiException.invalidField("statuses", FieldErrorReason.FORMAT,
                        "판정 상태는 " + Arrays.toString(MatchStatus.values()) + " 중에서 쉼표로 구분해 넣어 주세요");
            }
        }
        return statuses;
    }
}
