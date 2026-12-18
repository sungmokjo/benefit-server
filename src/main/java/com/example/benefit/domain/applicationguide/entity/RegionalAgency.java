package com.example.benefit.domain.applicationguide.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("regional_agencies")
public record RegionalAgency(
        @Id Long id,
        String agencyType,
        String sigunguCode,
        String name,
        String contact,
        String address
) {
}
