package com.example.benefit.domain.notice.repository;

import com.example.benefit.domain.notice.entity.AdminNotice;
import com.example.benefit.domain.notice.entity.NoticeCategory;
import com.example.benefit.domain.notice.entity.NoticeStatus;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AdminNoticeRepository extends JpaRepository<AdminNotice, Long> {

    /** 조건이 null이면 걸지 않는다. */
    @Query("""
            SELECT n FROM AdminNotice n
             WHERE n.deletedAt IS NULL
               AND (:status IS NULL OR n.status = :status)
               AND (:category IS NULL OR n.category = :category)
               AND (:pinned IS NULL OR n.pinned = :pinned)
               AND (:keyword IS NULL OR LOCATE(:keyword, n.title) > 0)
            """)
    Page<AdminNotice> search(@Param("status") NoticeStatus status, @Param("category") NoticeCategory category,
                             @Param("pinned") Boolean pinned, @Param("keyword") String keyword, Pageable pageable);

    Optional<AdminNotice> findByIdAndDeletedAtIsNull(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT n FROM AdminNotice n WHERE n.id = :id AND n.deletedAt IS NULL")
    Optional<AdminNotice> findForUpdate(@Param("id") Long id);

    /** 고정하는 요청을 한 번에 하나씩 처리하게 한다. 앞 요청이 저장한 것을 볼 수 있게 트랜잭션에서 가장 먼저 부른다. */
    @Query(value = "SELECT id FROM notice_pin_lock WHERE id = 1 FOR UPDATE", nativeQuery = true)
    int lockPinning();

    @Query("SELECT COUNT(n) FROM AdminNotice n WHERE n.pinned = TRUE AND n.deletedAt IS NULL")
    long countPinned();

    /** 삭제한 공지도 찾는다. 같은 등록 요청을 다시 보냈을 때 또 만들지 않기 위해서다. */
    Optional<AdminNotice> findByCreatedByAndIdempotencyKey(String createdBy, String idempotencyKey);

    @Query("""
            SELECT n.id FROM AdminNotice n
             WHERE n.status = com.example.benefit.domain.notice.entity.NoticeStatus.SCHEDULED
               AND n.deletedAt IS NULL AND n.scheduledAt <= :now
             ORDER BY n.scheduledAt, n.id
            """)
    List<Long> findDueIds(@Param("now") OffsetDateTime now);
}
