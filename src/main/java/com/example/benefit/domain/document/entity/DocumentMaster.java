package com.example.benefit.domain.document.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("document_masters")
public record DocumentMaster(@Id Long id, String name, String issuer, String issueUrl) {
}
