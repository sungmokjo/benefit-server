package com.example.benefit.domain.eligibility.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.support.ApiTestSupport;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** 받고 있거나 신청한 정책이 바뀌면 중복 수혜 판정이 달라지므로 다시 판정한다. */
class TrackedPolicyRejudgeTest extends ApiTestSupport {

    private static final String APPLICATIONS = "/api/v1/me/applications";
    private static final String RECEIVED = "/api/v1/me/received-benefits";

    @Test
    void 신청_이력을_넣거나_지우거나_탈락으로_바꾸면_다시_판정한다() throws Exception {
        long policyId = insertPolicy("희망장학금");

        int applicationId = send(post(APPLICATIONS), "{\"policyId\": %d, \"status\": \"PREPARING\"}".formatted(policyId));
        assertThat(takeJobs()).containsExactly("TRACKED_POLICY_CHANGED");

        send(patch(APPLICATIONS + "/" + applicationId), "{\"status\": \"NOT_SELECTED\"}");
        assertThat(takeJobs()).containsExactly("TRACKED_POLICY_CHANGED");

        send(patch(APPLICATIONS + "/" + applicationId), "{\"status\": \"PAID\"}");
        assertThat(takeJobs()).containsExactly("TRACKED_POLICY_CHANGED");

        mockMvc.perform(delete(APPLICATIONS + "/" + applicationId).with(member(1L))).andExpect(status().is2xxSuccessful());
        assertThat(takeJobs()).containsExactly("TRACKED_POLICY_CHANGED");
    }

    @Test
    void 신청_중인_정책이_그대로면_다시_판정하지_않는다() throws Exception {
        long policyId = insertPolicy("희망장학금");
        int applicationId = send(post(APPLICATIONS), "{\"policyId\": %d, \"status\": \"PREPARING\"}".formatted(policyId));
        int rejectedId = send(post(APPLICATIONS), "{\"policyId\": %d, \"status\": \"APPLIED\"}".formatted(insertPolicy("푸른장학금")));
        send(patch(APPLICATIONS + "/" + rejectedId), "{\"status\": \"NOT_SELECTED\"}");
        takeJobs();

        send(patch(APPLICATIONS + "/" + applicationId), "{\"status\": \"APPLIED\"}");
        send(patch(APPLICATIONS + "/" + applicationId), "{\"memo\": \"서류 냄\"}");
        mockMvc.perform(delete(APPLICATIONS + "/" + rejectedId).with(member(1L))).andExpect(status().is2xxSuccessful());
        mockMvc.perform(delete(APPLICATIONS + "/999999").with(member(1L))).andExpect(status().is2xxSuccessful());

        assertThat(takeJobs()).isEmpty();
    }

    @Test
    void 수령_혜택을_넣거나_지우면_다시_판정한다() throws Exception {
        long policyId = insertPolicy("희망장학금");

        int linked = send(post(RECEIVED), "{\"policyId\": %d, \"policyName\": \"희망장학금\", \"amount\": 1000}".formatted(policyId));
        assertThat(takeJobs()).containsExactly("TRACKED_POLICY_CHANGED");
        send(patch(RECEIVED + "/" + linked), "{\"amount\": 2000}");
        assertThat(takeJobs()).isEmpty();
        mockMvc.perform(delete(RECEIVED + "/" + linked).with(member(1L))).andExpect(status().is2xxSuccessful());
        assertThat(takeJobs()).containsExactly("TRACKED_POLICY_CHANGED");

        // 목록에 없어 이름만 적은 혜택도 판정에 쓴다
        int named = send(post(RECEIVED), "{\"policyName\": \"동네 장학금\"}");
        assertThat(takeJobs()).containsExactly("TRACKED_POLICY_CHANGED");
        mockMvc.perform(delete(RECEIVED + "/" + named).with(member(1L))).andExpect(status().is2xxSuccessful());
        assertThat(takeJobs()).containsExactly("TRACKED_POLICY_CHANGED");

        // 금액만 적은 기록은 무엇을 받았는지 몰라 쓰지 않는다
        int unknown = send(post(RECEIVED), "{\"amount\": 1000}");
        mockMvc.perform(delete(RECEIVED + "/" + unknown).with(member(1L))).andExpect(status().is2xxSuccessful());
        assertThat(takeJobs()).isEmpty();
    }

    /** 요청을 보내고 만든(고친) 것의 번호를 준다. */
    private int send(MockHttpServletRequestBuilder request, String body) throws Exception {
        String response = mockMvc.perform(request.with(member(1L)).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is2xxSuccessful())
                .andReturn().getResponse().getContentAsString();
        Map<String, Object> data = JsonPath.read(response, "$.data");
        return (Integer) data.getOrDefault("applicationId", data.get("receivedId"));
    }

    /** 기다리는 판정 작업의 계기를 읽고 비운다. */
    private List<String> takeJobs() {
        List<String> reasons = jdbcClient.sql("SELECT trigger_reason FROM eligibility_jobs WHERE member_id = 1").query(String.class).list();
        jdbcClient.sql("DELETE FROM eligibility_jobs").update();
        return reasons;
    }
}
