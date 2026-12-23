package com.example.benefit.domain.contentfile.dto;

import com.example.benefit.domain.contentfile.entity.ContentFile;

/**
 * API-138 올린 파일, API-132 공지 첨부 파일. 파일은 GET /api/v1/files/{fileId}로 연다.
 *
 * @param size 크기(바이트)
 */
public record ContentFileInfo(Long fileId, String fileName, long size, String contentType) {

    public static ContentFileInfo from(ContentFile file) {
        return new ContentFileInfo(file.getId(), file.getFileName(), file.getFileSize(), file.getContentType());
    }
}
