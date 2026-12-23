package com.example.benefit.domain.notice.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.support.ApiTestSupport;
import com.jayway.jsonpath.JsonPath;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** 오늘은 2026-12-17T10:00이다. 공개 API는 실제 시각으로 거르므로 예약 시각은 2037년으로 둔다. */
class NoticeAdminApiTest extends ApiTestSupport {

    private static final String FAR_FUTURE = "2037-01-02T09:00:00+09:00";

    @Test
    void 예약_공지를_등록하면_201이고_상세에_모든_내용이_나온다() throws Exception {
        long fileId = upload("공고문_예시.pdf");
        String response = create(editor("op_kim"), """
                {"title": " 2027학년도 1학기 국가장학금 안내 ", "category": "IMPORTANT", "content": "<b>신청</b>하세요.\\n끝",
                 "link": {"label": "한국장학재단 누리집", "url": "https://www.kosaf.go.kr"}, "attachmentIds": [%d],
                 "pinned": true, "status": "SCHEDULED", "scheduledAt": "2037-01-02T00:00:00Z"}
                """.formatted(fileId))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("SCHEDULED"))
                .andExpect(jsonPath("$.data.version").value(1))
                .andReturn().getResponse().getContentAsString();
        long noticeId = noticeId(response);

        detail(noticeId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.noticeId").value(noticeId))
                .andExpect(jsonPath("$.data.title").value("2027학년도 1학기 국가장학금 안내"))
                .andExpect(jsonPath("$.data.category").value("IMPORTANT"))
                .andExpect(jsonPath("$.data.status").value("SCHEDULED"))
                .andExpect(jsonPath("$.data.pinned").value(true))
                .andExpect(jsonPath("$.data.publishedAt").value(nullValue()))
                .andExpect(jsonPath("$.data.scheduledAt").value("2037-01-02T09:00:00+09:00"))
                .andExpect(jsonPath("$.data.createdByName").value("op_kim"))
                .andExpect(jsonPath("$.data.updatedAt").value("2026-12-17T10:00:00+09:00"))
                .andExpect(jsonPath("$.data.content").value("<b>신청</b>하세요.\n끝"))
                .andExpect(jsonPath("$.data.link.label").value("한국장학재단 누리집"))
                .andExpect(jsonPath("$.data.link.url").value("https://www.kosaf.go.kr"))
                .andExpect(jsonPath("$.data.attachments", hasSize(1)))
                .andExpect(jsonPath("$.data.attachments[0].fileId").value(fileId))
                .andExpect(jsonPath("$.data.attachments[0].fileName").value("공고문_예시.pdf"))
                .andExpect(jsonPath("$.data.version").value(1));
        assertThat(auditLogs("NOTICE", noticeId)).containsExactly("op_kim NOTICE_CREATED");
    }

    @Test
    void 관리자_권한을_받은_회원이_등록하면_회원_이름을_보여준다() throws Exception {
        jdbcClient.sql("""
                        INSERT INTO members (id, provider, provider_id, name, birth_year_month, status, role, created_at, updated_at)
                        VALUES (9001, 'KAKAO', 'op-9001', '김운영', '1990-01', 'ACTIVE', 'ADMIN', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                        """).update();

        long noticeId = noticeId(create(editor("9001"), notice("DRAFT")).andReturn().getResponse().getContentAsString());

        detail(noticeId).andExpect(jsonPath("$.data.createdByName").value("김운영"));
    }

    @Test
    void 게시한_공지만_공개_API에_보인다() throws Exception {
        long published = created(notice("PUBLISHED"));
        long draft = created(notice("DRAFT"));
        long scheduled = created(scheduledNotice());
        long hidden = created(notice("PUBLISHED"));
        changeStatus(hidden, "HIDDEN", 1).andExpect(status().isOk());
        long deleted = created(notice("PUBLISHED"));
        mockMvc.perform(delete("/api/v1/admin/notices/{id}", deleted).with(editor())).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/notices"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].noticeId", contains((int) published)))
                .andExpect(jsonPath("$.data[0].publishedAt").value("2026-12-17T10:00:00+09:00"));
        mockMvc.perform(get("/api/v1/notices/{id}", published)).andExpect(status().isOk());
        for (long notPublic : new long[] {draft, scheduled, hidden, deleted}) {
            mockMvc.perform(get("/api/v1/notices/{id}", notPublic)).andExpect(status().isNotFound());
        }
    }

    @Test
    void 공개_목록은_고정_공지_먼저_그다음_최근에_게시한_순이다() throws Exception {
        long older = created(notice("PUBLISHED"));
        long pinned = created(notice("PUBLISHED"));
        long newer = created(notice("PUBLISHED"));
        setPublishedAt(older, "2026-12-10T09:00:00+09:00");
        setPublishedAt(pinned, "2026-12-01T09:00:00+09:00");
        pin(pinned, true, 1).andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/notices"))
                .andExpect(jsonPath("$.data[*].noticeId", contains((int) pinned, (int) newer, (int) older)));
    }

    @ParameterizedTest
    @CsvSource({
            "DRAFT, SCHEDULED, 200", "DRAFT, PUBLISHED, 200", "DRAFT, HIDDEN, 409", "DRAFT, DRAFT, 409",
            "SCHEDULED, DRAFT, 200", "SCHEDULED, PUBLISHED, 200", "SCHEDULED, HIDDEN, 409", "SCHEDULED, SCHEDULED, 409",
            "PUBLISHED, HIDDEN, 200", "PUBLISHED, DRAFT, 409", "PUBLISHED, SCHEDULED, 409", "PUBLISHED, PUBLISHED, 409",
            "HIDDEN, PUBLISHED, 200", "HIDDEN, DRAFT, 409", "HIDDEN, SCHEDULED, 409", "HIDDEN, HIDDEN, 409"
    })
    void 정해진_상태로만_바꿀_수_있다(String from, String to, int expected) throws Exception {
        long noticeId = created(from.equals("SCHEDULED") ? scheduledNotice() : notice(from.equals("HIDDEN") ? "PUBLISHED" : from));
        int version = 1;
        if (from.equals("HIDDEN")) {
            changeStatus(noticeId, "HIDDEN", version++).andExpect(status().isOk());
        }

        ResultActions result = changeStatus(noticeId, to, version).andExpect(status().is(expected));

        if (expected == 200) {
            result.andExpect(jsonPath("$.data.status").value(to)).andExpect(jsonPath("$.data.version").value(version + 1));
        } else {
            result.andExpect(jsonPath("$.error.code").value("INVALID_STATUS_TRANSITION"));
            detail(noticeId).andExpect(jsonPath("$.data.status").value(from));
        }
    }

    @Test
    void 숨겼다가_다시_게시하면_원래_게시_시각으로_돌아온다() throws Exception {
        long noticeId = created(notice("PUBLISHED"));
        setPublishedAt(noticeId, "2026-12-10T09:00:00+09:00");

        changeStatus(noticeId, "HIDDEN", 1).andExpect(status().isOk());
        detail(noticeId).andExpect(jsonPath("$.data.publishedAt").value("2026-12-10T09:00:00+09:00"));

        changeStatus(noticeId, "PUBLISHED", 2).andExpect(status().isOk());
        detail(noticeId).andExpect(jsonPath("$.data.publishedAt").value("2026-12-10T09:00:00+09:00"));
        mockMvc.perform(get("/api/v1/notices/{id}", noticeId))
                .andExpect(jsonPath("$.data.publishedAt").value("2026-12-10T09:00:00+09:00"));
    }

    @Test
    void 예약을_취소하거나_바로_게시하면_예약_시각은_사라진다() throws Exception {
        long canceled = created(scheduledNotice());
        long publishedNow = created(scheduledNotice());

        changeStatus(canceled, "DRAFT", 1).andExpect(status().isOk());
        changeStatus(publishedNow, "PUBLISHED", 1).andExpect(status().isOk());

        detail(canceled)
                .andExpect(jsonPath("$.data.scheduledAt").value(nullValue()))
                .andExpect(jsonPath("$.data.publishedAt").value(nullValue()));
        detail(publishedNow)
                .andExpect(jsonPath("$.data.scheduledAt").value(nullValue()))
                .andExpect(jsonPath("$.data.publishedAt").value("2026-12-17T10:00:00+09:00"));
    }

    @Test
    void 본문이_없는_임시_저장은_게시할_수_없다() throws Exception {
        long noticeId = created("{\"title\": \"제목만\", \"category\": \"INFO\", \"status\": \"DRAFT\"}");
        detail(noticeId)
                .andExpect(jsonPath("$.data.content").value(nullValue()))
                .andExpect(jsonPath("$.data.link").value(nullValue()))
                .andExpect(jsonPath("$.data.attachments", empty()))
                .andExpect(jsonPath("$.data.pinned").value(false));

        invalid(changeStatus(noticeId, "PUBLISHED", 1), "content", "REQUIRED");
        invalid(changeStatus(noticeId, "SCHEDULED", 1), "content", "REQUIRED");
    }

    @Test
    void 수정하면_내용과_첨부가_바뀌고_상태는_그대로다() throws Exception {
        long first = upload("첫째.pdf");
        long second = upload("둘째.pdf");
        long third = upload("셋째.pdf");
        long noticeId = created("""
                {"title": "처음 제목", "category": "INFO", "content": "처음 본문", "status": "PUBLISHED",
                 "link": {"label": "링크", "url": "https://example.com"}, "attachmentIds": [%d, %d]}
                """.formatted(first, second));

        update(noticeId, """
                {"title": "고친 제목", "category": "UPDATE", "content": "고친 본문", "attachmentIds": [%d, %d], "version": 1}
                """.formatted(third, first))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.noticeId").value(noticeId))
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.data.version").value(2));

        detail(noticeId)
                .andExpect(jsonPath("$.data.title").value("고친 제목"))
                .andExpect(jsonPath("$.data.category").value("UPDATE"))
                .andExpect(jsonPath("$.data.content").value("고친 본문"))
                .andExpect(jsonPath("$.data.link").value(nullValue()))
                .andExpect(jsonPath("$.data.attachments[*].fileId", contains((int) third, (int) first)))
                .andExpect(jsonPath("$.data.publishedAt").value("2026-12-17T10:00:00+09:00"));
        mockMvc.perform(get("/api/v1/notices/{id}", noticeId)).andExpect(jsonPath("$.data.title").value("고친 제목"));
        invalid(update(noticeId, "{\"title\": \"t\", \"category\": \"INFO\", \"content\": \" \", \"version\": 2}"),
                "content", "REQUIRED");
    }

    @Test
    void 다른_운영자가_먼저_고쳤으면_409_VERSION_CONFLICT() throws Exception {
        long noticeId = created(notice("PUBLISHED"));
        pin(noticeId, true, 1).andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(2));

        for (ResultActions stale : List.of(
                update(noticeId, "{\"title\": \"t\", \"category\": \"INFO\", \"content\": \"c\", \"version\": 1}"),
                changeStatus(noticeId, "HIDDEN", 1),
                pin(noticeId, false, 1))) {
            stale.andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("VERSION_CONFLICT"));
        }
        detail(noticeId).andExpect(jsonPath("$.data.version").value(2)).andExpect(jsonPath("$.data.pinned").value(true));
    }

    @Test
    void 상단_고정은_3개까지다() throws Exception {
        long first = created(pinnedNotice("PUBLISHED"));
        created(pinnedNotice("DRAFT"));
        long third = created(notice("PUBLISHED"));
        long fourth = created(notice("PUBLISHED"));
        pin(third, true, 1).andExpect(status().isOk());

        for (ResultActions over : List.of(
                pin(fourth, true, 1),
                create(editor(), pinnedNotice("PUBLISHED")),
                update(fourth, "{\"title\": \"t\", \"category\": \"INFO\", \"content\": \"c\", \"pinned\": true, \"version\": 1}"))) {
            over.andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("PIN_LIMIT_EXCEEDED"));
        }

        // 이미 고정한 공지는 다시 저장할 수 있고, 하나를 풀거나 지우면 자리가 난다
        update(third, "{\"title\": \"t\", \"category\": \"INFO\", \"content\": \"c\", \"pinned\": true, \"version\": 2}")
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/admin/notices/{id}", first).with(editor())).andExpect(status().isNoContent());
        pin(fourth, true, 1).andExpect(status().isOk());
        pin(fourth, false, 2).andExpect(status().isOk());
        create(editor(), pinnedNotice("DRAFT")).andExpect(status().isCreated());
    }

    @Test
    void 삭제하면_204이고_화면에서_사라지지만_기록은_남는다() throws Exception {
        long noticeId = created(notice("PUBLISHED"));

        mockMvc.perform(delete("/api/v1/admin/notices/{id}", noticeId).with(editor("op_lee")))
                .andExpect(status().isNoContent());

        detail(noticeId).andExpect(status().isNotFound()).andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
        list("").andExpect(jsonPath("$.data", empty())).andExpect(jsonPath("$.meta.totalElements").value(0));
        changeStatus(noticeId, "HIDDEN", 2).andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/admin/notices/{id}", noticeId).with(editor())).andExpect(status().isNotFound());
        assertThat(jdbcClient.sql("SELECT title FROM notices WHERE id = :id AND deleted_at IS NOT NULL")
                .param("id", noticeId).query(String.class).list()).hasSize(1);
        assertThat(auditLogs("NOTICE", noticeId)).containsExactly("operator-1 NOTICE_CREATED", "op_lee NOTICE_DELETED");
    }

    @Test
    void 목록은_최근_등록순이고_상태_분류_고정_제목으로_거른다() throws Exception {
        long scholarship = created("{\"title\": \"국가장학금 100% 안내\", \"category\": \"IMPORTANT\", \"content\": \"c\", \"status\": \"PUBLISHED\"}");
        long update = created("{\"title\": \"서비스 업데이트\", \"category\": \"UPDATE\", \"status\": \"DRAFT\", \"pinned\": true}");
        long info = created("{\"title\": \"장학금 안내\", \"category\": \"INFO\", \"content\": \"c\", \"status\": \"PUBLISHED\"}");

        list("")
                .andExpect(jsonPath("$.data[*].noticeId", contains((int) info, (int) update, (int) scholarship)))
                .andExpect(jsonPath("$.data[0].content").doesNotExist())
                .andExpect(jsonPath("$.meta.page").value(0))
                .andExpect(jsonPath("$.meta.size").value(20))
                .andExpect(jsonPath("$.meta.totalElements").value(3));
        list("?status=DRAFT").andExpect(jsonPath("$.data[*].noticeId", contains((int) update)));
        list("?category=INFO").andExpect(jsonPath("$.data[*].noticeId", contains((int) info)));
        list("?pinned=true").andExpect(jsonPath("$.data[*].noticeId", contains((int) update)));
        list("?pinned=false&status=PUBLISHED").andExpect(jsonPath("$.data", hasSize(2)));
        list("?keyword=장학금").andExpect(jsonPath("$.data[*].noticeId", contains((int) info, (int) scholarship)));
        list("?keyword=%").andExpect(jsonPath("$.data[*].noticeId", contains((int) scholarship)));
        list("?keyword= &status=").andExpect(jsonPath("$.data", hasSize(3)));
        list("?page=1&size=2")
                .andExpect(jsonPath("$.data[*].noticeId", contains((int) scholarship)))
                .andExpect(jsonPath("$.meta.totalPages").value(2));
        list("?page=-1&size=500").andExpect(jsonPath("$.meta.page").value(0)).andExpect(jsonPath("$.meta.size").value(50));
        list("?page=" + Integer.MAX_VALUE + "&size=50").andExpect(status().isOk()).andExpect(jsonPath("$.data", hasSize(0)));
        list("?status=NOPE").andExpect(status().isBadRequest());
    }

    @Test
    void 등록_내용이_올바르지_않으면_400() throws Exception {
        invalid(create(editor(), "{\"category\": \"INFO\", \"status\": \"DRAFT\"}"), "title", "REQUIRED");
        invalid(create(editor(), "{\"title\": \" \", \"category\": \"INFO\", \"status\": \"DRAFT\"}"), "title", "REQUIRED");
        invalid(create(editor(), draftWith("\"title\": \"" + "가".repeat(101) + "\"")), "title", "RANGE");
        invalid(create(editor(), "{\"title\": \"t\", \"status\": \"DRAFT\"}"), "category", "REQUIRED");
        invalid(create(editor(), "{\"title\": \"t\", \"category\": \"INFO\"}"), "status", "REQUIRED");
        invalid(create(editor(), "{\"title\": \"t\", \"category\": \"INFO\", \"content\": \"c\", \"status\": \"HIDDEN\"}"),
                "status", "FORMAT");
        create(editor(), "{\"title\": \"t\", \"category\": \"NOPE\", \"status\": \"DRAFT\"}").andExpect(status().isBadRequest());

        invalid(create(editor(), "{\"title\": \"t\", \"category\": \"INFO\", \"status\": \"PUBLISHED\"}"), "content", "REQUIRED");
        invalid(create(editor(), draftWith("\"title\": \"t\", \"content\": \"" + "가".repeat(10_001) + "\"")), "content", "RANGE");

        String scheduled = "{\"title\": \"t\", \"category\": \"INFO\", \"content\": \"c\", \"status\": \"SCHEDULED\"%s}";
        invalid(create(editor(), scheduled.formatted("")), "scheduledAt", "REQUIRED");
        invalid(create(editor(), scheduled.formatted(", \"scheduledAt\": \"2026-12-17T10:00:00+09:00\"")), "scheduledAt", "RANGE");
        invalid(create(editor(), scheduled.formatted(", \"scheduledAt\": \"2038-01-01T00:00:00+09:00\"")), "scheduledAt", "RANGE");

        for (String url : List.of("http://example.com", "javascript:alert(1)", "https://", "example.com", "https://exa mple.com")) {
            invalid(create(editor(), draftWith("\"title\": \"t\", \"link\": {\"label\": \"l\", \"url\": \"" + url + "\"}")),
                    "link.url", "FORMAT");
        }
        invalid(create(editor(), draftWith("\"title\": \"t\", \"link\": {\"url\": \"https://example.com\"}")), "link.label", "REQUIRED");

        long fileId = upload("a.pdf");
        invalid(create(editor(), draftWith("\"title\": \"t\", \"attachmentIds\": [1, 2, 3, 4, 5, 6]")), "attachmentIds", "RANGE");
        invalid(create(editor(), draftWith("\"title\": \"t\", \"attachmentIds\": [" + fileId + ", " + fileId + "]")),
                "attachmentIds[1]", "DUPLICATE");
        invalid(create(editor(), draftWith("\"title\": \"t\", \"attachmentIds\": [" + fileId + ", 999999]")),
                "attachmentIds[1]", "FORMAT");

        assertThat(jdbcClient.sql("SELECT COUNT(*) FROM notices").query(Long.class).single()).isZero();
    }

    @Test
    void 같은_Idempotency_Key로_다시_보내면_처음_등록한_공지를_돌려준다() throws Exception {
        long first = noticeId(createWithKey("op_kim", "key-1").andExpect(status().isCreated()).andReturn()
                .getResponse().getContentAsString());

        createWithKey("op_kim", "key-1").andExpect(status().isCreated()).andExpect(jsonPath("$.data.noticeId").value(first));
        createWithKey("op_kim", " key-1 ").andExpect(jsonPath("$.data.noticeId").value(first));
        assertThat(noticeCount()).isEqualTo(1);

        createWithKey("op_lee", "key-1").andExpect(status().isCreated());
        createWithKey("op_kim", "key-2").andExpect(status().isCreated());
        createWithKey("op_kim", " ").andExpect(status().isCreated());
        createWithKey("op_kim", " ").andExpect(status().isCreated());
        assertThat(noticeCount()).isEqualTo(5);

        invalid(createWithKey("op_kim", "k".repeat(101)), "Idempotency-Key", "RANGE");
    }

    @Test
    void 고정이_꽉_찬_뒤에_같은_키로_다시_보내도_처음_등록한_공지를_돌려준다() throws Exception {
        created(pinnedNotice("DRAFT"));
        created(pinnedNotice("DRAFT"));
        long third = noticeId(createWithKey("op_kim", "pin", pinnedNotice("DRAFT")).andExpect(status().isCreated()).andReturn()
                .getResponse().getContentAsString());

        createWithKey("op_kim", "pin", pinnedNotice("DRAFT"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.noticeId").value(third));
    }

    @Test
    void 회원은_401_권한이_없는_운영자는_403이고_관리자는_보기만_한다() throws Exception {
        long noticeId = created(notice("PUBLISHED"));
        List<MockHttpServletRequestBuilder> reads = List.of(
                get("/api/v1/admin/notices"), get("/api/v1/admin/notices/{id}", noticeId));
        List<MockHttpServletRequestBuilder> writes = List.of(
                post("/api/v1/admin/notices").contentType(MediaType.APPLICATION_JSON).content(notice("DRAFT")),
                put("/api/v1/admin/notices/{id}", noticeId).contentType(MediaType.APPLICATION_JSON).content("{}"),
                patch("/api/v1/admin/notices/{id}/status", noticeId).contentType(MediaType.APPLICATION_JSON).content("{}"),
                patch("/api/v1/admin/notices/{id}/pin", noticeId).contentType(MediaType.APPLICATION_JSON).content("{}"),
                delete("/api/v1/admin/notices/{id}", noticeId));

        for (MockHttpServletRequestBuilder read : reads) {
            mockMvc.perform(read.with(manager("op_boss"))).andExpect(status().isOk());
        }
        for (MockHttpServletRequestBuilder write : writes) {
            mockMvc.perform(write.with(manager("op_boss"))).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
        }
        mockMvc.perform(get("/api/v1/admin/notices").with(approver("op_a"))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/notices").with(member(1L))).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
        mockMvc.perform(get("/api/v1/admin/notices")).andExpect(status().isUnauthorized());
    }

    private static String notice(String status) {
        return "{\"title\": \"공지\", \"category\": \"INFO\", \"content\": \"본문\", \"status\": \"" + status + "\"}";
    }

    private static String pinnedNotice(String status) {
        return notice(status).replace("}", ", \"pinned\": true}");
    }

    private static String scheduledNotice() {
        return notice("SCHEDULED").replace("}", ", \"scheduledAt\": \"" + FAR_FUTURE + "\"}");
    }

    private static String draftWith(String fields) {
        return "{\"category\": \"INFO\", \"status\": \"DRAFT\", " + fields + "}";
    }

    private ResultActions create(RequestPostProcessor operator, String body) throws Exception {
        return mockMvc.perform(post("/api/v1/admin/notices").with(operator)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions createWithKey(String operator, String key) throws Exception {
        return createWithKey(operator, key, notice("DRAFT"));
    }

    private ResultActions createWithKey(String operator, String key, String body) throws Exception {
        return mockMvc.perform(post("/api/v1/admin/notices").with(editor(operator)).header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private long created(String body) throws Exception {
        return noticeId(create(editor(), body).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    private static long noticeId(String response) {
        return ((Number) JsonPath.read(response, "$.data.noticeId")).longValue();
    }

    private ResultActions detail(long noticeId) throws Exception {
        return mockMvc.perform(get("/api/v1/admin/notices/{id}", noticeId).with(editor()));
    }

    private ResultActions list(String query) throws Exception {
        MockHttpServletRequestBuilder request = get("/api/v1/admin/notices").with(editor());
        for (String pair : query.isEmpty() ? new String[0] : query.substring(1).split("&")) {
            request.param(pair.substring(0, pair.indexOf('=')), pair.substring(pair.indexOf('=') + 1));
        }
        return mockMvc.perform(request);
    }

    private ResultActions update(long noticeId, String body) throws Exception {
        return mockMvc.perform(put("/api/v1/admin/notices/{id}", noticeId).with(editor())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions changeStatus(long noticeId, String status, int version) throws Exception {
        return mockMvc.perform(patch("/api/v1/admin/notices/{id}/status", noticeId).with(editor())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\": \"%s\", \"scheduledAt\": \"%s\", \"version\": %d}".formatted(status, FAR_FUTURE, version)));
    }

    private ResultActions pin(long noticeId, boolean pinned, int version) throws Exception {
        return mockMvc.perform(patch("/api/v1/admin/notices/{id}/pin", noticeId).with(editor())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"pinned\": %s, \"version\": %d}".formatted(pinned, version)));
    }

    private static void invalid(ResultActions result, String field, String reason) throws Exception {
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value(field))
                .andExpect(jsonPath("$.error.fieldErrors[0].reason").value(reason));
    }

    private long upload(String fileName) throws Exception {
        String response = mockMvc.perform(multipart("/api/v1/admin/files")
                        .file(new MockMultipartFile("file", fileName, "application/pdf", "%PDF-1.7\n".getBytes()))
                        .with(editor()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.data.fileId")).longValue();
    }

    /** 시각은 앱과 같은 방식(JPA)으로 넣는다. SQL로 직접 넣으면 MySQL에서 9시간 어긋난다. */
    private void setPublishedAt(long noticeId, String publishedAt) {
        entityManager.createQuery("UPDATE AdminNotice n SET n.publishedAt = :publishedAt WHERE n.id = :id")
                .setParameter("publishedAt", OffsetDateTime.parse(publishedAt))
                .setParameter("id", noticeId)
                .executeUpdate();
    }

    private long noticeCount() {
        return jdbcClient.sql("SELECT COUNT(*) FROM notices").query(Long.class).single();
    }
}
