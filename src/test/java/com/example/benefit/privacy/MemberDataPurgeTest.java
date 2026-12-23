package com.example.benefit.privacy;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.aiexplanation.entity.AiExampleCache;
import com.example.benefit.domain.aiexplanation.repository.AiExampleCacheRepository;
import com.example.benefit.domain.consent.entity.ConsentType;
import com.example.benefit.domain.consent.repository.ConsentRepository;
import com.example.benefit.domain.document.entity.MemberDocumentCheck;
import com.example.benefit.domain.document.repository.MemberDocumentCheckRepository;
import com.example.benefit.domain.documentreview.entity.DocumentReview;
import com.example.benefit.domain.documentreview.entity.DocumentReviewFinding;
import com.example.benefit.domain.documentreview.entity.DocumentReviewResult;
import com.example.benefit.domain.documentreview.entity.ReviewCheck;
import com.example.benefit.domain.documentreview.repository.DocumentReviewRepository;
import com.example.benefit.domain.eligibility.entity.EligibilityJob;
import com.example.benefit.domain.eligibility.entity.PolicyMatch;
import com.example.benefit.domain.eligibility.repository.EligibilityJobRepository;
import com.example.benefit.domain.eligibility.repository.PolicyMatchRepository;
import com.example.benefit.domain.member.event.MemberWithdrawnEvent;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** 탈퇴 시 서류 검토·체크리스트·판정·AI 예시·동의 이력이 지워지고, 다른 회원 데이터는 남는다. */
@SpringBootTest
@Transactional
class MemberDataPurgeTest {

    private static final long LEAVING = 71L;
    private static final long STAYING = 72L;

    @Autowired ApplicationEventPublisher eventPublisher;
    @Autowired DocumentReviewRepository reviewRepository;
    @Autowired MemberDocumentCheckRepository checkRepository;
    @Autowired PolicyMatchRepository matchRepository;
    @Autowired EligibilityJobRepository jobRepository;
    @Autowired AiExampleCacheRepository aiCacheRepository;
    @Autowired ConsentRepository consentRepository;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired EntityManager entityManager;

    @Test
    void withdrawal_purges_member_rows_only() {
        seed(LEAVING, "jdg_leaving");
        seed(STAYING, "jdg_staying");
        entityManager.flush();

        eventPublisher.publishEvent(new MemberWithdrawnEvent(LEAVING));

        for (String table : List.of("document_reviews", "member_document_checks", "user_policy_match",
                "eligibility_jobs", "ai_example_cache", "consents", "member_followup_answers")) {
            assertThat(count(table, LEAVING)).as(table).isZero();
            assertThat(count(table, STAYING)).as(table).isEqualTo(1);
        }
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM document_review_findings", Integer.class))
                .isEqualTo(1);
    }

    private void seed(long memberId, String jobId) {
        LocalDateTime now = KstTime.now().toLocalDateTime();
        DocumentReview review = DocumentReview.submit(memberId, 1L, null, 30, now);
        review.complete(1L, BigDecimal.ONE, "가린 텍스트",
                List.of(new DocumentReviewFinding(ReviewCheck.values()[0], DocumentReviewResult.values()[0], "확인")), now);
        reviewRepository.save(review);
        checkRepository.save(MemberDocumentCheck.create(memberId, 1L, 1L, true, now));
        matchRepository.save(PolicyMatch.of(memberId, 1L, MatchStatus.LIKELY, "[]", List.of(), 1, false, now));
        jobRepository.save(EligibilityJob.queued(jobId, memberId, "TEST", now));
        aiCacheRepository.save(AiExampleCache.of(memberId, 1L, "h".repeat(64), "{}", now.plusDays(1)));
        consentRepository.append(memberId, ConsentType.NOTIFICATION, LocalDate.of(2026, 12, 1), true, now);
        jdbcTemplate.update("""
                INSERT INTO member_followup_answers (member_id, field, resolution, answered_at)
                VALUES (?, 'householdSize', 'ANSWERED', ?)
                """, memberId, now);
    }

    private int count(String table, long memberId) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE member_id = ?", Integer.class, memberId);
    }
}
