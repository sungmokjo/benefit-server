package com.example.benefit.domain.member.repository;

import com.example.benefit.domain.member.entity.WithdrawalLog;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WithdrawalLogRepository extends JpaRepository<WithdrawalLog, Long> {
}
