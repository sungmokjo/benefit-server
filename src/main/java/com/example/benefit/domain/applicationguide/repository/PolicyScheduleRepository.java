package com.example.benefit.domain.applicationguide.repository;

import com.example.benefit.domain.applicationguide.entity.PolicySchedule;
import java.util.List;
import org.springframework.data.repository.Repository;

public interface PolicyScheduleRepository extends Repository<PolicySchedule, Long> {

    List<PolicySchedule> findByPolicyIdOrderBySortOrderAscIdAsc(Long policyId);
}
