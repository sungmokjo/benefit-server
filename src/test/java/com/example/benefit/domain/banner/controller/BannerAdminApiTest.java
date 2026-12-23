package com.example.benefit.domain.banner.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.support.ApiTestSupport;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

/** 공개 API는 실제 시각으로 노출 기간을 거르므로 기간은 아주 먼 앞뒤로 둔다. */
class BannerAdminApiTest extends ApiTestSupport {

    private static final byte[] PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3};

    @Test
    void 등록하면_노출_기간_안에서만_공개_API에_나온다() throws Exception {
        long image = upload("배너.png", PNG);
        long shown = bannerId(create(body(image, """
                "linkUrl": "https://www.kosaf.go.kr", "startsAt": "1971-01-01T00:00:00+09:00",
                "endsAt": "2037-12-31T23:59:59+09:00", "visible": true, "sortOrder": 2"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.title").value("배너"))
                .andExpect(jsonPath("$.data.imageFileId").value(image))
                .andExpect(jsonPath("$.data.imageUrl").value("/api/v1/files/" + image))
                .andExpect(jsonPath("$.data.altText").value("설명"))
                .andExpect(jsonPath("$.data.linkUrl").value("https://www.kosaf.go.kr"))
                .andExpect(jsonPath("$.data.startsAt").value("1971-01-01T00:00:00+09:00"))
                .andExpect(jsonPath("$.data.endsAt").value("2037-12-31T23:59:59+09:00"))
                .andExpect(jsonPath("$.data.version").value(1)));
        long always = bannerId(create(body(image, "\"linkUrl\": \"/policies?category=HOUSING\", \"visible\": true, \"sortOrder\": 1"))
                .andExpect(jsonPath("$.data.startsAt").value(nullValue()))
                .andExpect(jsonPath("$.data.linkUrl").value("/policies?category=HOUSING")));
        long hidden = bannerId(create(body(image, "\"visible\": false, \"sortOrder\": 0")));
        long notYet = bannerId(create(body(image, "\"startsAt\": \"2037-01-01T00:00:00+09:00\", \"visible\": true, \"sortOrder\": 3")));
        long over = bannerId(create(body(image, "\"endsAt\": \"2020-01-01T00:00:00+09:00\", \"visible\": true, \"sortOrder\": 4")));

        mockMvc.perform(get("/api/v1/banners"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].bannerId", contains((int) always, (int) shown)))
                .andExpect(jsonPath("$.data[0].imageUrl").value("/api/v1/files/" + image));
        mockMvc.perform(get("/api/v1/admin/banners").with(manager("op_boss")))
                .andExpect(jsonPath("$.data[*].bannerId",
                        contains((int) hidden, (int) always, (int) shown, (int) notYet, (int) over)))
                .andExpect(jsonPath("$.meta.totalElements").value(5));
        assertThat(auditLogs("BANNER", shown)).containsExactly("operator-1 BANNER_CHANGED");
    }

    @Test
    void 수정하면_이미지를_바꾸고_빠진_이미지는_지울_수_있다() throws Exception {
        long before = upload("전.png", PNG);
        long after = upload("후.png", PNG);
        long bannerId = bannerId(create(body(before, "\"linkUrl\": \"/a\", \"visible\": true, \"sortOrder\": 1")));

        update(bannerId, body(after, "\"visible\": false, \"sortOrder\": 5, \"version\": 1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.imageUrl").value("/api/v1/files/" + after))
                .andExpect(jsonPath("$.data.linkUrl").value(nullValue()))
                .andExpect(jsonPath("$.data.visible").value(false))
                .andExpect(jsonPath("$.data.sortOrder").value(5))
                .andExpect(jsonPath("$.data.version").value(2));
        mockMvc.perform(delete("/api/v1/admin/files/{id}", before).with(editor())).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/admin/files/{id}", after).with(editor())).andExpect(status().isConflict());
        update(bannerId, body(after, "\"visible\": true, \"sortOrder\": 5, \"version\": 1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("VERSION_CONFLICT"));

        mockMvc.perform(delete("/api/v1/admin/banners/{id}", bannerId).with(editor())).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/admin/banners/{id}", bannerId).with(editor())).andExpect(status().isNotFound());
        update(bannerId, body(after, "\"visible\": true, \"sortOrder\": 5, \"version\": 2")).andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/admin/files/{id}", after).with(editor())).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/admin/banners").with(editor())).andExpect(jsonPath("$.data", empty()));
    }

    @Test
    void 이미지를_올리지_않고_넣은_예전_배너도_보고_고칠_수_있다() throws Exception {
        jdbcClient.sql("""
                        INSERT INTO banners (id, title, image_url, sort_order, active, created_at, updated_at)
                        VALUES (77, '예전 배너', 'https://example.com/a.png', 1, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                        """).update();

        mockMvc.perform(get("/api/v1/admin/banners").with(editor()))
                .andExpect(jsonPath("$.data[0].imageFileId").value(nullValue()))
                .andExpect(jsonPath("$.data[0].imageUrl").value("https://example.com/a.png"))
                .andExpect(jsonPath("$.data[0].altText").value(""))
                .andExpect(jsonPath("$.data[0].version").value(1));
        long image = upload("새.png", PNG);
        update(77, body(image, "\"visible\": true, \"sortOrder\": 1, \"version\": 1"))
                .andExpect(jsonPath("$.data.imageUrl").value("/api/v1/files/" + image));
    }

    @Test
    void 내용이_올바르지_않으면_400() throws Exception {
        long image = upload("배너.png", PNG);
        long pdf = upload("문서.pdf", "%PDF-1.7\n".getBytes());
        String shown = "\"visible\": true, \"sortOrder\": 1";

        invalid(create(body(image, shown).replace("\"altText\": \"설명\", ", "")), "altText", "REQUIRED");
        invalid(create(body(image, shown).replace("설명", " ")), "altText", "REQUIRED");
        invalid(create(body(image, shown).replace("\"imageFileId\": " + image + ", ", "")), "imageFileId", "REQUIRED");
        invalid(create(body(image, "\"visible\": true")), "sortOrder", "REQUIRED");
        invalid(create(body(image, "\"sortOrder\": 1")), "visible", "REQUIRED");
        invalid(create(body(999_999, shown)), "imageFileId", "FORMAT");
        invalid(create(body(pdf, shown)), "imageFileId", "FORMAT");
        invalid(create(body(image, shown + ", \"startsAt\": \"2027-01-01T00:00:00+09:00\", \"endsAt\": \"2027-01-01T00:00:00+09:00\"")),
                "endsAt", "RANGE");
        invalid(create(body(image, shown + ", \"endsAt\": \"2099-12-31T23:59:59+09:00\"")), "endsAt", "RANGE");
        invalid(create(body(image, shown + ", \"startsAt\": \"1970-01-01T00:00:00Z\"")), "startsAt", "RANGE");
        for (String url : List.of("http://example.com", "//example.com", "/\\\\example.com", "javascript:alert(1)", "policies", "/a b")) {
            invalid(create(body(image, shown + ", \"linkUrl\": \"" + url + "\"")), "linkUrl", "FORMAT");
        }
        create(body(image, shown + ", \"linkUrl\": \"/\"")).andExpect(status().isCreated());
        create(body(image, shown + ", \"linkUrl\": \"\"")).andExpect(jsonPath("$.data.linkUrl").value(nullValue()));
    }

    @Test
    void 편집자만_고칠_수_있다() throws Exception {
        long image = upload("배너.png", PNG);
        String body = body(image, "\"visible\": true, \"sortOrder\": 1");
        long bannerId = bannerId(create(body));

        mockMvc.perform(post("/api/v1/admin/banners").with(manager("op_boss"))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        mockMvc.perform(put("/api/v1/admin/banners/{id}", bannerId).with(manager("op_boss"))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/admin/banners/{id}", bannerId).with(manager("op_boss"))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/banners").with(member(1L))).andExpect(status().isUnauthorized());
    }

    private static String body(long imageFileId, String rest) {
        return "{\"title\": \"배너\", \"imageFileId\": " + imageFileId + ", \"altText\": \"설명\", " + rest + "}";
    }

    private ResultActions create(String body) throws Exception {
        return mockMvc.perform(post("/api/v1/admin/banners").with(editor()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions update(long bannerId, String body) throws Exception {
        return mockMvc.perform(put("/api/v1/admin/banners/{id}", bannerId).with(editor())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static long bannerId(ResultActions created) throws Exception {
        String response = created.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.data.bannerId")).longValue();
    }

    private long upload(String fileName, byte[] content) throws Exception {
        String response = mockMvc.perform(multipart("/api/v1/admin/files")
                        .file(new MockMultipartFile("file", fileName, null, content)).with(editor()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.data.fileId")).longValue();
    }

    private static void invalid(ResultActions result, String field, String reason) throws Exception {
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value(field))
                .andExpect(jsonPath("$.error.fieldErrors[0].reason").value(reason));
    }
}
