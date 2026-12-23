package com.example.benefit;

import com.example.benefit.support.ApiTestSupport;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 도커 헬스체크(docker-compose.yml)가 부르는 /actuator/health */
class HealthCheckTest extends ApiTestSupport {

    @Test
    void 헬스체크는_로그인_없이_상태만_준다() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());
    }

    @Test
    void health_말고_다른_actuator_주소는_열지_않는다() throws Exception {
        for (String path : List.of("/actuator", "/actuator/env", "/actuator/beans")) {
            mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
        }
        // 로그인해도 없는 주소다
        mockMvc.perform(get("/actuator/env").with(member(1L))).andExpect(status().isNotFound());
        mockMvc.perform(get("/actuator/beans").with(member(1L))).andExpect(status().isNotFound());
    }
}
