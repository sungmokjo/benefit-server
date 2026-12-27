package com.example.benefit.domain.member.repository;

import com.example.benefit.domain.member.entity.Member;
import com.example.benefit.domain.member.entity.MemberStatus;
import com.example.benefit.domain.member.entity.SocialProvider;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

public interface MemberRepository extends JpaRepository<Member, Long> {

    Optional<Member> findByProviderAndProviderId(SocialProvider provider, String providerId);

    boolean existsByProviderAndProviderId(SocialProvider provider, String providerId);

    boolean existsByIdAndStatus(Long id, MemberStatus status);

    /**
     * 같은 회원의 저장 요청이 겹치면 차례로 처리하도록 회원 행을 트랜잭션이 끝날 때까지 잠근다.
     * '없으면 만들고 있으면 고치는' 저장이 겹치면 둘 다 없는 줄 알고 만들어, 하나만 저장되고 나머지는 중복 키 오류가 난다.
     *
     * <p>트랜잭션에서 맨 먼저 부른다. MySQL은 처음 조회한 때의 데이터를 계속 보여 줘서, 다른 것을 먼저 조회하면
     * 기다리는 동안 앞 요청이 저장한 값이 보이지 않는다.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    @Query(value = "SELECT id FROM members WHERE id = :memberId FOR UPDATE", nativeQuery = true)
    Optional<Long> lock(@Param("memberId") Long memberId);
}
