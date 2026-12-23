package com.example.benefit.domain.contentfile.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 운영자가 올린 공지 첨부 파일·배너 이미지의 정보. 내용은 {@link ContentFileData}에 따로 둔다. */
@Getter
@Entity
@Table(name = "content_files")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ContentFile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String fileName;

    private String contentType;

    private long fileSize;

    private String uploadedBy;

    private LocalDateTime createdAt;

    /** 마지막으로 연결이 끊긴 시각(올린 직후에는 올린 시각). 이때부터 24시간 동안 연결이 없으면 지운다. */
    private LocalDateTime unlinkedAt;

    public static ContentFile upload(String fileName, String contentType, long fileSize, String uploadedBy,
                                     LocalDateTime now) {
        ContentFile file = new ContentFile();
        file.fileName = fileName;
        file.contentType = contentType;
        file.fileSize = fileSize;
        file.uploadedBy = uploadedBy;
        file.createdAt = now;
        file.unlinkedAt = now;
        return file;
    }

    public boolean isImage() {
        return contentType.startsWith("image/");
    }
}
