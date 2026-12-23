package com.example.benefit.common.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.support.ApiTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** 다른 주소에 배포된 프론트엔드가 브라우저에서 API를 부를 수 있는지. */
@TestPropertySource(properties = "benefit.cors.allowed-origins=https://front.example, http://localhost:5173")
class CorsApiTest extends ApiTestSupport {

    private static final String FRONT = "https://front.example";

    @Test
    void 허용한_주소의_사전_요청은_로그인_없이_통과한다() throws Exception {
        mockMvc.perform(options("/api/v1/me/document-reviews")
                        .header("Origin", FRONT)
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "authorization,idempotency-key"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", FRONT));
    }

    @Test
    void 목록의_두_번째_주소도_허용한다() throws Exception {
        mockMvc.perform(get("/api/v1/terms").header("Origin", "http://localhost:5173"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }

    @Test
    void 로그인하지_않은_401에도_헤더를_붙여_화면이_오류를_읽게_한다() throws Exception {
        mockMvc.perform(get("/api/v1/me/documents").header("Origin", FRONT))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("Access-Control-Allow-Origin", FRONT));
    }

    @Test
    void 허용하지_않은_주소의_사전_요청에는_허용_헤더가_없어_브라우저가_막는다() throws Exception {
        mockMvc.perform(options("/api/v1/terms")
                        .header("Origin", "https://other.example")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Test
    void 허용하지_않은_주소는_거절하지_않고_헤더만_붙이지_않는다() throws Exception {
        mockMvc.perform(get("/api/v1/terms").header("Origin", "https://other.example"))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }
}
