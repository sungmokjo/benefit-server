package com.example.benefit.domain.referencevalue.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.support.ApiTestSupport;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class ReferenceValueAdminApiTest extends ApiTestSupport {

    /** 테스트용 2028년 값(실제 고시값 아님) */
    private static final String DRAFT_2028 = """
            {
              "refType": "MEDIAN_INCOME",
              "year": 2028,
              "rows": [
                {"householdSize": 4, "amount": 7300000},
                {"householdSize": 1, "amount": 2900000}
              ],
              "effectiveFrom": "2028-01-01",
              "effectiveTo": "2028-12-31",
              "sourceUrl": "https://www.mohw.go.kr",
              "announcedAt": "2027-08-01"
            }
            """;

    @Test
    void 목록은_시드된_2026_2027년_기준중위소득을_승인_정보와_함께_준다() throws Exception {
        mockMvc.perform(get("/api/v1/admin/reference-values")
                        .param("refType", "MEDIAN_INCOME")
                        .with(editor()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(2)))
                .andExpect(jsonPath("$.data.items[0].year").value(2027))
                .andExpect(jsonPath("$.data.items[0].refType").value("MEDIAN_INCOME"))
                .andExpect(jsonPath("$.data.items[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.items[0].effectiveFrom").value("2027-01-01"))
                .andExpect(jsonPath("$.data.items[0].effectiveTo").value("2027-12-31"))
                .andExpect(jsonPath("$.data.items[0].rows").value(7))
                .andExpect(jsonPath("$.data.items[0].sourceUrl").value("https://www.mohw.go.kr"))
                .andExpect(jsonPath("$.data.items[0].announcedAt").value(nullValue()))
                .andExpect(jsonPath("$.data.items[0].createdBy").value("seed"))
                .andExpect(jsonPath("$.data.items[0].createdByName").value("시스템"))
                .andExpect(jsonPath("$.data.items[0].approvedBy").value("seed"))
                .andExpect(jsonPath("$.data.items[0].approvedByName").value("시스템"))
                .andExpect(jsonPath("$.data.items[1].year").value(2026));
    }

    @Test
    void 등록하면_초안이고_다른_운영자가_승인하면_활성화돼_기준표에_나온다() throws Exception {
        long referenceId = create(editor("op_kim"), DRAFT_2028)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andReturn().getResponse().getContentAsString()
                .transform(body -> ((Number) JsonPath.read(body, "$.data.referenceId")).longValue());

        mockMvc.perform(get("/api/v1/admin/reference-values").param("status", "DRAFT").with(editor()))
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].referenceId").value(referenceId))
                .andExpect(jsonPath("$.data.items[0].rows").value(2))
                .andExpect(jsonPath("$.data.items[0].announcedAt").value("2027-08-01"))
                .andExpect(jsonPath("$.data.items[0].createdBy").value("op_kim"))
                .andExpect(jsonPath("$.data.items[0].createdAt").value("2026-12-17T10:00:00+09:00"))
                .andExpect(jsonPath("$.data.items[0].approvedBy").value(nullValue()));

        // 승인 전에는 기준표에 나오지 않는다
        mockMvc.perform(get("/api/v1/reference-values/median-income").param("years", "2028"))
                .andExpect(jsonPath("$.data.years", hasSize(0)));

        approve(approver("op_lee"), referenceId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.referenceId").value(referenceId))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.reJudgmentQueued.policies").value(0))
                .andExpect(jsonPath("$.data.reJudgmentQueued.users").value(0));
        assertThat(jdbcClient.sql("""
                        SELECT actor FROM audit_logs
                        WHERE action = 'REFERENCE_APPROVED' AND target_type = 'REFERENCE_VALUE' AND target_id = :id
                        """)
                .param("id", String.valueOf(referenceId)).query(String.class).list()).containsExactly("op_lee");

        mockMvc.perform(get("/api/v1/admin/reference-values").param("year", "2028").with(approver("op_lee")))
                .andExpect(jsonPath("$.data.items[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.items[0].approvedBy").value("op_lee"))
                .andExpect(jsonPath("$.data.items[0].approvedAt").value("2026-12-17T10:00:00+09:00"));

        mockMvc.perform(get("/api/v1/reference-values/median-income").param("years", "2028"))
                .andExpect(jsonPath("$.data.years[0].year").value(2028))
                .andExpect(jsonPath("$.data.years[0].rows[0].householdSize").value(1))
                .andExpect(jsonPath("$.data.years[0].rows[0].amount").value(2900000))
                .andExpect(jsonPath("$.data.years[0].rows[1].householdSize").value(4));
    }

    @Test
    void 승인_담당자는_승인하기_전에_초안의_금액을_본다() throws Exception {
        long referenceId = createdId(editor("op_kim"),
                DRAFT_2028.replace("\"amount\": 2900000", "\"amount\": 2900000, \"halfAmount\": 1450000"));

        detail(approver("op_lee"), referenceId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.referenceId").value(referenceId))
                .andExpect(jsonPath("$.data.refType").value("MEDIAN_INCOME"))
                .andExpect(jsonPath("$.data.year").value(2028))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.effectiveFrom").value("2028-01-01"))
                .andExpect(jsonPath("$.data.effectiveTo").value("2028-12-31"))
                .andExpect(jsonPath("$.data.sourceUrl").value("https://www.mohw.go.kr"))
                .andExpect(jsonPath("$.data.announcedAt").value("2027-08-01"))
                .andExpect(jsonPath("$.data.createdBy").value("op_kim"))
                .andExpect(jsonPath("$.data.createdAt").value("2026-12-17T10:00:00+09:00"))
                .andExpect(jsonPath("$.data.approvedBy").value(nullValue()))
                .andExpect(jsonPath("$.data.rows", hasSize(2)))
                .andExpect(jsonPath("$.data.rows[0].householdSize").value(1))
                .andExpect(jsonPath("$.data.rows[0].amount").value(2900000))
                .andExpect(jsonPath("$.data.rows[0].halfAmount").value(1450000))
                .andExpect(jsonPath("$.data.rows[1].householdSize").value(4))
                .andExpect(jsonPath("$.data.rows[1].amount").value(7300000))
                .andExpect(jsonPath("$.data.rows[1].halfAmount").value(nullValue()));
    }

    @Test
    void 등록자와_승인자는_번호와_이름을_함께_주고_이름이_없으면_번호를_이름_자리에_준다() throws Exception {
        insertAdmin(9001L, "김운영");
        insertAdmin(9002L, null);
        long referenceId = createdId(editor("9001"), DRAFT_2028);
        detail(editor(), referenceId)
                .andExpect(jsonPath("$.data.approvedBy").value(nullValue()))
                .andExpect(jsonPath("$.data.approvedByName").value(nullValue()));
        approve(approver("9002"), referenceId).andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/admin/reference-values").param("year", "2028").with(editor()))
                .andExpect(jsonPath("$.data.items[0].createdBy").value("9001"))
                .andExpect(jsonPath("$.data.items[0].createdByName").value("김운영"))
                .andExpect(jsonPath("$.data.items[0].approvedBy").value("9002"))
                .andExpect(jsonPath("$.data.items[0].approvedByName").value("9002"));
        detail(editor(), referenceId)
                .andExpect(jsonPath("$.data.createdBy").value("9001"))
                .andExpect(jsonPath("$.data.createdByName").value("김운영"))
                .andExpect(jsonPath("$.data.approvedBy").value("9002"))
                .andExpect(jsonPath("$.data.approvedByName").value("9002"));
    }

    private void insertAdmin(long memberId, String name) {
        jdbcClient.sql("""
                        INSERT INTO members (id, provider, provider_id, name, birth_year_month, status, role, created_at, updated_at)
                        VALUES (:id, 'KAKAO', :providerId, :name, '1990-01', 'ACTIVE', 'ADMIN', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                        """)
                .param("id", memberId).param("providerId", "op-" + memberId).param("name", name).update();
    }

    @Test
    void 학자금_지원구간_경곗값은_구간과_함께_본다() throws Exception {
        long referenceId = createdId(editor("op_kim"), """
                {"refType": "KOSAF_BRACKET_BOUNDARY", "year": 2028,
                 "rows": [{"householdSize": 4, "bracket": "GA", "amount": 2100000}],
                 "effectiveFrom": "2028-01-01", "effectiveTo": "2028-12-31",
                 "sourceUrl": "https://www.kosaf.go.kr", "announcedAt": "2027-08-01"}
                """);

        detail(editor("op_kim"), referenceId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rows[0].bracket").value("GA"))
                .andExpect(jsonPath("$.data.rows[0].amount").value(2100000));
    }

    @Test
    void 기준값_상세는_운영자만_보고_없는_기준값은_404() throws Exception {
        long referenceId = createdId(editor("op_kim"), DRAFT_2028);

        mockMvc.perform(get("/api/v1/admin/reference-values/{referenceId}", referenceId))
                .andExpect(status().isUnauthorized());
        detail(member(1L), referenceId).andExpect(status().isUnauthorized());
        detail(approver("op_lee"), 999_999L)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
    }

    @Test
    void 등록자가_직접_승인하면_403_SAME_REVIEWER_NOT_ALLOWED() throws Exception {
        long referenceId = createdId(editor("op_kim"), DRAFT_2028);

        approve(approver("op_kim"), referenceId)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("SAME_REVIEWER_NOT_ALLOWED"));
    }

    @Test
    void 승인_권한이_없으면_승인할_수_없고_회원은_목록도_볼_수_없다() throws Exception {
        long referenceId = createdId(editor("op_kim"), DRAFT_2028);

        approve(editor("op_lee"), referenceId)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
        mockMvc.perform(get("/api/v1/admin/reference-values").with(member(1L)))
                .andExpect(status().isUnauthorized());
        create(approver("op_lee"), DRAFT_2028)
                .andExpect(status().isForbidden());
    }

    @Test
    void 이미_활성화된_기준을_다시_승인하면_409_REFERENCE_NOT_DRAFT() throws Exception {
        long seeded2026 = jdbcClient.sql("SELECT id FROM reference_values WHERE base_year = 2026")
                .query(Long.class).single();

        approve(approver("op_lee"), seeded2026)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("REFERENCE_NOT_DRAFT"));
    }

    @Test
    void 없는_기준값을_승인하면_404() throws Exception {
        approve(approver("op_lee"), 999_999L)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
    }

    @Test
    void 출처_고시일_적용_기간이_없으면_422_EVIDENCE_REQUIRED() throws Exception {
        create(editor(), """
                {"refType": "MEDIAN_INCOME", "year": 2028, "rows": [{"householdSize": 1, "amount": 2900000}],
                 "sourceUrl": " "}
                """)
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.error.code").value("EVIDENCE_REQUIRED"))
                .andExpect(jsonPath("$.error.fieldErrors[*].field")
                        .value(containsInAnyOrder("sourceUrl", "announcedAt", "effectiveFrom", "effectiveTo")));
    }

    @Test
    void 같은_유형의_활성_기준과_적용_기간이_겹치면_409() throws Exception {
        create(editor(), DRAFT_2028.replace("\"2028-01-01\"", "\"2027-07-01\""))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("REFERENCE_PERIOD_OVERLAP"));
    }

    @Test
    void 겹치는_초안_둘_중_하나가_승인되면_나머지는_승인할_수_없다() throws Exception {
        long first = createdId(editor("op_kim"), DRAFT_2028);
        long second = createdId(editor("op_park"), DRAFT_2028);

        approve(approver("op_lee"), first).andExpect(status().isOk());
        approve(approver("op_lee"), second)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("REFERENCE_PERIOD_OVERLAP"));
    }

    @Test
    void 행과_적용_기간이_올바르지_않으면_400() throws Exception {
        create(editor(), DRAFT_2028.replace("\"householdSize\": 1", "\"householdSize\": 4"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("rows[1].householdSize"))
                .andExpect(jsonPath("$.error.fieldErrors[0].reason").value("DUPLICATE"));

        create(editor(), DRAFT_2028.replace("\"householdSize\": 1,", "\"householdSize\": 1, \"bracket\": \"GA\","))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("rows[1].bracket"));

        create(editor(), DRAFT_2028.replace("\"householdSize\": 1", "\"householdSize\": 11"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("rows[1].householdSize"))
                .andExpect(jsonPath("$.error.fieldErrors[0].reason").value("RANGE"));

        create(editor(), DRAFT_2028.replace("\"effectiveTo\": \"2028-12-31\"", "\"effectiveTo\": \"2027-12-31\""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("effectiveTo"));

        create(editor(), DRAFT_2028.replace("\"amount\": 2900000", "\"amount\": 2900000, \"halfAmount\": 1400000"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("rows[1].halfAmount"));

        create(editor(), DRAFT_2028.replace("https://www.mohw.go.kr", "mohw.go.kr"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("sourceUrl"));
    }

    @Test
    void 학자금_지원구간_경곗값은_행마다_구간이_있어야_한다() throws Exception {
        String kosaf = DRAFT_2028.replace("MEDIAN_INCOME", "KOSAF_BRACKET_BOUNDARY");

        create(editor(), kosaf)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("rows[0].bracket"))
                .andExpect(jsonPath("$.error.fieldErrors[0].reason").value("REQUIRED"));

        create(editor(), kosaf
                .replace("\"householdSize\": 4,", "\"householdSize\": 4, \"bracket\": \"GA\",")
                .replace("\"householdSize\": 1,", "\"householdSize\": 4, \"bracket\": \"NA\","))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("DRAFT"));
    }

    private ResultActions create(RequestPostProcessor operator, String body) throws Exception {
        return mockMvc.perform(post("/api/v1/admin/reference-values")
                .with(operator)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private long createdId(RequestPostProcessor operator, String body) throws Exception {
        String response = create(operator, body)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.data.referenceId")).longValue();
    }

    private ResultActions detail(RequestPostProcessor who, long referenceId) throws Exception {
        return mockMvc.perform(get("/api/v1/admin/reference-values/{referenceId}", referenceId).with(who));
    }

    private ResultActions approve(RequestPostProcessor approver, long referenceId) throws Exception {
        return mockMvc.perform(post("/api/v1/admin/reference-values/{referenceId}/approve", referenceId)
                .with(approver));
    }
}
