package com.example.benefit.domain.eligibility.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.example.benefit.domain.eligibility.entity.EligibilityJob;
import com.example.benefit.domain.eligibility.repository.EligibilityJobRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;

/** 새 요청과 겹쳐 DB가 작업 가져오기를 되돌렸을 때(교착). 실제 교착은 MySQL에서만 나서 예외를 흉내 낸다. */
class EligibilityJobRunnerTest {

    private static final String JOB_ID = "jdg_20261217_a1b2c3d4e5f6";

    private final EligibilityJobService jobService = mock();
    private final EligibilityJobRepository jobRepository = mock();
    private final EligibilityJobRunner runner = new EligibilityJobRunner(
            jobService, jobRepository, mock(), mock(), mock(), mock(), mock(), Clock.systemUTC());

    @BeforeEach
    void queueJob() {
        given(jobRepository.findById(JOB_ID)).willReturn(Optional.of(
                EligibilityJob.queued(JOB_ID, 1L, "FOLLOW_UP_ANSWER", LocalDateTime.of(2026, 12, 17, 10, 0))));
    }

    @Test
    void 교착으로_되돌려지면_작업을_다시_가져온다() {
        given(jobService.claim(1L)).willThrow(new CannotAcquireLockException("Deadlock found")).willReturn(Optional.empty());

        runner.run(JOB_ID);

        verify(jobService, times(2)).claim(1L);
    }

    @Test
    void 세_번_모두_실패하면_그만두고_오류를_알린다() {
        given(jobService.claim(1L)).willThrow(new CannotAcquireLockException("Deadlock found"));

        assertThatThrownBy(() -> runner.run(JOB_ID)).isInstanceOf(CannotAcquireLockException.class);

        verify(jobService, times(3)).claim(1L);
    }
}
