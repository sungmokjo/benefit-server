package com.example.benefit.domain.applicationguide.entity;

import org.springframework.data.relational.core.mapping.Table;

@Table("policy_application_steps")
public record ApplicationStep(String content, String sourceUrl) {
}
