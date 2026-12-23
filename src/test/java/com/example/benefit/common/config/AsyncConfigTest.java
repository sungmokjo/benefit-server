package com.example.benefit.common.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.support.ApiTestSupport;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

class AsyncConfigTest extends ApiTestSupport {

    @Autowired
    ApplicationContext context;

    @Test
    void 서류_검토용_실행기를_따로_두어도_기본_실행기가_남는다() {
        Map<String, ThreadPoolTaskExecutor> executors = context.getBeansOfType(ThreadPoolTaskExecutor.class);

        assertThat(executors).containsKeys("applicationTaskExecutor", "documentReviewExecutor");
        assertThat(executors.get("documentReviewExecutor").getMaxPoolSize()).isEqualTo(2);
    }
}
