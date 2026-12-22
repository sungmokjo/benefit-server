package com.example.benefit.notification;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface NotificationDispatchRepository extends JpaRepository<NotificationDispatchEntity, Long> {

    boolean existsByMemberIdAndDedupeKey(Long memberId, String dedupeKey);

    /** 회원의 기록 키 중 prefix로 시작하는 것. */
    @Query("select d.dedupeKey from NotificationDispatchEntity d where d.memberId = :memberId "
            + "and d.dedupeKey like concat(:prefix, '%')")
    List<String> findKeysByMemberIdAndPrefix(@Param("memberId") Long memberId, @Param("prefix") String prefix);

    @Modifying
    @Query("delete from NotificationDispatchEntity d where d.memberId = :memberId")
    int deleteAllByMemberId(@Param("memberId") Long memberId);
}
