package com.example.benefit.schedule;

import com.example.benefit.application.ApplicationEntity;
import com.example.benefit.common.enums.ApplicationStatus;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

/** 캘린더용 신청 이력 읽기 전용 조회 (신청 이력 테이블은 MY-01 담당 — 여기서는 읽기만). */
public interface ScheduleApplicationReader extends Repository<ApplicationEntity, Long> {

    @Query("select distinct a.policyId from ApplicationEntity a where a.memberId = :memberId and a.status in :statuses")
    List<Long> findPolicyIds(@Param("memberId") Long memberId, @Param("statuses") Collection<ApplicationStatus> statuses);
}
