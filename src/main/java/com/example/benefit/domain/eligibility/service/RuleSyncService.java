package com.example.benefit.domain.eligibility.service;

import com.example.benefit.domain.eligibility.entity.EligibilityRule;
import com.example.benefit.domain.eligibility.entity.RuleStatus;
import com.example.benefit.domain.eligibility.repository.EligibilityQueryRepository;
import com.example.benefit.domain.eligibility.repository.EligibilityRuleRepository;
import com.example.benefit.domain.eligibility.service.RuleFiles.Loaded;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 규칙 파일을 eligibility_rules에 맞춘다(ADM-01). 파일이 기준이라 몇 번을 돌려도 결과가 같다.
 * <ul>
 *     <li>파일 내용이 그대로면 건드리지 않고, 달라졌으면 옛 규칙을 내리고(RETIRED) 새 규칙을 넣는다.</li>
 *     <li>파일이 없어진 정책은 규칙을 내린다. 잘못된 파일이 하나라도 있으면 없어진 것인지 알 수 없어 내리지 않는다.</li>
 *     <li>발췌가 지금 수집한 원문에 없으면 원문이 바뀐 것이다. 파일을 고칠 때까지 그 규칙으로 계속 판정하되 재검수 전으로 표시한다.</li>
 *     <li>이 서버에 아직 수집되지 않은 정책의 파일은 건너뛴다. 수집이 끝나면 다시 맞춘다.</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
class RuleSyncService {

    private final EligibilityRuleRepository ruleRepository;
    private final EligibilityQueryRepository queryRepository;
    private final PolicyRepository policyRepository;
    private final Clock clock;

    /** @return 판정에 쓰는 규칙이 바뀐 정책 ID */
    @Transactional
    public Set<Long> sync(Loaded loaded) {
        LocalDateTime now = LocalDateTime.now(clock);
        Set<Long> withFile = new HashSet<>();
        Set<Long> changed = new LinkedHashSet<>();
        int absent = 0;
        for (RuleFile file : loaded.files()) {
            Optional<Policy> policy = queryRepository.findCollectedPolicyId(file.source(), file.sourcePolicyId())
                    .flatMap(policyRepository::findById);
            if (policy.isEmpty()) {
                absent++;
            } else if (!withFile.add(policy.get().getId())) {
                log.warn("[ops-alert] 한 정책에 규칙 파일이 둘이라 나중 것을 쓰지 않았어요: {} {}", file.source(), file.sourcePolicyId());
            } else if (apply(file, policy.get(), now)) {
                changed.add(policy.get().getId());
            }
        }
        if (loaded.broken().isEmpty()) {
            for (Long policyId : ruleRepository.findPolicyIds(RuleStatus.APPROVED, EligibilityRule.RULE_FILE)) {
                if (!withFile.contains(policyId)) {
                    ruleRepository.findApproved(policyId).stream()
                            .filter(rule -> EligibilityRule.RULE_FILE.equals(rule.getReviewedBy()))
                            .forEach(EligibilityRule::retire);
                    changed.add(policyId);
                }
            }
        }
        log.info("Eligibility rule files: read={}, broken={}, policies not collected here={}, policies changed={}",
                loaded.files().size(), loaded.broken().size(), absent, changed.size());
        return changed;
    }

    private boolean apply(RuleFile file, Policy policy, LocalDateTime now) {
        List<EligibilityRule> wanted = file.toRules(policy.getId(), inSource(policy), now);
        List<EligibilityRule> current = ruleRepository.findApproved(policy.getId());
        boolean recheckChanged = false;
        if (contents(current).equals(contents(wanted))) {
            for (int i = 0; i < current.size(); i++) {
                if (current.get(i).isRecheckRequired() != wanted.get(i).isRecheckRequired()) {
                    current.get(i).markRecheck(wanted.get(i).isRecheckRequired());
                    recheckChanged = true;
                }
            }
            if (!recheckChanged) {
                return false;
            }
        } else {
            current.forEach(EligibilityRule::retire);
            wanted.forEach(ruleRepository::save);
        }
        wanted.stream().filter(EligibilityRule::isRecheckRequired).forEach(rule ->
                log.warn("[ops-alert] 규칙의 발췌가 지금 원문에 없어요. 원문과 다시 대조해 주세요: {} {} {}",
                        file.source(), file.sourcePolicyId(), rule.getConditionName()));
        return true;
    }

    /** 원문에 발췌가 있는지. 띄어쓰기와 줄바꿈만 다른 것은 같은 글로 본다. */
    private static Predicate<String> inSource(Policy policy) {
        List<String> texts = policy.sourceTexts().values().stream().map(RuleSyncService::squeeze).toList();
        return excerpt -> texts.stream().anyMatch(text -> text.contains(squeeze(excerpt)));
    }

    private static String squeeze(String text) {
        return text.replaceAll("\\s+", "");
    }

    /** 규칙의 내용(번호·상태·표시를 뺀 것). 순서는 그룹·정렬 순서대로다. */
    private static List<List<Object>> contents(List<EligibilityRule> rules) {
        List<List<Object>> contents = new ArrayList<>();
        for (EligibilityRule rule : rules) {
            contents.add(Arrays.asList(rule.getGroupNo(), rule.getGroupLogic(), rule.getSortOrder(), rule.getConditionName(),
                    rule.getConditionType(), rule.getProfileField(), rule.getRuleOperator(), rule.getRuleValue(), rule.getUnit(),
                    rule.getCriterionText(), rule.getSourceExcerpt(), rule.getSourceUrl(), rule.getRuleVersion(),
                    rule.getReviewedBy()));
        }
        return contents;
    }
}
