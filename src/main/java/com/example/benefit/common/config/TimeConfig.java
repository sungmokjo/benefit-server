package com.example.benefit.common.config;

import com.example.benefit.common.time.KoreanTime;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TimeConfig {

    @Bean
    Clock clock() {
        return Clock.system(KoreanTime.ZONE);
    }
}
