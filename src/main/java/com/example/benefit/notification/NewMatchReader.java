package com.example.benefit.notification;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.domain.eligibility.entity.PolicyMatch;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.List;

/** 새 맞춤 정책 알림용 판정 결과(user_policy_match) 읽기 전용 조회. */
public interface NewMatchReader extends Repository<PolicyMatch, PolicyMatch.Key> {

    /** 판정 결과가 한 번이라도 있는 회원. */
    @Query("select distinct m.memberId from PolicyMatch m order by m.memberId")
    List<Long> findJudgedMemberIds();

    boolean existsByMemberId(Long memberId);

    @Query("select m.policyId from PolicyMatch m where m.memberId = :memberId and m.status = :status order by m.policyId")
    List<Long> findPolicyIds(@Param("memberId") Long memberId, @Param("status") MatchStatus status);
}
