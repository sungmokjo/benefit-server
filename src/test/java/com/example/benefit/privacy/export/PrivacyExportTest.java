package com.example.benefit.privacy.export;

import com.example.benefit.common.enums.OnboardingStep;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.domain.member.entity.Member;
import com.example.benefit.domain.member.entity.SocialProvider;
import com.example.benefit.domain.member.event.MemberWithdrawnEvent;
import com.example.benefit.domain.member.repository.MemberRepository;
import com.example.benefit.onboarding.OnboardingStore;
import com.example.benefit.privacy.export.dto.ExportCreateRequest;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 개인정보 내보내기 (API-023·024): 요청·멱등, 파일 생성(JSON·CSV), 1회용 다운로드, 기한 만료, 탈퇴 정리.
 * 테스트 트랜잭션은 커밋되지 않아 비동기 생성이 돌지 않으므로 generator를 직접 부른다.
 */
@SpringBootTest
@Transactional
class PrivacyExportTest {

    @Autowired PrivacyExportService exportService;
    @Autowired PrivacyExportGenerator generator;
    @Autowired PrivacyExportRepository repository;
    @Autowired MemberRepository memberRepository;
    @Autowired OnboardingStore onboardingStore;
    @Autowired ApplicationEventPublisher eventPublisher;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired EntityManager entityManager;

    Long memberId;
    Long otherId;

    @BeforeEach
    void setUp() {
        memberId = memberRepository.save(Member.socialSignup(SocialProvider.KAKAO, "kakao-x1", "me@example.com", "다원",
                YearMonth.of(2004, 3), Instant.now())).getId();
        otherId = memberRepository.save(Member.socialSignup(SocialProvider.NAVER, "naver-x2", null, "남",
                YearMonth.of(2000, 1), Instant.now())).getId();
        onboardingStore.saveStep(memberId, OnboardingStep.BASIC,
                Map.of("regionCode", "11440", "memo", "=SUM(A1), \"따옴표\""));
    }

    @Test
    void request_is_idempotent_and_reuses_processing() {
        var first = exportService.request(memberId, new ExportCreateRequest(ExportFormat.JSON), "key-1");
        var sameKey = exportService.request(memberId, new ExportCreateRequest(ExportFormat.JSON), "key-1");
        var whileProcessing = exportService.request(memberId, new ExportCreateRequest(ExportFormat.CSV), null);

        assertThat(first.status()).isEqualTo(ExportStatus.PROCESSING);
        assertThat(first.token()).isNull();
        assertThat(sameKey.exportId()).isEqualTo(first.exportId());
        assertThat(whileProcessing.exportId()).isEqualTo(first.exportId());
    }

    @Test
    void up_to_five_files_a_day() {
        for (int i = 0; i < 5; i++) {
            generator.generate(exportService.request(memberId, new ExportCreateRequest(ExportFormat.JSON), "key-" + i).exportId());
        }

        assertThatThrownBy(() -> exportService.request(memberId, new ExportCreateRequest(ExportFormat.JSON), null))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.RATE_LIMITED));
        // 이미 만든 것을 다시 묻거나 다른 회원이 만드는 것은 된다
        assertThat(exportService.request(memberId, new ExportCreateRequest(ExportFormat.JSON), "key-0").status())
                .isEqualTo(ExportStatus.READY);
        assertThat(exportService.request(otherId, new ExportCreateRequest(ExportFormat.JSON), null).status())
                .isEqualTo(ExportStatus.PROCESSING);

        // 만들지 못한 것은 세지 않고, 하루가 지나면 다시 만들 수 있다
        entityManager.flush();
        jdbcTemplate.update("UPDATE privacy_exports SET status = 'FAILED' WHERE idempotency_key = 'key-1'");
        entityManager.clear();
        generator.generate(exportService.request(memberId, new ExportCreateRequest(ExportFormat.JSON), null).exportId());
        entityManager.flush();
        jdbcTemplate.update("UPDATE privacy_exports SET created_at = ? WHERE idempotency_key = 'key-2'",
                LocalDateTime.now().minusHours(25));
        entityManager.clear();
        assertThat(exportService.request(memberId, new ExportCreateRequest(ExportFormat.JSON), null).status())
                .isEqualTo(ExportStatus.PROCESSING);
    }

    @Test
    void json_export_ready_then_one_time_download() {
        Long id = exportService.request(memberId, new ExportCreateRequest(ExportFormat.JSON), null).exportId();
        generator.generate(id);

        var ready = exportService.status(memberId, id);
        assertThat(ready.status()).isEqualTo(ExportStatus.READY);
        assertThat(ready.token()).isNotBlank();
        assertThat(ready.expiresAt()).isNotNull();
        assertThat(repository.findById(id).orElseThrow().getContentEnc()).doesNotContain("11440");

        var file = exportService.download(id, ready.token());
        String json = new String(file.content(), StandardCharsets.UTF_8);
        assertThat(file.filename()).isEqualTo("benefit-my-data-" + id + ".json");
        assertThat(json).contains("\"account\"", "me@example.com", "\"profile\"", "11440",
                "\"notificationSettings\"", "\"favorites\"", "\"inquiries\"", "\"privacySuspensionRequests\"");

        // 1회용: 같은 토큰은 다시 못 쓰고, 상태 조회로 새 링크를 받는다
        assertThatThrownBy(() -> exportService.download(id, ready.token()))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.NOT_FOUND));
        var again = exportService.status(memberId, id);
        assertThat(exportService.download(id, again.token()).content()).isNotEmpty();
        assertThatThrownBy(() -> exportService.download(id, "wrong"))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.NOT_FOUND));
    }

    @Test
    void csv_export_flattens_and_escapes() {
        Long id = exportService.request(memberId, new ExportCreateRequest(ExportFormat.CSV), null).exportId();
        generator.generate(id);
        var token = exportService.status(memberId, id).token();

        String csv = new String(exportService.download(id, token).content(), StandardCharsets.UTF_8);

        assertThat(csv).startsWith("\uFEFF항목,값\r\n");
        assertThat(csv).contains("account.email,me@example.com", "profile.BASIC.regionCode,11440",
                "profile.BASIC.memo,\"'=SUM(A1), \"\"따옴표\"\"\"");
    }

    @Test
    void other_members_export_is_404_and_expired_is_410() {
        Long id = exportService.request(memberId, new ExportCreateRequest(ExportFormat.JSON), null).exportId();
        generator.generate(id);

        assertThatThrownBy(() -> exportService.status(otherId, id))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.NOT_FOUND));

        entityManager.flush();
        jdbcTemplate.update("UPDATE privacy_exports SET expires_at = ? WHERE id = ?", LocalDateTime.now().minusMinutes(1), id);
        entityManager.clear();

        assertThatThrownBy(() -> exportService.status(memberId, id))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.EXPORT_EXPIRED));
        entityManager.flush();
        entityManager.clear();
        assertThat(repository.findById(id).orElseThrow().getContentEnc()).isNull();
    }

    @Test
    void withdrawal_deletes_exports() {
        exportService.request(memberId, new ExportCreateRequest(ExportFormat.JSON), null);

        eventPublisher.publishEvent(new MemberWithdrawnEvent(memberId));

        assertThat(repository.findAll()).extracting(PrivacyExportEntity::getMemberId).doesNotContain(memberId);
    }

    @Test
    void csv_cell_rules() {
        assertThat(PrivacyExportWriter.toCsv(Map.of("a", List.of()))).endsWith("a,\r\n");
        assertThat(PrivacyExportWriter.cell("+82")).isEqualTo("'+82");
        assertThat(PrivacyExportWriter.cell("plain")).isEqualTo("plain");
    }
}
