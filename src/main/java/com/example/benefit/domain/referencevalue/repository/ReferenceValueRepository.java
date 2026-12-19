package com.example.benefit.domain.referencevalue.repository;

import com.example.benefit.domain.referencevalue.entity.ReferenceStatus;
import com.example.benefit.domain.referencevalue.entity.ReferenceType;
import com.example.benefit.domain.referencevalue.entity.ReferenceValue;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.data.repository.query.Param;

public interface ReferenceValueRepository extends ListCrudRepository<ReferenceValue, Long> {

    List<ReferenceValue> findByRefTypeAndStatus(ReferenceType refType, ReferenceStatus status);

    /**
     * 같은 유형의 기준값을 모두 잠그고 최신 상태로 읽는다. 승인을 유형별로 한 줄로 세워
     * 겹치는 두 초안이 동시에 활성화되지 않게 한다.
     */
    @Query("SELECT * FROM reference_values WHERE ref_type = :refType FOR UPDATE")
    List<ReferenceValue> lockAllByRefType(@Param("refType") String refType);

    @Modifying
    @Query("""
            UPDATE reference_values
               SET status = 'ACTIVE', approved_by = :approvedBy, approved_at = :approvedAt
             WHERE id = :id AND status = 'DRAFT'
            """)
    int activate(@Param("id") Long id, @Param("approvedBy") String approvedBy,
                 @Param("approvedAt") LocalDateTime approvedAt);
}
