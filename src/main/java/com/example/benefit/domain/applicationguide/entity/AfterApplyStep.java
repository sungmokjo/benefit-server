package com.example.benefit.domain.applicationguide.entity;

import org.springframework.data.relational.core.mapping.Table;

@Table("policy_after_apply_steps")
public record AfterApplyStep(String content) {
}
