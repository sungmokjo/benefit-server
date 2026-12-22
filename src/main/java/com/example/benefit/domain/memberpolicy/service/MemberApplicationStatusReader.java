package com.example.benefit.domain.memberpolicy.service;

import com.example.benefit.application.ApplicationEntity;
import com.example.benefit.common.enums.ApplicationStatus;
import org.springframework.data.repository.Repository;

import java.util.List;

/** 신청 이력(MY-01)에서 정책 ID·상태만 읽는다(읽기 전용). */
public interface MemberApplicationStatusReader extends Repository<ApplicationEntity, Long> {

    interface PolicyStatus {
        Long getPolicyId();

        ApplicationStatus getStatus();
    }

    List<PolicyStatus> findByMemberIdOrderByIdAsc(Long memberId);
}
