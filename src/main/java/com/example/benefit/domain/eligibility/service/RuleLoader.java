package com.example.benefit.domain.eligibility.service;

import java.io.IOException;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** 규칙 파일을 읽어 DB에 맞추고, 바뀐 정책을 다시 판정한다(ADM-01). 실패해도 넣어 둔 규칙으로 계속 판정한다. */
@Slf4j
@Component
@RequiredArgsConstructor
class RuleLoader {

    private final RuleFiles ruleFiles;
    private final RuleSyncService syncService;
    private final RuleRejudger rejudger;

    /** 여러 원천의 수집이 동시에 끝나도 같은 규칙을 두 번 넣지 않게 한 번에 하나만 돌린다(서버 한 대 기준). */
    synchronized void load() {
        try {
            Set<Long> changed = syncService.sync(ruleFiles.load());
            if (!changed.isEmpty()) {
                rejudger.rejudgeAsync(changed);
            }
        } catch (IOException | RuntimeException e) {
            log.error("[ops-alert] 규칙 파일을 반영하지 못했어요. 넣어 둔 규칙으로 계속 판정해요", e);
        }
    }
}
