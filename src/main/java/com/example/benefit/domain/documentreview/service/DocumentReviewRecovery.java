package com.example.benefit.domain.documentreview.service;

import com.example.benefit.domain.documentreview.entity.ReviewStatus;
import com.example.benefit.domain.documentreview.repository.DocumentReviewRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 서버가 꺼지면서 끊긴 검토를 정리한다. 원본은 메모리에만 있어 이어서 할 수 없으므로, 화면이 '검토 중'에 멈춰 있지 않게
 * 다시 올려 달라고 안내한다.
 */
@Component
@RequiredArgsConstructor
class DocumentReviewRecovery {

    private final DocumentReviewRepository reviewRepository;
    private final Clock clock;

    @EventListener(ApplicationReadyEvent.class)
    void closeInterrupted() {
        reviewRepository.changeStatus(ReviewStatus.PROCESSING, ReviewStatus.RETAKE_REQUIRED, LocalDateTime.now(clock));
    }
}
