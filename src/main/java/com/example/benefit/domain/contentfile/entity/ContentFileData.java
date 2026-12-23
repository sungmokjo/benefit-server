package com.example.benefit.domain.contentfile.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 파일 내용. 파일을 열 때만 읽는다. {@link ContentFile}을 지우면 FK ON DELETE CASCADE로 함께 지워진다. */
@Getter
@Entity
@Table(name = "content_file_data")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ContentFileData {

    @Id
    private Long fileId;

    @Column(nullable = false, columnDefinition = "LONGBLOB")
    private byte[] content;

    public ContentFileData(Long fileId, byte[] content) {
        this.fileId = fileId;
        this.content = content;
    }
}
