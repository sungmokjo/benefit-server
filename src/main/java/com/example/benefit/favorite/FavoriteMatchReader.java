package com.example.benefit.favorite;

import com.example.benefit.domain.eligibility.entity.PolicyMatch;
import org.springframework.data.repository.Repository;

import java.util.Collection;
import java.util.List;

/** 관심 정책 카드에 붙일 판정 결과(user_policy_match) 읽기 전용 조회. 판정(ELG-01) 저장소는 읽기만 한다. */
public interface FavoriteMatchReader extends Repository<PolicyMatch, PolicyMatch.Key> {

    List<PolicyMatch> findByMemberIdAndPolicyIdIn(Long memberId, Collection<Long> policyIds);
}
