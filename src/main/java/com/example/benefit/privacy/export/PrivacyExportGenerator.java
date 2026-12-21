package com.example.benefit.privacy.export;

import com.example.benefit.common.time.KstTime;
import com.example.benefit.onboarding.OnboardingAnswersCodec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 내보내기 파일 생성. 모든 {@link PrivacyExportSection}을 모아 JSON/CSV로 쓰고 암호화해 저장한다.
 * 실패하면 {@link #MAX_ATTEMPTS}번까지 다시 시도하고, 그래도 안 되면 FAILED로 바꾸고 오류 로그를 남긴다.
 * TODO(운영 알림 채널이 생기면): FAILED일 때 운영 알림을 보낸다.
 */
@Component
public class PrivacyExportGenerator {

    static final int MAX_ATTEMPTS = 3;
    private static final Logger log = LoggerFactory.getLogger(PrivacyExportGenerator.class);

    private final PrivacyExportRepository repository;
    private final List<PrivacyExportSection> sections;
    private final JsonMapper jsonMapper;
    private final OnboardingAnswersCodec codec;

    public PrivacyExportGenerator(PrivacyExportRepository repository, List<PrivacyExportSection> sections,
                                  JsonMapper jsonMapper, OnboardingAnswersCodec codec) {
        this.repository = repository;
        this.sections = sections.stream().sorted(Comparator.comparingInt(PrivacyExportSection::order)).toList();
        this.jsonMapper = jsonMapper;
        this.codec = codec;
    }

    @Transactional
    public void generate(Long exportId) {
        PrivacyExportEntity export = repository.findById(exportId).orElse(null);
        if (export == null || export.getStatus() != ExportStatus.PROCESSING) {
            return;
        }
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                String content = render(export.getMemberId(), export.getFormat());
                export.markReady(encrypt(content), KstTime.now());
                return;
            } catch (RuntimeException e) {
                log.warn("Privacy export failed exportId={} attempt={}", exportId, attempt, e);
            }
        }
        export.markFailed();
        log.error("Privacy export FAILED exportId={} — 운영 확인 필요", exportId);
    }

    String render(Long memberId, ExportFormat format) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("exportedAt", KstTime.now().toString());
        for (PrivacyExportSection section : sections) {
            data.put(section.name(), section.export(memberId));
        }
        if (format == ExportFormat.JSON) {
            return jsonMapper.writerWithDefaultPrettyPrinter().writeValueAsString(data);
        }
        // record·날짜를 JSON과 같은 모양의 Map/List/문자열로 바꾼 뒤 CSV로 편다
        Object tree = jsonMapper.readValue(jsonMapper.writeValueAsString(data), Object.class);
        return PrivacyExportWriter.toCsv(tree);
    }

    /** 상황 입력과 같은 키(AES-GCM)로 암호화한다. */
    String encrypt(String content) {
        return codec.encrypt(Map.of("content", content));
    }

    String decrypt(String contentEnc) {
        return String.valueOf(codec.decrypt(contentEnc).get("content"));
    }
}
