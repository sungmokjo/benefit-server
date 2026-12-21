package com.example.benefit.domain.auth.repository;

import com.example.benefit.domain.auth.entity.RefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update RefreshToken t set t.revokedAt = :now where t.memberId = :memberId and t.revokedAt is null")
    int revokeAllByMemberId(@Param("memberId") Long memberId, @Param("now") Instant now);

    /** 회원 탈퇴(API-026) 시 모든 Refresh 토큰 삭제. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from RefreshToken t where t.memberId = :memberId")
    int deleteAllByMemberId(@Param("memberId") Long memberId);
}
