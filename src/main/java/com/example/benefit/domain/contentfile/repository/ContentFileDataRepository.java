package com.example.benefit.domain.contentfile.repository;

import com.example.benefit.domain.contentfile.entity.ContentFileData;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ContentFileDataRepository extends JpaRepository<ContentFileData, Long> {
}
