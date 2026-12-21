package com.example.benefit.domain.document.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 서류 마스터. 운영 설정값이라 읽기만 한다. */
@Getter
@Entity
@Table(name = "document_masters")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DocumentMaster {

    @Id
    private Long id;

    private String name;

    private String issuer;

    private String issueUrl;
}
