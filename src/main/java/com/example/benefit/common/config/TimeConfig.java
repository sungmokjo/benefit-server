package com.example.benefit.common.config;

import com.example.benefit.common.time.KoreanTime;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TimeConfig {

    /**
     * 초 단위로 끊는 한국 시각. 응답 시각을 명세 형식({@code 2026-12-17T10:00:00+09:00})에 맞춘다.
     */
    @Bean
    Clock clock() {
        return Clock.tickSeconds(KoreanTime.ZONE);
    }
}
