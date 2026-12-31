package com.example.benefit.privacy.export;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.member.repository.MemberRepository;
import com.example.benefit.privacy.export.dto.ExportCreateRequest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

/**
 * {@link PrivacyExportService} 구현체.
 * 기한이 지난 파일은 조회·다운로드 때 지우고 410을 준다. 지운 상태가 남도록 ApiException으로는 롤백하지 않는다.
 * TODO(알림 스케줄러 PR): 기한 지난 파일을 주기적으로 지운다.
 */
@Service
@Transactional(noRollbackFor = ApiException.class)
public class PrivacyExportServiceImpl implements PrivacyExportService {

    private static final int MAX_IDEMPOTENCY_KEY = 100;
    /** 하루 동안 만들 수 있는 파일 수. 파일마다 내 정보를 모두 담아 하루 동안 보관한다. */
    static final int MAX_PER_DAY = 5;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final PrivacyExportRepository repository;
    private final PrivacyExportGenerator generator;
    private final ApplicationEventPublisher eventPublisher;
    private final MemberRepository memberRepository;

    public PrivacyExportServiceImpl(PrivacyExportRepository repository, PrivacyExportGenerator generator,
                                    ApplicationEventPublisher eventPublisher, MemberRepository memberRepository) {
        this.memberRepository = memberRepository;
        this.repository = repository;
        this.generator = generator;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public Snapshot request(Long memberId, ExportCreateRequest request, String idempotencyKey) {
        String key = normalizeKey(idempotencyKey);
        memberRepository.lock(memberId);
        if (key != null) {
            Optional<PrivacyExportEntity> same = repository.findByMemberIdAndIdempotencyKey(memberId, key);
            if (same.isPresent()) {
                return snapshot(same.get(), null);
            }
        }
        Optional<PrivacyExportEntity> processing =
                repository.findFirstByMemberIdAndStatusOrderByIdDesc(memberId, ExportStatus.PROCESSING);
        if (processing.isPresent()) {
            return snapshot(processing.get(), null);
        }
        if (repository.countByMemberIdAndStatusNotAndCreatedAtAfter(memberId, ExportStatus.FAILED, KstTime.now().minusDays(1))
                >= MAX_PER_DAY) {
            throw new ApiException(ErrorCode.RATE_LIMITED, "내보내기는 하루에 5번까지 할 수 있어요. 내일 다시 요청해 주세요");
        }
        PrivacyExportEntity export = repository.save(PrivacyExportEntity.request(memberId, request.format(), key));
        eventPublisher.publishEvent(new PrivacyExportRequestedEvent(export.getId()));
        return snapshot(export, null);
    }

    @Override
    public Snapshot status(Long memberId, Long exportId) {
        PrivacyExportEntity export = repository.findByIdAndMemberId(exportId, memberId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        if (export.getStatus() != ExportStatus.READY) {
            return snapshot(export, null);
        }
        ensureNotExpired(export, KstTime.now());
        String token = newToken();
        export.issueToken(sha256(token));
        return snapshot(export, token);
    }

    @Override
    public ExportFile download(Long exportId, String token) {
        PrivacyExportEntity export = repository.findById(exportId)
                .filter(e -> e.getStatus() == ExportStatus.READY)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        ensureNotExpired(export, KstTime.now());
        if (token == null || export.getDownloadTokenHash() == null || export.getContentEnc() == null
                || !MessageDigest.isEqual(sha256(token).getBytes(StandardCharsets.US_ASCII),
                export.getDownloadTokenHash().getBytes(StandardCharsets.US_ASCII))) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        export.consumeToken();
        String filename = "benefit-my-data-" + export.getId() + "." + export.getFormat().extension();
        byte[] content = generator.decrypt(export.getContentEnc()).getBytes(StandardCharsets.UTF_8);
        return new ExportFile(filename, export.getFormat().contentType(), content);
    }

    private static void ensureNotExpired(PrivacyExportEntity export, OffsetDateTime now) {
        if (export.isExpired(now)) {
            export.purge();
            throw new ApiException(ErrorCode.EXPORT_EXPIRED);
        }
    }

    private static Snapshot snapshot(PrivacyExportEntity export, String token) {
        OffsetDateTime expiresAt = export.getStatus() == ExportStatus.READY ? KstTime.of(export.getExpiresAt()) : null;
        return new Snapshot(export.getId(), export.getStatus(), token, expiresAt);
    }

    private static String normalizeKey(String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        String trimmed = key.strip();
        if (trimmed.length() > MAX_IDEMPOTENCY_KEY) {
            throw new ApiException(ErrorCode.INVALID_INPUT, ErrorCode.INVALID_INPUT.userMessage(),
                    List.of(new ApiException.FieldError("Idempotency-Key", "RANGE", "100자 이하로 보내 주세요")));
        }
        return trimmed;
    }

    private static String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
