package com.example.benefit.domain.eligibility.repository;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.domain.eligibility.entity.EligibilityChange;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

/** 판정 변경 이력(eligibility_changes). */
@Repository
@RequiredArgsConstructor
public class EligibilityChangeRepository {

    private final JdbcClient jdbcClient;

    public void insert(EligibilityChange change) {
        jdbcClient.sql("""
                        INSERT INTO eligibility_changes
                            (member_id, policy_id, from_status, to_status, reason_sentence, trigger_reason, changed_at)
                        VALUES (:memberId, :policyId, :fromStatus, :toStatus, :reasonSentence, :triggerReason, :changedAt)
                        """)
                .param("memberId", change.memberId())
                .param("policyId", change.policyId())
                .param("fromStatus", change.fromStatus().name())
                .param("toStatus", change.toStatus().name())
                .param("reasonSentence", change.reasonSentence())
                .param("triggerReason", change.triggerReason())
                .param("changedAt", change.changedAt())
                .update();
    }

    /** since 이후에 바뀐 판정, 최근 순으로 limit건. */
    public List<ChangeRow> findRecent(Long memberId, LocalDateTime since, int limit) {
        return jdbcClient.sql("""
                        SELECT c.policy_id, p.name, p.organization, c.from_status, c.to_status, c.reason_sentence,
                               c.trigger_reason, c.changed_at
                        FROM eligibility_changes c JOIN policies p ON p.id = c.policy_id
                        WHERE c.member_id = :memberId AND c.changed_at >= :since
                        ORDER BY c.changed_at DESC, c.id DESC
                        LIMIT :limit
                        """)
                .param("memberId", memberId)
                .param("since", since)
                .param("limit", limit)
                .query((rs, rowNum) -> new ChangeRow(
                        rs.getLong("policy_id"),
                        rs.getString("name"),
                        rs.getString("organization"),
                        MatchStatus.valueOf(rs.getString("from_status")),
                        MatchStatus.valueOf(rs.getString("to_status")),
                        rs.getString("reason_sentence"),
                        rs.getString("trigger_reason"),
                        rs.getObject("changed_at", LocalDateTime.class)))
                .list();
    }

    public int deleteOlderThan(LocalDateTime cutoff) {
        return jdbcClient.sql("DELETE FROM eligibility_changes WHERE changed_at < :cutoff")
                .param("cutoff", cutoff)
                .update();
    }

    public record ChangeRow(Long policyId, String policyName, String organization, MatchStatus fromStatus,
                            MatchStatus toStatus, String reasonSentence, String triggerReason, LocalDateTime changedAt) {
    }
}
