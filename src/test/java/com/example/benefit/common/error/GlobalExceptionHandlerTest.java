package com.example.benefit.common.error;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.support.ApiTestSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;

/** 서버 잘못이 아닌 요청 오류는 500이 아니라 4xx로 답한다. */
class GlobalExceptionHandlerTest extends ApiTestSupport {

    @Test
    void JSON을_받는_API에_다른_형식으로_보내면_415로_답한다() throws Exception {
        mockMvc.perform(post("/api/v1/income/ratio").contentType(MediaType.TEXT_PLAIN).content("a=1"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.error.code").value("UNSUPPORTED_MEDIA_TYPE"));
        mockMvc.perform(post("/api/v1/income/ratio").content("{}"))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void 파일을_받는_API에_JSON으로_보내면_415로_답한다() throws Exception {
        mockMvc.perform(post("/api/v1/me/document-reviews").with(member(1L))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.error.code").value("UNSUPPORTED_MEDIA_TYPE"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"application/xml", "garbage"})
    void 줄_수_없는_응답_형식을_달라고_하면_406으로_답한다(String accept) throws Exception {
        mockMvc.perform(get("/api/v1/faqs").header("Accept", accept)).andExpect(status().isNotAcceptable());
    }
}
