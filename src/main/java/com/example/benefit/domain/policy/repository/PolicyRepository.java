package com.example.benefit.domain.policy.repository;

import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.collection.service.PolicyDuplicates;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.common.enums.Category;
import com.example.benefit.common.enums.PolicyType;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface PolicyRepository extends Repository<Policy, Long> {

    Optional<Policy> findById(Long id);

    boolean existsById(Long id);

    List<Policy> findByIdIn(Collection<Long> ids);

    List<Policy> findAll();

    /** 모든 정책의 검색용 값(API-036, API-116). 검색에 쓰지 않는 원문은 길어서 읽지 않는다. */
    @Query("""
            select new com.example.benefit.domain.policy.repository.PolicyRepository$SearchRow(
                       p.id, p.name, p.organization, p.policyType, p.category, p.regionCode, p.regionCodes,
                       p.applyEndAt, p.applyAlwaysOpen, p.createdAt, p.supportContent, p.targetText, p.duplicateOf)
              from Policy p
            """)
    List<SearchRow> findSearchRows();

    /** 수집한 모든 정책의 같은 정책 찾기용 값과 지금 적힌 대표. */
    @Query("""
            select new com.example.benefit.domain.policy.repository.PolicyRepository$DuplicateRow(
                       p.id, p.source, p.name, p.organization, p.regionCode, p.applyStartAt, p.applyEndAt, p.applyAlwaysOpen,
                       p.applyPeriodText, p.sourceModifiedAt, p.duplicateOf)
              from Policy p where p.source is not null order by p.id
            """)
    List<DuplicateRow> findDuplicateRows();

    /** 신청을 받고 있고 마감이 until보다 앞인 정책. 오늘 자정으로 저장된 마감은 오늘 끝까지다({@code ApplyEnd}). 마감 빠른 순, 전국 정책 먼저. */
    @Query("""
            select p from Policy p
            where p.duplicateOf is null and p.applyAlwaysOpen = false and (p.applyStartAt is null or p.applyStartAt <= :now)
              and (p.applyEndAt >= :now or p.applyEndAt = :today) and p.applyEndAt < :until
            order by cast(p.applyEndAt as LocalDate), case when p.regionCode is null then 0 else 1 end, p.id desc
            """)
    List<Policy> findClosing(@Param("now") LocalDateTime now, @Param("today") LocalDateTime today,
                             @Param("until") LocalDateTime until, Limit limit);

    default Policy getById(Long id) {
        return findById(id).orElseThrow(() -> new ApiException(ErrorCode.POLICY_NOT_FOUND));
    }

    default void verifyExists(Long id) {
        if (!existsById(id)) {
            throw new ApiException(ErrorCode.POLICY_NOT_FOUND);
        }
    }

    record DuplicateRow(PolicyDuplicates.Row policy, Long duplicateOf) {
        public DuplicateRow(Long id, CollectionSource source, String name, String organization, String regionCode,
                            LocalDateTime applyStartAt, LocalDateTime applyEndAt, boolean applyAlwaysOpen,
                            String applyPeriodText, LocalDateTime sourceModifiedAt, Long duplicateOf) {
            this(new PolicyDuplicates.Row(id, source, name, organization, regionCode, applyStartAt, applyEndAt, applyAlwaysOpen,
                    applyPeriodText, sourceModifiedAt), duplicateOf);
        }
    }

    /** @param duplicateOf 대표 정책 ID. null이면 목록에 보이는 정책 */
    record SearchRow(Long id, String name, String organization, PolicyType policyType, Category category,
                     String regionCode, String regionCodes, LocalDateTime applyEndAt, boolean applyAlwaysOpen,
                     LocalDateTime createdAt, String supportContent, String targetText, Long duplicateOf) {
    }
}
