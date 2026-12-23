package com.example.benefit.favorite;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface FavoriteRepository extends JpaRepository<FavoriteEntity, Long> {

    Optional<FavoriteEntity> findByMemberIdAndPolicyId(Long memberId, Long policyId);

    List<FavoriteEntity> findByMemberId(Long memberId);

    long countByMemberId(Long memberId);

    /** 관심 정책이 있는 회원. */
    @Query("select distinct f.memberId from FavoriteEntity f order by f.memberId")
    List<Long> findMemberIds();

    /** 회원의 관심 정책 ID, 저장한 순서대로. */
    @Query("select f.policyId from FavoriteEntity f where f.memberId = :memberId order by f.savedAt, f.id")
    List<Long> findAllPolicyIds(@Param("memberId") Long memberId);

    @Query("select f.policyId from FavoriteEntity f where f.memberId = :memberId and f.policyId in :policyIds")
    List<Long> findPolicyIds(@Param("memberId") Long memberId, @Param("policyIds") Collection<Long> policyIds);

    @Modifying
    @Query("delete from FavoriteEntity f where f.memberId = :memberId and f.policyId = :policyId")
    int deleteByMemberIdAndPolicyId(@Param("memberId") Long memberId, @Param("policyId") Long policyId);

    @Modifying
    @Query("delete from FavoriteEntity f where f.memberId = :memberId")
    int deleteAllByMemberId(@Param("memberId") Long memberId);
}
