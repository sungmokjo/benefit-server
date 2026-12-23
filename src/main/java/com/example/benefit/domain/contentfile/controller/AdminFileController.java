package com.example.benefit.domain.contentfile.controller;

import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.domain.contentfile.dto.ContentFileInfo;
import com.example.benefit.domain.contentfile.service.ContentFileService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "운영자 - 첨부 파일", description = "공지 첨부 파일과 배너 이미지 올리기·삭제. 24시간 동안 어디에도 연결하지 않은 파일은 지워진다")
@RestController
@RequiredArgsConstructor
public class AdminFileController {

    private final ContentFileService contentFileService;

    /**
     * API-138 첨부 파일 올리기 (운영자 EDITOR)
     *
     * @param file PDF·JPG·PNG, 10MB까지. 확장자와 실제 내용이 같은 형식이어야 한다
     */
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping(value = "/api/v1/admin/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<ContentFileInfo> upload(@RequestParam("file") MultipartFile file, Principal operator) {
        return ApiResponse.of(contentFileService.upload(file, operator.getName()));
    }

    /** API-139 첨부 파일 삭제 (운영자 EDITOR). 공지나 배너에서 쓰는 중이면 409 FILE_IN_USE */
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @DeleteMapping("/api/v1/admin/files/{fileId}")
    public void delete(@PathVariable Long fileId, Principal operator) {
        contentFileService.delete(fileId, operator.getName());
    }
}
