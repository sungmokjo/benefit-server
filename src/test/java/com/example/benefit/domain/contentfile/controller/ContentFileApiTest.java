package com.example.benefit.domain.contentfile.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.support.ApiTestSupport;
import com.jayway.jsonpath.JsonPath;
import java.text.Normalizer;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class ContentFileApiTest extends ApiTestSupport {

    private static final byte[] PDF = "%PDF-1.7\n본문".getBytes();
    private static final byte[] PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3};
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3};

    @Test
    void 파일을_올리면_201이고_감사_로그가_남는다() throws Exception {
        String response = upload(editor("op_kim"), "공고문_예시.pdf", PDF)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.fileName").value("공고문_예시.pdf"))
                .andExpect(jsonPath("$.data.size").value(PDF.length))
                .andExpect(jsonPath("$.data.contentType").value("application/pdf"))
                .andReturn().getResponse().getContentAsString();

        assertThat(auditLogs("FILE", fileId(response))).containsExactly("op_kim FILE_UPLOADED");
        upload(editor(), "사진.JPG", JPEG).andExpect(jsonPath("$.data.contentType").value("image/jpeg"));
        upload(editor(), "사진.jpeg", JPEG).andExpect(jsonPath("$.data.contentType").value("image/jpeg"));
        upload(editor(), "그림.png", PNG).andExpect(jsonPath("$.data.contentType").value("image/png"));
    }

    @ParameterizedTest
    @CsvSource({"문서.pdf, PNG", "그림.png, PDF", "그림.jpg, PNG", "문서.hwp, PDF", "문서, PDF", "문서.pdf, TEXT", "문서.pdf.exe, PDF"})
    void 확장자와_실제_내용이_허용한_형식이_아니면_415(String fileName, String content) throws Exception {
        byte[] bytes = switch (content) {
            case "PNG" -> PNG;
            case "PDF" -> PDF;
            default -> "그냥 글".getBytes();
        };

        upload(editor(), fileName, bytes)
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.error.code").value("UNSUPPORTED_FILE_TYPE"));
        assertThat(fileCount()).isZero();
    }

    @Test
    void 파일이_10MB를_넘으면_413_비었거나_없으면_400() throws Exception {
        int limit = 10 * 1024 * 1024;
        upload(editor(), "딱.pdf", Arrays.copyOf(PDF, limit)).andExpect(status().isCreated());
        upload(editor(), "넘침.pdf", Arrays.copyOf(PDF, limit + 1))
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.error.code").value("FILE_TOO_LARGE"));

        upload(editor(), "빈.pdf", new byte[0])
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("file"))
                .andExpect(jsonPath("$.error.fieldErrors[0].reason").value("REQUIRED"));
        mockMvc.perform(multipart("/api/v1/admin/files").with(editor()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("file"));
    }

    @Test
    void 파일_이름은_경로를_떼고_한글_자모를_합쳐_저장한다() throws Exception {
        upload(editor(), "C:\\내 문서\\" + Normalizer.normalize("공고문.pdf", Normalizer.Form.NFD), PDF)
                .andExpect(jsonPath("$.data.fileName").value("공고문.pdf"));
        upload(editor(), "../../etc/passwd.pdf", PDF).andExpect(jsonPath("$.data.fileName").value("passwd.pdf"));
        upload(editor(), "가".repeat(252) + ".pdf", PDF)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fieldErrors[0].reason").value("RANGE"));
    }

    @Test
    void 쓰지_않는_파일만_지울_수_있다() throws Exception {
        long unused = uploaded("안 씀.pdf", PDF);
        long attached = uploaded("첨부.pdf", PDF);
        long bannerImage = uploaded("배너.png", PNG);
        long noticeId = createNotice(attached, "PUBLISHED");
        createBanner(bannerImage, true);

        deleteFile(unused).andExpect(status().isNoContent());
        deleteFile(unused).andExpect(status().isNotFound());
        deleteFile(attached).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("FILE_IN_USE"));
        deleteFile(bannerImage).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("FILE_IN_USE"));

        mockMvc.perform(delete("/api/v1/admin/notices/{id}", noticeId).with(editor())).andExpect(status().isNoContent());
        deleteFile(attached).andExpect(status().isNoContent());
        assertThat(jdbcClient.sql("SELECT COUNT(*) FROM content_file_data").query(Long.class).single()).isEqualTo(1);
        assertThat(auditLogs("FILE", unused)).containsExactly("operator-1 FILE_UPLOADED", "operator-1 FILE_DELETED");
    }

    @Test
    void 게시_중인_공지의_첨부는_누구나_열고_그_밖에는_운영자만_연다() throws Exception {
        long fileId = uploaded("공고문 예시.pdf", PDF);
        long noticeId = createNotice(fileId, "DRAFT");

        open(fileId).andExpect(status().isNotFound()).andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
        mockMvc.perform(get("/api/v1/files/{id}", fileId).with(member(1L))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/files/{id}", fileId).with(manager("op_boss")))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"));

        changeNoticeStatus(noticeId, "PUBLISHED", 1);
        open(fileId)
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("Content-Disposition", startsWith("attachment;")))
                .andExpect(header().string("Content-Disposition",
                        containsString("filename*=UTF-8''%EA%B3%B5%EA%B3%A0%EB%AC%B8%20%EC%98%88%EC%8B%9C.pdf")))
                .andExpect(header().string("Cache-Control", containsString("public")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes(PDF));

        changeNoticeStatus(noticeId, "HIDDEN", 2);
        open(fileId).andExpect(status().isNotFound());
        open(999_999L).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/files/999999").with(editor())).andExpect(status().isNotFound());
    }

    @Test
    void 노출_중인_배너의_이미지는_누구나_화면에서_바로_본다() throws Exception {
        long shown = uploaded("보임.png", PNG);
        long hidden = uploaded("숨김.png", PNG);
        createBanner(shown, true);
        createBanner(hidden, false);

        open(shown)
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(header().string("Content-Disposition", startsWith("inline;")))
                .andExpect(content().bytes(PNG));
        open(hidden).andExpect(status().isNotFound());
    }

    @Test
    void 편집자만_올리고_지울_수_있다() throws Exception {
        long fileId = uploaded("a.pdf", PDF);

        for (RequestPostProcessor notEditor : new RequestPostProcessor[] {manager("op_boss"), approver("op_a")}) {
            upload(notEditor, "b.pdf", PDF).andExpect(status().isForbidden());
            mockMvc.perform(delete("/api/v1/admin/files/{id}", fileId).with(notEditor)).andExpect(status().isForbidden());
        }
        upload(member(1L), "b.pdf", PDF).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/v1/admin/files/{id}", fileId)).andExpect(status().isUnauthorized());
    }

    private ResultActions upload(RequestPostProcessor caller, String fileName, byte[] content) throws Exception {
        return mockMvc.perform(multipart("/api/v1/admin/files")
                .file(new MockMultipartFile("file", fileName, "application/octet-stream", content))
                .with(caller));
    }

    private long uploaded(String fileName, byte[] content) throws Exception {
        return fileId(upload(editor(), fileName, content).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
    }

    private static long fileId(String response) {
        return ((Number) JsonPath.read(response, "$.data.fileId")).longValue();
    }

    private ResultActions deleteFile(long fileId) throws Exception {
        return mockMvc.perform(delete("/api/v1/admin/files/{id}", fileId).with(editor()));
    }

    private ResultActions open(long fileId) throws Exception {
        return mockMvc.perform(get("/api/v1/files/{id}", fileId));
    }

    private long createNotice(long fileId, String status) throws Exception {
        String response = mockMvc.perform(post("/api/v1/admin/notices").with(editor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "공지", "category": "INFO", "content": "본문", "status": "%s", "attachmentIds": [%d]}
                                """.formatted(status, fileId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.data.noticeId")).longValue();
    }

    private void changeNoticeStatus(long noticeId, String status, int version) throws Exception {
        mockMvc.perform(patch("/api/v1/admin/notices/{id}/status", noticeId).with(editor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"%s\", \"version\": %d}".formatted(status, version)))
                .andExpect(status().isOk());
    }

    private void createBanner(long imageFileId, boolean visible) throws Exception {
        mockMvc.perform(post("/api/v1/admin/banners").with(editor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "배너", "imageFileId": %d, "altText": "설명", "visible": %s, "sortOrder": 1}
                                """.formatted(imageFileId, visible)))
                .andExpect(status().isCreated());
    }

    private long fileCount() {
        return jdbcClient.sql("SELECT COUNT(*) FROM content_files").query(Long.class).single();
    }
}
