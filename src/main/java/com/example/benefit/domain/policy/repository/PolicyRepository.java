package com.example.benefit.domain.policy.repository;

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

    /**
     * API-036 키워드·유형·분야·지역 검색. keyword는 공백을 지우고 소문자로 바꾼 뒤 {@code %...%}로 감싸 넘긴다.
     * 컬럼 쪽도 공백·줄바꿈·탭을 지우고 소문자화해 비교하므로 "청년 월세"로 "청년월세"·"청년\n월세"가 잡힌다
     * (수집이 원문 줄바꿈을 남기기 때문).
     * anyCategory가 true면 categories를 보지 않는다.
     * 지역은 서비스에서 세 값으로 풀어 넘긴다: region(null이면 미적용. 구면 그 구가 있는 시), regionLike(하위 포함 {@code 코드%}),
     * regionParent(상위 시·도 2자리). 대상 지역 전체(region_codes)가 있으면 그것을, 없으면 region_code를 본다.
     * 전국(둘 다 NULL)은 항상 포함한다.
     * 정렬·페이지는 서비스에서 처리하므로 여기서는 조건에 맞는 전체를 반환한다.
     */
    @Query("""
            select p from Policy p
            where (:policyType is null or p.policyType = :policyType)
              and (:anyCategory = true or p.category in :categories)
              and (:keyword is null
                   or replace(replace(replace(replace(lower(p.name), ' ', ''), '\n', ''), '\r', ''), '\t', '')           like :keyword escape '!'
                   or replace(replace(replace(replace(lower(p.organization), ' ', ''), '\n', ''), '\r', ''), '\t', '')   like :keyword escape '!'
                   or replace(replace(replace(replace(lower(p.supportContent), ' ', ''), '\n', ''), '\r', ''), '\t', '') like :keyword escape '!'
                   or replace(replace(replace(replace(lower(p.targetText), ' ', ''), '\n', ''), '\r', ''), '\t', '')     like :keyword escape '!')
              and (:region is null
                   or (p.regionCodes is null and (p.regionCode is null
                        or p.regionCode like :regionLike
                        or p.regionCode in (:region, :regionParent)))
                   or concat(',', p.regionCodes) like concat('%,', :regionLike)
                   or concat(',', p.regionCodes, ',') like concat('%,', :region, ',%')
                   or concat(',', p.regionCodes, ',') like concat('%,', :regionParent, ',%'))
            """)
    List<Policy> search(@Param("keyword") String keyword, @Param("policyType") PolicyType policyType,
                        @Param("anyCategory") boolean anyCategory,
                        @Param("categories") Collection<Category> categories,
                        @Param("region") String region, @Param("regionLike") String regionLike,
                        @Param("regionParent") String regionParent);

    @Query("""
            select count(p) from Policy p
            where (:policyType is null or p.policyType = :policyType)
              and (:anyCategory = true or p.category in :categories)
              and (:keyword is null
                   or replace(replace(replace(replace(lower(p.name), ' ', ''), '\n', ''), '\r', ''), '\t', '')           like :keyword escape '!'
                   or replace(replace(replace(replace(lower(p.organization), ' ', ''), '\n', ''), '\r', ''), '\t', '')   like :keyword escape '!'
                   or replace(replace(replace(replace(lower(p.supportContent), ' ', ''), '\n', ''), '\r', ''), '\t', '') like :keyword escape '!'
                   or replace(replace(replace(replace(lower(p.targetText), ' ', ''), '\n', ''), '\r', ''), '\t', '')     like :keyword escape '!')
              and (:region is null
                   or (p.regionCodes is null and (p.regionCode is null
                        or p.regionCode like :regionLike
                        or p.regionCode in (:region, :regionParent)))
                   or concat(',', p.regionCodes) like concat('%,', :regionLike)
                   or concat(',', p.regionCodes, ',') like concat('%,', :region, ',%')
                   or concat(',', p.regionCodes, ',') like concat('%,', :regionParent, ',%'))
            """)
    long countSearch(@Param("keyword") String keyword, @Param("policyType") PolicyType policyType,
                     @Param("anyCategory") boolean anyCategory,
                        @Param("categories") Collection<Category> categories,
                     @Param("region") String region, @Param("regionLike") String regionLike,
                     @Param("regionParent") String regionParent);

    /** 신청을 받고 있고 마감이 until보다 앞인 정책. 오늘 자정으로 저장된 마감은 오늘 끝까지다({@code ApplyEnd}). 마감 빠른 순, 전국 정책 먼저. */
    @Query("""
            select p from Policy p
            where p.applyAlwaysOpen = false and (p.applyStartAt is null or p.applyStartAt <= :now)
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
}
