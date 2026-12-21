package com.example.benefit.domain.member.repository;

import com.example.benefit.domain.member.entity.WithdrawalFeedback;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WithdrawalFeedbackRepository extends JpaRepository<WithdrawalFeedback, Long> {
}
