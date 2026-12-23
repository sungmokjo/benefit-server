package com.example.benefit.domain.documentreview.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.support.ApiTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class DocumentReviewRecoveryTest extends ApiTestSupport {

    @Autowired
    DocumentReviewRecovery recovery;

    @Test
    void 서버가_꺼져_끊긴_검토는_다시_올려_달라고_하고_끝난_검토는_그대로_둔다() {
        long policyId = insertPolicy("청년 월세 지원");
        insertReview(policyId, "PROCESSING");
        insertReview(policyId, "DONE");

        recovery.closeInterrupted();

        assertThat(jdbcClient.sql("SELECT status FROM document_reviews ORDER BY id").query(String.class).list())
                .containsExactly("RETAKE_REQUIRED", "DONE");
        assertThat(jdbcClient.sql("SELECT COUNT(*) FROM document_reviews WHERE status = 'RETAKE_REQUIRED' AND completed_at IS NOT NULL")
                .query(Integer.class).single()).isEqualTo(1);
    }

    private void insertReview(long policyId, String status) {
        jdbcClient.sql("""
                        INSERT INTO document_reviews (member_id, policy_id, status, masked, retention_days, created_at, expires_at)
                        VALUES (1, :policyId, :status, FALSE, 30, :now, :expires)
                        """)
                .param("policyId", policyId)
                .param("status", status)
                .param("now", NOW)
                .param("expires", NOW.plusDays(30))
                .update();
    }
}
