package com.example.benefit.received;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.support.ApiTestSupport;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** 받은 지원을 검색해 고르거나 이름만 적어 저장한다(API-064~066). */
class ReceivedBenefitApiTest extends ApiTestSupport {

    private static final String RECEIVED = "/api/v1/me/received-benefits";

    @Test
    void 정책만_골라도_저장되고_정책_이름을_채운다() throws Exception {
        long policyId = insertPolicy("구직급여");

        create("{\"policyId\": %d}".formatted(policyId))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.policyId").value(policyId))
                .andExpect(jsonPath("$.data.policyName").value("구직급여"))
                .andExpect(jsonPath("$.data.amount").doesNotExist());

        // 정책 이름은 300자까지 있을 수 있다
        create("{\"policyId\": %d}".formatted(insertPolicy("가".repeat(300))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.policyName").value("가".repeat(300)));
    }

    @Test
    void 이름만_적어도_저장되고_금액은_나중에_적을_수_있다() throws Exception {
        int id = JsonPath.read(create("{\"policyName\": \"  교내 성적장학금 \"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.policyName").value("교내 성적장학금"))
                .andReturn().getResponse().getContentAsString(), "$.data.receivedId");
        create("{\"policyName\": \"동네 장학금\", \"amount\": 300000}").andExpect(status().isCreated());

        // 금액을 적지 않은 것은 누적액에 더하지 않는다
        mockMvc.perform(get(RECEIVED).with(member(1L)))
                .andExpect(jsonPath("$.data.items", hasSize(2)))
                .andExpect(jsonPath("$.data.totalAmount").value(300000));

        mockMvc.perform(patch(RECEIVED + "/" + id).with(member(1L)).contentType(MediaType.APPLICATION_JSON).content("{\"amount\": 200000}"))
                .andExpect(jsonPath("$.data.amount").value(200000));
        mockMvc.perform(get(RECEIVED).with(member(1L))).andExpect(jsonPath("$.data.totalAmount").value(500000));
    }

    @Test
    void 무엇을_받았는지_알_수_없거나_잘못된_값은_받지_않는다() throws Exception {
        create("{}").andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
        create("{\"policyName\": \"  \"}").andExpect(status().isBadRequest());
        create("{\"policyName\": \"%s\"}".formatted("가".repeat(301))).andExpect(status().isBadRequest());
        create("{\"policyName\": \"동네 장학금\", \"amount\": -1}").andExpect(status().isBadRequest());
        create("{\"policyId\": 999999}").andExpect(status().isNotFound()).andExpect(jsonPath("$.error.code").value("POLICY_NOT_FOUND"));

        // 금액만 적은 기록은 지금까지처럼 받는다
        create("{\"amount\": 1000}").andExpect(status().isCreated());
    }

    private ResultActions create(String body) throws Exception {
        return mockMvc.perform(post(RECEIVED).with(member(1L)).contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
