package com.example.benefit.notification;

import com.example.benefit.common.enums.NotificationType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Collection;

/**
 * 알림함 리포지토리.
 */
public interface NotificationRepository extends JpaRepository<NotificationEntity, Long> {

    /** 알림함 목록. type이 null이면 전체, unreadOnly면 안 읽은 것만. 정렬은 Pageable. */
    @Query("select n from NotificationEntity n where n.memberId = :memberId "
            + "and (:type is null or n.type = :type) "
            + "and (:unreadOnly = false or n.readAt is null)")
    Page<NotificationEntity> search(@Param("memberId") Long memberId,
                                    @Param("type") NotificationType type,
                                    @Param("unreadOnly") boolean unreadOnly,
                                    Pageable pageable);

    long countByMemberIdAndReadAtIsNull(Long memberId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update NotificationEntity n set n.readAt = :now "
            + "where n.memberId = :memberId and n.readAt is null and n.id in :ids")
    int markRead(@Param("memberId") Long memberId, @Param("ids") Collection<Long> ids, @Param("now") OffsetDateTime now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update NotificationEntity n set n.readAt = :now where n.memberId = :memberId and n.readAt is null")
    int markAllRead(@Param("memberId") Long memberId, @Param("now") OffsetDateTime now);

    /** 회원 탈퇴(API-026) 시 삭제. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from NotificationEntity n where n.memberId = :memberId")
    int deleteAllByMemberId(@Param("memberId") Long memberId);
}
