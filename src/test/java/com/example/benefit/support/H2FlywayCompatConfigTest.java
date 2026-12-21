package com.example.benefit.support;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class H2FlywayCompatConfigTest {

    @Test
    @DisplayName("한 ALTER TABLE 문의 ADD COLUMN 여러 개를 컬럼마다 ALTER TABLE 문으로 나눈다")
    void splitsMultiColumnAlter() {
        String sql = """
                -- 알림 분류 (MySQL)
                ALTER TABLE notification_settings
                    ADD COLUMN category_a BOOLEAN NOT NULL DEFAULT TRUE,
                    ADD COLUMN category_b BOOLEAN NOT NULL DEFAULT TRUE;
                """;

        assertThat(H2FlywayCompatConfig.toH2(sql)).isEqualTo("""
                -- 알림 분류 (MySQL)
                ALTER TABLE notification_settings ADD COLUMN category_a BOOLEAN NOT NULL DEFAULT TRUE;
                ALTER TABLE notification_settings ADD COLUMN category_b BOOLEAN NOT NULL DEFAULT TRUE;
                """);
    }

    @Test
    @DisplayName("컬럼 정의 안의 쉼표나 컬럼 하나짜리 ALTER TABLE 문은 그대로 둔다")
    void leavesOtherStatementsAlone() {
        String sql = """
                ALTER TABLE policies ADD COLUMN max_ratio_percent DECIMAL(5, 1);
                ALTER TABLE notification_settings DROP COLUMN email_enabled;
                CREATE TABLE t (id BIGINT NOT NULL, name VARCHAR(10), PRIMARY KEY (id));
                """;

        assertThat(H2FlywayCompatConfig.toH2(sql)).isEqualTo(sql);
    }
}
