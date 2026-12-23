package com.example.benefit.privacy;

import com.example.benefit.domain.member.event.MemberWithdrawnEvent;
import jakarta.persistence.EntityManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 탈퇴 시 다른 기능 테이블에 남는 회원 데이터 파기 (API-026, 약관 "탈퇴 시 즉시 파기").
 * 각 기능에 탈퇴 정리가 없어 여기서 한 번에 지운다. 테이블을 추가하면 여기나 그 기능의 리스너에 넣는다.
 * - 서류 검토 결과·가린 텍스트(document_reviews, document_review_findings) — DOC-02
 * - 서류 체크리스트(member_document_checks) — DOC-01
 * - 판정 결과·판정 작업(user_policy_match, eligibility_jobs) — ELG-01
 * - 회원 맞춤 AI 예시(ai_example_cache) — AI-01
 * - 동의 이력(consents) — ONB-02 (팀 결정: 탈퇴하면 바로 지운다)
 * - 보완 질문 응답 기록(member_followup_answers) — ONB-04
 */
@Component
public class MemberDataPurgeListener {

    private static final Logger log = LoggerFactory.getLogger(MemberDataPurgeListener.class);

    static final String[] STATEMENTS = {
            // 검토 결과 줄은 검토에 딸려 있어 먼저 지운다(MySQL은 CASCADE지만 테스트 H2는 아님)
            "DELETE FROM document_review_findings WHERE review_id IN (SELECT id FROM document_reviews WHERE member_id = ?)",
            "DELETE FROM document_reviews WHERE member_id = ?",
            "DELETE FROM member_document_checks WHERE member_id = ?",
            "DELETE FROM user_policy_match WHERE member_id = ?",
            "DELETE FROM eligibility_jobs WHERE member_id = ?",
            "DELETE FROM ai_example_cache WHERE member_id = ?",
            "DELETE FROM consents WHERE member_id = ?",
            "DELETE FROM member_followup_answers WHERE member_id = ?"
    };

    private final JdbcTemplate jdbcTemplate;
    private final EntityManager entityManager;

    public MemberDataPurgeListener(JdbcTemplate jdbcTemplate, EntityManager entityManager) {
        this.jdbcTemplate = jdbcTemplate;
        this.entityManager = entityManager;
    }

    @EventListener
    @Transactional
    public void on(MemberWithdrawnEvent event) {
        // 아직 DB에 안 쓴 변경이 있으면 먼저 써야 아래 삭제에 포함된다
        entityManager.flush();
        int deleted = 0;
        for (String sql : STATEMENTS) {
            deleted += jdbcTemplate.update(sql, event.memberId());
        }
        log.info("Member data purged on withdrawal rows={}", deleted);
    }
}
