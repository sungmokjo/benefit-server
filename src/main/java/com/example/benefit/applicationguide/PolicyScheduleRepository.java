package com.example.benefit.applicationguide;

import java.util.List;
import org.springframework.data.repository.Repository;

public interface PolicyScheduleRepository extends Repository<PolicySchedule, Long> {

    List<PolicySchedule> findByPolicyIdOrderBySortOrderAscIdAsc(Long policyId);
}
