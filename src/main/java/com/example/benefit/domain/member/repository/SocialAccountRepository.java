package com.example.benefit.domain.member.repository;

import com.example.benefit.domain.member.entity.SocialAccount;
import com.example.benefit.domain.member.entity.SocialProvider;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SocialAccountRepository extends JpaRepository<SocialAccount, Long> {

    Optional<SocialAccount> findByProviderAndProviderUserId(SocialProvider provider, String providerUserId);

    Optional<SocialAccount> findByMemberIdAndProvider(Long memberId, SocialProvider provider);

    List<SocialAccount> findAllByMemberIdOrderByCreatedAtAsc(Long memberId);

    long countByMemberId(Long memberId);
}
