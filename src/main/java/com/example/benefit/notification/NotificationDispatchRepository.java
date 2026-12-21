package com.example.benefit.notification;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationDispatchRepository extends JpaRepository<NotificationDispatchEntity, Long> {

    boolean existsByMemberIdAndDedupeKey(Long memberId, String dedupeKey);

    @Modifying
    @Query("delete from NotificationDispatchEntity d where d.memberId = :memberId")
    int deleteAllByMemberId(@Param("memberId") Long memberId);
}
