package com.example.benefit.faq;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * FAQ 리포지토리.
 */
public interface FaqRepository extends JpaRepository<FaqEntity, Long> {

    List<FaqEntity> findByVisibleTrueOrderBySortOrderAscIdAsc();

    List<FaqEntity> findByVisibleTrueAndCategoryOrderBySortOrderAscIdAsc(FaqCategory category);
}
