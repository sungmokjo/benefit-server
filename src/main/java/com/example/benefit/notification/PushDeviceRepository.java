package com.example.benefit.notification;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * 푸시 기기 리포지토리.
 */
public interface PushDeviceRepository extends JpaRepository<PushDeviceEntity, Long> {

    Optional<PushDeviceEntity> findByPushToken(String pushToken);

    List<PushDeviceEntity> findByMemberId(Long memberId);

    /** 로그아웃: 이 회원의 해당 기기 토큰 삭제. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from PushDeviceEntity d where d.memberId = :memberId and d.pushToken = :pushToken")
    int deleteByMemberIdAndPushToken(@Param("memberId") Long memberId, @Param("pushToken") String pushToken);

    /** 회원 탈퇴(API-026) 시 삭제. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from PushDeviceEntity d where d.memberId = :memberId")
    int deleteAllByMemberId(@Param("memberId") Long memberId);
}
