package com.example.benefit.privacy.export;

import com.example.benefit.privacy.export.dto.ExportCreateRequest;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/** 기한 지난 내보내기 파일 정리(주기 작업이 부르는 쿼리). */
@SpringBootTest
@Transactional
class PrivacyExportPurgeTest {

    @Autowired PrivacyExportService exportService;
    @Autowired PrivacyExportGenerator generator;
    @Autowired PrivacyExportRepository repository;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired EntityManager entityManager;

    @Test
    void purges_only_expired_files() {
        Long expired = exportService.request(31L, new ExportCreateRequest(ExportFormat.JSON), null).exportId();
        Long fresh = exportService.request(32L, new ExportCreateRequest(ExportFormat.JSON), null).exportId();
        generator.generate(expired);
        generator.generate(fresh);
        entityManager.flush();
        jdbcTemplate.update("UPDATE privacy_exports SET expires_at = ? WHERE id = ?",
                LocalDateTime.now().minusHours(1), expired);
        entityManager.clear();

        assertThat(repository.purgeExpired(OffsetDateTime.now())).isEqualTo(1);
        entityManager.clear();

        assertThat(repository.findById(expired).orElseThrow().getContentEnc()).isNull();
        assertThat(repository.findById(expired).orElseThrow().getStatus()).isEqualTo(ExportStatus.READY);
        assertThat(repository.findById(fresh).orElseThrow().getContentEnc()).isNotNull();
    }
}
