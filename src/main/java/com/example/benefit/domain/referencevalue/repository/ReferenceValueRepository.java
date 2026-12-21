package com.example.benefit.domain.referencevalue.repository;

import com.example.benefit.domain.referencevalue.entity.ReferenceStatus;
import com.example.benefit.domain.referencevalue.entity.ReferenceType;
import com.example.benefit.domain.referencevalue.entity.ReferenceValue;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface ReferenceValueRepository extends JpaRepository<ReferenceValue, Long> {

    List<ReferenceValue> findByRefTypeAndStatus(ReferenceType refType, ReferenceStatus status);

    /** 유형만 읽는다. 엔티티를 영속성 컨텍스트에 올리지 않아, 뒤이은 잠금 조회가 최신 상태를 읽는다. */
    @Query("SELECT r.refType FROM ReferenceValue r WHERE r.id = :id")
    Optional<ReferenceType> findRefTypeById(@Param("id") Long id);

    /**
     * 같은 유형의 기준값을 모두 잠그고(SELECT ... FOR UPDATE) 읽는다. 승인을 유형별로 한 줄로 세워
     * 겹치는 두 초안이 동시에 활성화되지 않게 한다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM ReferenceValue r WHERE r.refType = :refType")
    List<ReferenceValue> lockAllByRefType(@Param("refType") ReferenceType refType);

    /** 초안일 때만 활성화한다. 바뀐 행 수(0이면 이미 초안이 아님). */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE ReferenceValue r
               SET r.status = :active, r.approvedBy = :approvedBy, r.approvedAt = :approvedAt
             WHERE r.id = :id AND r.status = :draft
            """)
    int changeStatus(@Param("id") Long id, @Param("draft") ReferenceStatus draft, @Param("active") ReferenceStatus active,
                     @Param("approvedBy") String approvedBy, @Param("approvedAt") LocalDateTime approvedAt);

    default int activate(Long id, String approvedBy, LocalDateTime approvedAt) {
        return changeStatus(id, ReferenceStatus.DRAFT, ReferenceStatus.ACTIVE, approvedBy, approvedAt);
    }
}
