package com.example.benefit.faq;

import com.example.benefit.faq.dto.Faq;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

/**
 * {@link FaqService} JPA 구현체.
 */
@Service
@Transactional(readOnly = true)
public class FaqServiceImpl implements FaqService {

    private final FaqRepository repository;

    public FaqServiceImpl(FaqRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<Faq> list(FaqCategory category) {
        List<FaqEntity> entities = category == null
                ? repository.findByVisibleTrueOrderBySortOrderAscIdAsc()
                : repository.findByVisibleTrueAndCategoryOrderBySortOrderAscIdAsc(category);
        // 전체 조회는 분류 선언 순서(회원·계정 → … → 기타)로 묶는다. 정렬이 안정적이라 분류 안 순서는 유지된다.
        return entities.stream()
                .sorted(Comparator.comparingInt(e -> e.getCategory().ordinal()))
                .map(e -> new Faq(e.getId(), e.getCategory(), e.getCategory().label(), e.getQuestion(), e.getAnswer()))
                .toList();
    }
}
