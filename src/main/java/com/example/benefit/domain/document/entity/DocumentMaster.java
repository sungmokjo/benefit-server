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

    /** 진단서처럼 건강 정보가 담긴 서류. 민감정보 동의를 철회하면 이 서류의 검토 결과를 지운다. */
    private boolean healthRelated;
}
