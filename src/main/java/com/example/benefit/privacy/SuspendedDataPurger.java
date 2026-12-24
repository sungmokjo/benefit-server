package com.example.benefit.privacy;

import com.example.benefit.notification.NewMatchAlertDispatcher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 처리를 정지할 때, 그동안 상황 정보로 만들어 둔 결과를 지운다. 회원이 직접 입력한 정보는 지우지 않는다.
 * 돌고 있던 판정은 작업 행이 없어진 것을 보고 결과를 되돌린다(EligibilityJobRunner). 판정과 같은 순서
 * (변경 이력 → 판정 결과 → 작업)로 지워 서로 기다리지 않게 한다.
 */
@Component
class SuspendedDataPurger {

    private static final String[] STATEMENTS = {
            "DELETE FROM eligibility_changes WHERE member_id = ?",
            "DELETE FROM user_policy_match WHERE member_id = ?",
            "DELETE FROM eligibility_jobs WHERE member_id = ?",
            "DELETE FROM ai_example_cache WHERE member_id = ?"
    };

    private final JdbcTemplate jdbcTemplate;

    SuspendedDataPurger(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void purge(Long memberId) {
        for (String sql : STATEMENTS) {
            jdbcTemplate.update(sql, memberId);
        }
        // 다시 켰을 때 정지 중에 나온 정책을 한꺼번에 알리지 않고, 처음 판정받은 회원처럼 '본 것'으로 남기게 한다
        jdbcTemplate.update("DELETE FROM notification_dispatches WHERE member_id = ? AND dedupe_key = ?",
                memberId, NewMatchAlertDispatcher.BASELINE_KEY);
    }
}
