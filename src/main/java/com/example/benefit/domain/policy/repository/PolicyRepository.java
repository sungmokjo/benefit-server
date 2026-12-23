package com.example.benefit.domain.policy.repository;

import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.common.enums.PolicyType;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface PolicyRepository extends Repository<Policy, Long> {

    Optional<Policy> findById(Long id);

    boolean existsById(Long id);

    List<Policy> findByIdIn(Collection<Long> ids);

    List<Policy> findAll();

    /**
     * API-036 키워드·유형·지역 검색. keyword는 공백을 지우고 소문자로 바꾼 뒤 {@code %...%}로 감싸 넘긴다
     * (컬럼 쪽도 공백 제거·소문자화해 비교하므로 "청년 월세"로 "청년월세"가 잡힌다).
     * 지역은 서비스에서 세 값으로 풀어 넘긴다: region(원본, null 판정용), regionLike(하위 포함 {@code 코드%}),
     * regionParent(상위 시·도 2자리). 전국(region_code NULL)은 항상 포함한다.
     * 정렬·페이지는 서비스에서 처리하므로 여기서는 조건에 맞는 전체를 반환한다.
     */
    @Query("""
            select p from Policy p
            where (:policyType is null or p.policyType = :policyType)
              and (:keyword is null
                   or replace(lower(p.name), ' ', '')            like :keyword escape '!'
                   or replace(lower(p.organization), ' ', '')    like :keyword escape '!'
                   or replace(lower(p.supportContent), ' ', '')  like :keyword escape '!'
                   or replace(lower(p.targetText), ' ', '')      like :keyword escape '!')
              and (:region is null
                   or p.regionCode is null
                   or p.regionCode like :regionLike
                   or p.regionCode = :regionParent)
            """)
    List<Policy> search(@Param("keyword") String keyword, @Param("policyType") PolicyType policyType,
                        @Param("region") String region, @Param("regionLike") String regionLike,
                        @Param("regionParent") String regionParent);

    @Query("""
            select count(p) from Policy p
            where (:policyType is null or p.policyType = :policyType)
              and (:keyword is null
                   or replace(lower(p.name), ' ', '')            like :keyword escape '!'
                   or replace(lower(p.organization), ' ', '')    like :keyword escape '!'
                   or replace(lower(p.supportContent), ' ', '')  like :keyword escape '!'
                   or replace(lower(p.targetText), ' ', '')      like :keyword escape '!')
              and (:region is null
                   or p.regionCode is null
                   or p.regionCode like :regionLike
                   or p.regionCode = :regionParent)
            """)
    long countSearch(@Param("keyword") String keyword, @Param("policyType") PolicyType policyType,
                     @Param("region") String region, @Param("regionLike") String regionLike,
                     @Param("regionParent") String regionParent);

    default Policy getById(Long id) {
        return findById(id).orElseThrow(() -> new ApiException(ErrorCode.POLICY_NOT_FOUND));
    }

    default void verifyExists(Long id) {
        if (!existsById(id)) {
            throw new ApiException(ErrorCode.POLICY_NOT_FOUND);
        }
    }
}
