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
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** 판정한 정책 목록(맞춤 혜택 카드의 조건 표시, '조건이 맞지 않는 정책' 목록). 저장된 판정 결과를 읽기만 한다. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class JudgedPolicyService {

    static final int MAX_POLICY_IDS = 100;

    private final PolicyMatchRepository matchRepository;
    private final JsonMapper jsonMapper;

    /**
     * @param rawStatuses  쉼표 구분 판정 상태(예: "PARTIAL,NOT_ELIGIBLE"). 비우면 조건을 맞춰 본 정책 모두(NOT_JUDGED 제외)
     * @param rawPolicyIds 쉼표 구분 정책 ID(최대 100개). 비우면 모두
     */
    public Page<Item> judgedPolicies(Long memberId, String rawStatuses, String rawPolicyIds, int page, int size) {
        List<Long> policyIds = IdListParameter.parse(rawPolicyIds, "policyIds", MAX_POLICY_IDS);
        return matchRepository.findJudgedRows(memberId, statuses(rawStatuses), policyIds.isEmpty(), policyIds,
                PageRequest.of(page, size)).map(this::item);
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

    /** 대상 아님은 미충족 핵심 조건(없으면 미충족 조건), 일부 조건 미충족은 미충족 조건을 "기준 (입력: 내 값)"으로. */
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
            return EnumSet.copyOf(EligibilitySummaryService.COUNTED);
        }
        Set<MatchStatus> statuses = EnumSet.noneOf(MatchStatus.class);
        for (String token : raw.split(",")) {
            if (!token.isBlank()) {
                statuses.add(status(token.strip()));
            }
        }
        return statuses;
    }

    private static MatchStatus status(String name) {
        return EligibilitySummaryService.COUNTED.stream()
                .filter(status -> status.name().equals(name))
                .findFirst()
                .orElseThrow(() -> ApiException.invalidField("statuses", FieldErrorReason.FORMAT,
                        "판정 상태는 " + EligibilitySummaryService.COUNTED + " 중에서 쉼표로 구분해 넣어 주세요"));
    }
}
