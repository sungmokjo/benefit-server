package com.example.benefit.domain.eligibility.repository;

import com.example.benefit.common.time.KoreanTime;
import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.collection.entity.SourceStatus;
import com.example.benefit.domain.comparison.entity.RelationStatus;
import com.example.benefit.domain.comparison.entity.RelationType;
import com.example.benefit.domain.comparison.service.DuplicateLimits;
import com.example.benefit.domain.consent.entity.ConsentType;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Repository;

/**
 * 판정에 필요한 다른 기능의 데이터(정책 목록·관계·수정일, 수집 상태, 상황 입력·동의 변경 시각) 조회.
 * 여러 기능의 엔티티를 가로질러 읽기만 하므로 Spring Data 리포지토리 대신 JPQL로 조회한다.
 */
@Slf4j
@Repository
@RequiredArgsConstructor
public class EligibilityQueryRepository {

    private static final List<RelationType> RESTRICTED_TYPES =
            List.of(RelationType.NOT_ALLOWED, RelationType.AMOUNT_REDUCED, RelationType.CONDITIONAL, RelationType.NEEDS_CHECK);
    private static final List<RelationStatus> VISIBLE_STATUSES = List.of(RelationStatus.ACTIVE, RelationStatus.RECHECK_REQUIRED);
    private static final List<SourceStatus> NOT_FRESH_STATUSES = List.of(SourceStatus.STALE, SourceStatus.STOPPED);

    private static final Map<String, CollectionSource> SOURCES = Stream.of(CollectionSource.values())
            .collect(Collectors.toUnmodifiableMap(CollectionSource::name, Function.identity()));

    private final EntityManager entityManager;

    /**
     * 주어진 정책들과 중복 수혜 제한 관계(불가·차감·조건부·확인 필요)로 묶인 상대 정책 ID.
     * 사용자에게 보여도 되는(ACTIVE·RECHECK_REQUIRED) 관계만 본다(DUP-01).
     */
    public Set<Long> findRestrictedPartners(Collection<Long> policyIds) {
        if (policyIds.isEmpty()) {
            return Set.of();
        }
        Set<Long> partners = new HashSet<>();
        entityManager.createQuery("""
                        SELECT r.policyAId, r.policyBId FROM PolicyRelation r
                         WHERE (r.policyAId IN :ids OR r.policyBId IN :ids)
                           AND r.relationType IN :restricted AND r.relationStatus IN :visible
                        """, Object[].class)
                .setParameter("ids", policyIds)
                .setParameter("restricted", RESTRICTED_TYPES)
                .setParameter("visible", VISIBLE_STATUSES)
                .getResultList()
                .forEach(pair -> {
                    Long a = (Long) pair[0];
                    Long b = (Long) pair[1];
                    if (policyIds.contains(a)) {
                        partners.add(b);
                    }
                    if (policyIds.contains(b)) {
                        partners.add(a);
                    }
                });
        return partners;
    }

    /** 주어진 정책이 들어 있는, 함께 받을 수 있다고 등록된 관계. 사용자에게 보여도 되는 관계만 본다. */
    public Set<DuplicateLimits.Pair> findAllowedPairs(Collection<Long> policyIds) {
        if (policyIds.isEmpty()) {
            return Set.of();
        }
        return entityManager.createQuery("""
                        SELECT r.policyAId, r.policyBId FROM PolicyRelation r
                         WHERE (r.policyAId IN :ids OR r.policyBId IN :ids)
                           AND r.relationType = :allowed AND r.relationStatus IN :visible
                        """, Object[].class)
                .setParameter("ids", policyIds)
                .setParameter("allowed", RelationType.ALLOWED)
                .setParameter("visible", VISIBLE_STATUSES)
                .getResultList().stream()
                .map(pair -> new DuplicateLimits.Pair((Long) pair[0], (Long) pair[1]))
                .collect(Collectors.toSet());
    }

    /** 수집 실패(STALE)·중단(STOPPED)으로 정보가 최신이 아닐 수 있는 원천. */
    public List<StaleSourceRow> findStaleSources() {
        return entityManager.createQuery("""
                        SELECT s.source, s.lastSuccessAt FROM CollectionSourceState s
                         WHERE s.sourceStatus IN :statuses
                         ORDER BY s.source
                        """, Object[].class)
                .setParameter("statuses", NOT_FRESH_STATUSES)
                .getResultList()
                .stream()
                .map(row -> new StaleSourceRow(((CollectionSource) row[0]).name(), (LocalDateTime) row[1]))
                .toList();
    }

    public List<Long> findPolicyIds() {
        return entityManager.createQuery("SELECT p.id FROM Policy p ORDER BY p.id", Long.class).getResultList();
    }

    /**
     * 원천이 붙인 정책 ID로 찾는 정책 ID. 다른 원천의 같은 정책에 합쳐졌으면 그 정책이다. 아직 수집하지 않은 정책은 없다.
     * 합쳐진 기록에 모르는 원천이 있으면 그 줄만 건너뛴다(한 줄 때문에 규칙 반영이 모두 멈추지 않게).
     */
    public Map<SourceKey, Long> findCollectedPolicyIds() {
        Map<SourceKey, Long> policyIds = new HashMap<>();
        Map<String, Integer> unknownSources = new TreeMap<>();
        for (Object row : entityManager.createNativeQuery("SELECT source, source_policy_id, policy_id FROM policy_merged_sources")
                .getResultList()) {
            Object[] merged = (Object[]) row;
            CollectionSource source = SOURCES.get((String) merged[0]);
            if (source == null) {
                unknownSources.merge((String) merged[0], 1, Integer::sum);
                continue;
            }
            policyIds.put(new SourceKey(source, (String) merged[1]), ((Number) merged[2]).longValue());
        }
        if (!unknownSources.isEmpty()) {
            log.warn("policy_merged_sources에 모르는 원천이 있어 건너뜁니다: {}", unknownSources);
        }
        entityManager.createQuery(
                        "SELECT p.source, p.sourcePolicyId, p.id FROM Policy p WHERE p.sourcePolicyId IS NOT NULL", Object[].class)
                .getResultStream()
                .forEach(row -> policyIds.put(new SourceKey((CollectionSource) row[0], (String) row[1]), (Long) row[2]));
        return policyIds;
    }

    /** 판정에 쓰는 입력(상황 입력 답, 민감정보 동의)이 마지막으로 바뀐 시각(한국 시간). 입력한 적이 없으면 empty. */
    public Optional<LocalDateTime> findInputChangedAt(Long memberId) {
        LocalDateTime answered = entityManager.createQuery(
                        "SELECT MAX(a.updatedAt) FROM MemberOnboardingAnswerEntity a WHERE a.memberId = :memberId",
                        OffsetDateTime.class)
                .setParameter("memberId", memberId)
                .getResultStream()
                .filter(Objects::nonNull)
                .map(time -> time.atZoneSameInstant(KoreanTime.ZONE).toLocalDateTime())
                .findFirst()
                .orElse(null);
        LocalDateTime consented = entityManager.createQuery(
                        "SELECT MAX(c.createdAt) FROM Consent c WHERE c.memberId = :memberId AND c.consentType = :type",
                        LocalDateTime.class)
                .setParameter("memberId", memberId)
                .setParameter("type", ConsentType.SENSITIVE)
                .getSingleResult();
        return Stream.of(answered, consented).filter(Objects::nonNull).max(Comparator.naturalOrder());
    }

    public Optional<LocalDate> findPolicyUpdatedAt(Long policyId) {
        return entityManager.createQuery("SELECT p.updatedAt FROM Policy p WHERE p.id = :policyId", LocalDateTime.class)
                .setParameter("policyId", policyId)
                .getResultStream()
                .findFirst()
                .map(LocalDateTime::toLocalDate);
    }

    /** 원천과 원천이 붙인 정책 ID. */
    public record SourceKey(CollectionSource source, String sourcePolicyId) {
    }

    public record StaleSourceRow(String source, LocalDateTime lastSuccessAt) {
    }
}
