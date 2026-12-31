package com.example.benefit.common.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.support.ApiTestSupport;
import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.MediaType;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** 회원 한 명이 보내고 쌓아 둘 수 있는 양의 상한. */
class InputLimitsApiTest extends ApiTestSupport {

    private static final String APPLICATIONS = "/api/v1/me/applications";
    private static final String RECEIVED = "/api/v1/me/received-benefits";
    private static final String INQUIRIES = "/api/v1/me/inquiries";

    @Test
    void 메모는_1000자까지_적을_수_있다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원");
        String longest = "가".repeat(1000);
        String tooLong = longest + "가";

        send(post(APPLICATIONS), "{\"policyId\": %d, \"memo\": \"%s\"}".formatted(policyId, longest)).andExpect(status().isCreated());
        send(post(RECEIVED), "{\"amount\": 1000, \"memo\": \"%s\"}".formatted(longest)).andExpect(status().isCreated());
        long applicationId = jdbcClient.sql("SELECT MAX(id) FROM applications").query(Long.class).single();
        long receivedId = jdbcClient.sql("SELECT MAX(id) FROM received_benefits").query(Long.class).single();

        refused(post(APPLICATIONS), "{\"policyId\": %d, \"memo\": \"%s\"}".formatted(policyId, tooLong), "memo");
        refused(patch(APPLICATIONS + "/" + applicationId), "{\"memo\": \"%s\"}".formatted(tooLong), "memo");
        refused(post(RECEIVED), "{\"amount\": 1000, \"memo\": \"%s\"}".formatted(tooLong), "memo");
        refused(patch(RECEIVED + "/" + receivedId), "{\"memo\": \"%s\"}".formatted(tooLong), "memo");
    }

    @Test
    void 신청_이력과_받은_지원은_500개까지_남길_수_있다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원");
        for (long memberId : new long[] {1L, 2L}) {
            int records = memberId == 1L ? 499 : 1;
            jdbcClient.sql("""
                            INSERT INTO applications (member_id, policy_id, status, created_at, updated_at)
                            SELECT :memberId, :policyId, 'PREPARING', :now, :now FROM SYSTEM_RANGE(1, :records)
                            """)
                    .param("memberId", memberId).param("policyId", policyId).param("now", NOW).param("records", records).update();
            jdbcClient.sql("""
                            INSERT INTO received_benefits (member_id, amount, created_at, updated_at)
                            SELECT :memberId, 1000, :now, :now FROM SYSTEM_RANGE(1, :records)
                            """)
                    .param("memberId", memberId).param("now", NOW).param("records", records).update();
        }
        String application = "{\"policyId\": %d}".formatted(policyId);

        send(post(APPLICATIONS), application).andExpect(status().isCreated());
        send(post(APPLICATIONS), application).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("RECORD_LIMIT_EXCEEDED"));
        send(post(RECEIVED), "{\"amount\": 1000}").andExpect(status().isCreated());
        send(post(RECEIVED), "{\"amount\": 1000}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("RECORD_LIMIT_EXCEEDED"));

        mockMvc.perform(json(post(APPLICATIONS), application).with(member(2L))).andExpect(status().isCreated());
        mockMvc.perform(json(post(RECEIVED), "{\"amount\": 1000}").with(member(2L))).andExpect(status().isCreated());
    }

    @Test
    void 답변을_기다리는_문의는_20개까지고_답변을_받으면_다시_남길_수_있다() throws Exception {
        String inquiry = "{\"category\": \"ETC\", \"title\": \"문의\", \"content\": \"내용\"}";
        for (int i = 0; i < 20; i++) {
            send(post(INQUIRIES), inquiry).andExpect(status().isCreated());
        }

        send(post(INQUIRIES), inquiry).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("INQUIRY_LIMIT_EXCEEDED"));
        mockMvc.perform(json(post(INQUIRIES), inquiry).with(member(2L))).andExpect(status().isCreated());

        long first = jdbcClient.sql("SELECT MIN(id) FROM inquiries WHERE member_id = 1").query(Long.class).single();
        mockMvc.perform(json(put("/api/v1/admin/inquiries/" + first + "/answer"), "{\"answer\": \"답변\"}").with(editor()))
                .andExpect(status().isOk());
        send(post(INQUIRIES), inquiry).andExpect(status().isCreated());
    }

    @Test
    void 알림은_한_번에_100개까지_읽음_처리한다() throws Exception {
        String read = "/api/v1/me/notifications/read";

        send(patch(read), "{\"notificationIds\": [%s1]}".formatted("1,".repeat(99))).andExpect(status().isOk());
        refused(patch(read), "{\"notificationIds\": [%s1]}".formatted("1,".repeat(100)), "notificationIds");
    }

    @Test
    void 본문이_1MB를_넘는_요청은_읽지_않고_거절한다() throws Exception {
        String body = "{\"answers\": {\"BASIC\": {\"gender\": \"%s\"}}}";
        int rest = body.formatted("").length();

        send(patch("/api/v1/me/profile"), body.formatted("a".repeat(RequestBodyLimitAdvice.MAX_BYTES - rest)))
                .andExpect(status().isBadRequest());
        send(patch("/api/v1/me/profile"), body.formatted("a".repeat(RequestBodyLimitAdvice.MAX_BYTES - rest + 1)))
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.error.code").value("REQUEST_TOO_LARGE"));
    }

    @Test
    void 크기를_알리지_않은_본문도_1MB까지만_읽는다() throws IOException {
        RequestBodyLimitAdvice advice = new RequestBodyLimitAdvice();
        byte[] largest = new byte[RequestBodyLimitAdvice.MAX_BYTES];

        HttpInputMessage read = advice.beforeBodyRead(new MockHttpInputMessage(largest), null, null, null);
        assertThat(read.getBody().readAllBytes()).hasSameSizeAs(largest);

        ApiException error = catchThrowableOfType(ApiException.class, () -> advice.beforeBodyRead(
                new MockHttpInputMessage(new byte[RequestBodyLimitAdvice.MAX_BYTES + 1]), null, null, null));
        assertThat(error.errorCode()).isEqualTo(ErrorCode.REQUEST_TOO_LARGE);
    }

    private void refused(MockHttpServletRequestBuilder request, String body, String field) throws Exception {
        send(request, body).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value(field))
                .andExpect(jsonPath("$.error.fieldErrors[0].reason").value("RANGE"));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String body) throws Exception {
        return mockMvc.perform(json(request, body).with(member(1L)));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }
}
