package com.example.benefit.domain.documentreview.service;

import com.example.benefit.domain.documentreview.repository.DocumentReviewRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 보관 기간이 지난 마스킹본·결과 자동 파기(DOC-02 처리 로직 6). */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "benefit.document-review.purge.enabled", havingValue = "true", matchIfMissing = true)
class DocumentReviewPurger {

    private final DocumentReviewRepository reviewRepository;
    private final Clock clock;

    @Transactional
    @Scheduled(cron = "${benefit.document-review.purge.cron:0 0 * * * *}", zone = "Asia/Seoul")
    void purgeExpired() {
        int purged = reviewRepository.deleteExpired(LocalDateTime.now(clock));
        if (purged > 0) {
            log.info("Purged {} expired document reviews", purged);
        }
    }
}
