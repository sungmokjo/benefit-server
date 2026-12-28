package com.example.benefit.domain.memberpolicy.service;

import com.example.benefit.application.ApplicationEntity;
import com.example.benefit.common.enums.ApplicationStatus;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** 신청 이력(MY-01)에서 정책 ID·상태만 읽는다(읽기 전용). */
public interface MemberApplicationStatusReader extends Repository<ApplicationEntity, Long> {

    /** 신청 중(APPLYING)으로 보는 신청 상태. */
    Set<ApplicationStatus> APPLYING =
            EnumSet.of(ApplicationStatus.PREPARING, ApplicationStatus.APPLIED, ApplicationStatus.UNDER_REVIEW);

    /** 수령 중(RECEIVING)으로 보는 신청 상태. */
    Set<ApplicationStatus> RECEIVING = EnumSet.of(ApplicationStatus.SELECTED, ApplicationStatus.PAID);

    /** 이 상태의 신청을 받고 있거나 신청한 정책으로 보는지. 미선정·취소 등은 아니다. */
    static boolean isTracked(ApplicationStatus status) {
        return APPLYING.contains(status) || RECEIVING.contains(status);
    }

    interface PolicyStatus {
        Long getPolicyId();

        ApplicationStatus getStatus();
    }

    List<PolicyStatus> findByMemberIdOrderByIdAsc(Long memberId);

    /** 주어진 상태의 신청 이력이 있는 회원. */
    @Query("select distinct a.memberId from ApplicationEntity a where a.status in :statuses order by a.memberId")
    List<Long> findMemberIds(@Param("statuses") Collection<ApplicationStatus> statuses);
}
