package com.example.benefit.domain.eligibility.service;

import com.example.benefit.domain.eligibility.entity.EligibilityRule;
import com.example.benefit.domain.eligibility.entity.RuleStatus;
import com.example.benefit.domain.eligibility.repository.EligibilityQueryRepository;
import com.example.benefit.domain.eligibility.repository.EligibilityQueryRepository.SourceKey;
import com.example.benefit.domain.eligibility.repository.EligibilityRuleRepository;
import com.example.benefit.domain.eligibility.service.RuleFiles.Loaded;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;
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

    /** 한 번에 읽고 맞출 정책 수. */
    private static final int CHUNK_SIZE = 200;
    /** 띄어쓰기. 원문에는 일반 공백이 아닌 띄어쓰기(U+00A0 등)도 섞여 있다. */
    private static final Pattern SPACES = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);

    private final EligibilityRuleRepository ruleRepository;
    private final EligibilityQueryRepository queryRepository;
    private final PolicyRepository policyRepository;
    private final EntityManager entityManager;
    private final Clock clock;

    /** @return 판정에 쓰는 규칙이 바뀐 정책 ID */
    @Transactional
    public Set<Long> sync(Loaded loaded) {
        LocalDateTime now = LocalDateTime.now(clock);
        Map<SourceKey, Long> collected = queryRepository.findCollectedPolicyIds();
        Map<Long, RuleFile> files = new LinkedHashMap<>();
        int absent = 0;
        for (RuleFile file : loaded.files()) {
            Long policyId = collected.get(new SourceKey(file.source(), file.sourcePolicyId()));
            if (policyId == null) {
                absent++;
            } else if (files.putIfAbsent(policyId, file) != null) {
                log.warn("[ops-alert] 한 정책에 규칙이 둘이라 나중 것을 쓰지 않았어요: {} {}", file.source(), file.sourcePolicyId());
            }
        }
        Set<Long> changed = new LinkedHashSet<>();
        for (List<Long> policyIds : chunks(files.keySet())) {
            Map<Long, List<EligibilityRule>> current = ruleRepository.findApproved(policyIds);
            for (Policy policy : policyRepository.findByIdIn(policyIds)) {
                if (apply(files.get(policy.getId()), policy, current.getOrDefault(policy.getId(), List.of()), now)) {
                    changed.add(policy.getId());
                }
            }
            // 묶음마다 비워, 정책이 많아도 한 묶음의 원문만 메모리에 둔다
            entityManager.flush();
            entityManager.clear();
        }
        if (loaded.broken().isEmpty()) {
            List<Long> withoutFile = ruleRepository.findPolicyIds(RuleStatus.APPROVED, EligibilityRule.RULE_FILE).stream()
                    .filter(policyId -> !files.containsKey(policyId)).toList();
            for (List<Long> policyIds : chunks(withoutFile)) {
                ruleRepository.findApproved(policyIds).values().stream().flatMap(List::stream)
                        .filter(rule -> EligibilityRule.RULE_FILE.equals(rule.getReviewedBy()))
                        .forEach(EligibilityRule::retire);
                changed.addAll(policyIds);
            }
        }
        log.info("Eligibility rule files: policies read={}, broken files={}, policies not collected here={}, policies changed={}",
                loaded.files().size(), loaded.broken().size(), absent, changed.size());
        return changed;
    }

    static List<List<Long>> chunks(Collection<Long> policyIds) {
        List<Long> all = List.copyOf(policyIds);
        List<List<Long>> chunks = new ArrayList<>();
        for (int from = 0; from < all.size(); from += CHUNK_SIZE) {
            chunks.add(all.subList(from, Math.min(from + CHUNK_SIZE, all.size())));
        }
        return chunks;
    }

    private boolean apply(RuleFile file, Policy policy, List<EligibilityRule> current, LocalDateTime now) {
        List<EligibilityRule> wanted = file.toRules(policy.getId(), inSource(policy), now);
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
        return SPACES.matcher(text).replaceAll("");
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
