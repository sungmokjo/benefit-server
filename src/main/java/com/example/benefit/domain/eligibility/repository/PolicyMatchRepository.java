package com.example.benefit.domain.eligibility.repository;

import com.example.benefit.common.enums.MatchStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 회원별 정책 판정 결과(user_policy_match). 판정할 때마다 덮어쓴다. */
@Repository
@RequiredArgsConstructor
public class PolicyMatchRepository {

    private final JdbcClient jdbcClient;

    public void save(Long memberId, Long policyId, MatchStatus status, String reasonsJson, List<String> missingFields,
                     Integer ruleVersion, boolean ruleRecheck, LocalDateTime judgedAt) {
        jdbcClient.sql("DELETE FROM user_policy_match WHERE member_id = :memberId AND policy_id = :policyId")
                .param("memberId", memberId)
                .param("policyId", policyId)
                .update();
        jdbcClient.sql("""
                        INSERT INTO user_policy_match
                            (member_id, policy_id, status, reasons_json, missing_fields, rule_version, rule_recheck, judged_at)
                        VALUES (:memberId, :policyId, :status, :reasonsJson, :missingFields, :ruleVersion, :ruleRecheck, :judgedAt)
                        """)
                .param("memberId", memberId)
                .param("policyId", policyId)
                .param("status", status.name())
                .param("reasonsJson", reasonsJson)
                .param("missingFields", missingFields.isEmpty() ? null : String.join(",", missingFields))
                .param("ruleVersion", ruleVersion)
                .param("ruleRecheck", ruleRecheck)
                .param("judgedAt", judgedAt)
                .update();
    }

    /** 요약용: 판정 상태·빠진 필드·판정 시각과 정책 마감일. */
    public List<MatchRow> findRows(Long memberId) {
        return jdbcClient.sql("""
                        SELECT m.status, m.missing_fields, m.judged_at, p.apply_end_at
                        FROM user_policy_match m JOIN policies p ON p.id = m.policy_id
                        WHERE m.member_id = :memberId
                        """)
                .param("memberId", memberId)
                .query((rs, rowNum) -> new MatchRow(
                        MatchStatus.valueOf(rs.getString("status")),
                        splitFields(rs.getString("missing_fields")),
                        rs.getObject("judged_at", LocalDateTime.class),
                        rs.getObject("apply_end_at", LocalDateTime.class)))
                .list();
    }

    /** 정책별 지금 판정 상태(다시 판정할 때 바뀐 것만 이력에 남기려고). */
    public Map<Long, MatchStatus> findStatuses(Long memberId) {
        Map<Long, MatchStatus> statuses = new HashMap<>();
        jdbcClient.sql("SELECT policy_id, status FROM user_policy_match WHERE member_id = :memberId")
                .param("memberId", memberId)
                .query((rs, rowNum) -> Map.entry(rs.getLong("policy_id"), MatchStatus.valueOf(rs.getString("status"))))
                .list()
                .forEach(entry -> statuses.put(entry.getKey(), entry.getValue()));
        return statuses;
    }

    /** 판정 결과가 있는 회원(매일 재판정 대상). */
    public List<Long> findMemberIds() {
        return jdbcClient.sql("SELECT DISTINCT member_id FROM user_policy_match ORDER BY member_id")
                .query(Long.class)
                .list();
    }

    private static List<String> splitFields(String joined) {
        return joined == null || joined.isBlank() ? List.of() : Arrays.asList(joined.split(","));
    }

    public record MatchRow(MatchStatus status, List<String> missingFields, LocalDateTime judgedAt, LocalDateTime applyEndAt) {
    }
}
