package com.example.benefit.domain.eligibility.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.example.benefit.domain.eligibility.entity.EligibilityJob;
import com.example.benefit.domain.eligibility.entity.JobStatus;
import com.example.benefit.domain.eligibility.repository.EligibilityJobRepository;
import com.example.benefit.domain.eligibility.repository.EligibilityQueryRepository;
import jakarta.persistence.OptimisticLockException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.support.TransactionTemplate;

/** 다른 요청과 겹쳐 DB가 되돌렸을 때(교착, 판정 중 결과 삭제). 실제로는 MySQL에서만 나서 예외를 흉내 낸다. */
@ExtendWith(OutputCaptureExtension.class)
class EligibilityJobRunnerTest {

    private static final String JOB_ID = "jdg_20261217_a1b2c3d4e5f6";

    private final EligibilityJobService jobService = mock();
    private final EligibilityJobRepository jobRepository = mock();
    private final EligibilityQueryRepository queryRepository = mock();
    private final TransactionTemplate transactionTemplate = mock();
    private final EligibilityJobRunner runner = new EligibilityJobRunner(
            jobService, jobRepository, queryRepository, mock(), mock(), mock(), transactionTemplate, Clock.systemUTC());

    @BeforeEach
    void queueJob() {
        given(jobRepository.findById(JOB_ID)).willReturn(Optional.of(job()));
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

    @Test
    void 판정하는_동안_작업이_지워져_저장이_실패하면_오류로_남기지_않는다(CapturedOutput output) {
        saveFails();
        given(jobRepository.findById(JOB_ID)).willReturn(Optional.of(job())).willReturn(Optional.empty());

        runner.run(JOB_ID);

        assertThat(output).contains(JOB_ID + " stopped: the job is gone").doesNotContain("failed after");
    }

    @Test
    void 작업이_남아_있는데_저장이_실패하면_오류로_남긴다(CapturedOutput output) {
        saveFails();

        runner.run(JOB_ID);

        assertThat(output).contains(JOB_ID + " failed after 0 policies");
        verify(jobRepository).finish(eq(JOB_ID), eq(JobStatus.FAILED), eq(0), any());
    }

    @Test
    void 저장이_실패한_뒤_작업이_남았는지_볼_수_없어도_처음_오류를_남긴다(CapturedOutput output) {
        saveFails();
        given(jobRepository.findById(JOB_ID)).willReturn(Optional.of(job()))
                .willThrow(new DataAccessResourceFailureException("DB connection lost"));

        runner.run(JOB_ID);

        assertThat(output).contains(JOB_ID + " failed after 0 policies").contains("Unexpected row count");
    }

    private void saveFails() {
        given(jobService.claim(1L)).willReturn(Optional.of(job())).willReturn(Optional.empty());
        given(queryRepository.findPolicyIds()).willReturn(List.of(1L));
        given(transactionTemplate.execute(any())).willThrow(new OptimisticLockException("Unexpected row count"));
    }

    private static EligibilityJob job() {
        return EligibilityJob.queued(JOB_ID, 1L, "FOLLOW_UP_ANSWER", LocalDateTime.of(2026, 12, 17, 10, 0));
    }
}
