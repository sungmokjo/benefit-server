package com.example.benefit.domain.collection.service;

import com.example.benefit.common.audit.AuditAction;
import com.example.benefit.common.audit.AuditLogger;
import com.example.benefit.domain.collection.entity.CollectionSource;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 수집 운영 경보(DAT-01 예외 처리: 응답 형식 변경 → 수집 중단 + 운영 경보, 인증키 만료 → 운영 경보·만료 30일 전 사전 알림).
 * 아직 메일·메신저 같은 운영 알림 채널이 없어 서버 오류 로그('[운영 경보]')와 운영 감사 로그(audit_logs)에 남긴다.
 * 채널이 생기면 여기서 보낸다. 경보를 남기다 실패해도 수집 결과 기록은 막지 않는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CollectionAlerts {
    static final String ACTOR = "system:collection";
    private static final String TARGET_TYPE = "COLLECTION_SOURCE";

    private final AuditLogger auditLogger;

    /** 응답 형식이 바뀌어 이 원천의 수집을 멈췄다. 수집 실행 전(상태 확인)에 알았으면 runId는 null. */
    public void stopped(CollectionSource source, String runId, String reason) {
        alert(AuditAction.COLLECTION_STOPPED, source.name(), "응답 형식이 바뀐 것 같아 수집을 멈췄어요. "
                + "어댑터를 고친 뒤 수동 수집(API-083)을 돌리면 다시 시작해요." + (runId == null ? "" : " runId=" + runId)
                + " 원인: " + reason);
    }

    /** 원천이 인증키를 받지 않았다(만료·미등록·권한 없음). */
    public void keyRejected(CollectionSource source, String reason) {
        alert(AuditAction.COLLECTION_KEY_ALERT, source.name(), "원천이 인증키를 받지 않았어요(만료·미등록 등). 원인: " + reason);
    }

    /** 인증키 만료가 가깝거나 지났다. 만료일이 같은 원천(같은 키)은 한 번에 알린다. */
    public void keyExpiring(List<CollectionSource> sources, LocalDate expiresOn, long daysLeft) {
        String when = daysLeft > 0 ? expiresOn + "에 만료돼요(D-" + daysLeft + ")"
                : daysLeft == 0 ? "오늘(" + expiresOn + ") 만료돼요" : expiresOn + "에 만료됐어요";
        alert(AuditAction.COLLECTION_KEY_ALERT, sources.stream().map(Enum::name).collect(Collectors.joining(",")),
                "인증키가 " + when + ". 활용 기간을 연장하고 만료일 설정(key-expires-on)을 바꾸세요.");
    }

    private void alert(AuditAction action, String target, String detail) {
        log.error("[운영 경보] {} {}: {}", action, target, detail);
        try {
            auditLogger.log(ACTOR, action, TARGET_TYPE, PolicyDraft.cut(target, 100), PolicyDraft.cut(detail, 1000));
        } catch (RuntimeException e) {
            log.error("운영 경보를 감사 로그에 남기지 못했어요: {} {}", action, target, e);
        }
    }
}
