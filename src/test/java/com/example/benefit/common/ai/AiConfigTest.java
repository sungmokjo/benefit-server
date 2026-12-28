package com.example.benefit.common.ai;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.json.JsonMapper;

class AiConfigTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(Setup.class);

    @Test
    void 켜고_Groq을_고르면_Groq을_쓴다() {
        runner.withPropertyValues("benefit.ai.enabled=true", "benefit.ai.provider=groq", "benefit.ai.groq.api-key=k")
                .run(context -> assertThat(context.getBean(StructuredAiClient.class)).isInstanceOf(GroqStructuredAiClient.class));
    }

    @Test
    void Groq_키가_없으면_AI를_끈_것으로_본다() {
        runner.withPropertyValues("benefit.ai.enabled=true", "benefit.ai.provider=groq")
                .run(context -> assertThat(context.getBean(StructuredAiClient.class).available()).isFalse());
    }

    @Test
    void 고르지_않으면_지금처럼_Claude를_쓴다() {
        runner.withPropertyValues("benefit.ai.enabled=true").run(context ->
                assertThat(context.getBean(StructuredAiClient.class)).isInstanceOf(AnthropicStructuredAiClient.class));
    }

    @Test
    void 예시를_고르면_바깥의_AI를_부르지_않는다() {
        runner.withPropertyValues("benefit.ai.enabled=true", "benefit.ai.provider=mock", "benefit.ai.groq.api-key=k")
                .run(context -> assertThat(context.getBean(StructuredAiClient.class).available()).isFalse());
    }

    @Test
    void mock을_골라도_꺼져_있으면_AI_칸을_채우지_않는다() {
        runner.withPropertyValues("benefit.ai.provider=mock")
                .run(context -> assertThat(context.getBean(AiProperties.class).mock()).isFalse());
        runner.withPropertyValues("benefit.ai.enabled=true", "benefit.ai.provider=mock")
                .run(context -> assertThat(context.getBean(AiProperties.class).mock()).isTrue());
    }

    @Test
    void 끄면_아무것도_부르지_않는다() {
        runner.withPropertyValues("benefit.ai.provider=groq", "benefit.ai.groq.api-key=k")
                .run(context -> assertThat(context.getBean(StructuredAiClient.class).available()).isFalse());
    }

    @Import(AiConfig.class)
    @EnableConfigurationProperties({AiProperties.class, GroqProperties.class})
    static class Setup {
        @Bean
        JsonMapper jsonMapper() {
            return JsonMapper.builder().build();
        }
    }
}
