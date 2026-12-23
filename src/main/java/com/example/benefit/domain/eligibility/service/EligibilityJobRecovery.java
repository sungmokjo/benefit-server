package com.example.benefit.domain.eligibility.service;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** 판정은 서버 안에서 돌아 서버가 꺼지면 끊긴다. 다시 켜질 때 이어서 돌려, 화면이 '판정 중'에 멈춰 있지 않게 한다. */
@Component
@RequiredArgsConstructor
class EligibilityJobRecovery {

    private final EligibilityJobService jobService;

    @EventListener(ApplicationReadyEvent.class)
    void resumeInterrupted() {
        jobService.resumeInterrupted();
    }
}
