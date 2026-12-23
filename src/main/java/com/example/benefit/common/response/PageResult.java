package com.example.benefit.common.response;

import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** 목록 한 쪽(명세 1장: page 0부터, size 기본 20 최대 50). */
public record PageResult<T>(List<T> items, PageMeta meta) {

    private static final int MAX_SIZE = 50;

    /** 범위를 벗어난 page·size는 가까운 값으로 맞춘다. */
    public static Pageable pageable(int page, int size, Sort sort) {
        int limitedSize = Math.clamp(size, 1, MAX_SIZE);
        // 건너뛸 개수(page × size)가 int를 넘으면 JPA가 오류를 낸다
        return PageRequest.of(Math.clamp(page, 0, Integer.MAX_VALUE / limitedSize), limitedSize, sort);
    }

    public static <E, T> PageResult<T> of(Page<E> page, Function<? super E, ? extends T> toItem) {
        List<T> items = page.getContent().stream().<T>map(toItem).toList();
        return new PageResult<>(items, PageMeta.of(page.getNumber(), page.getSize(), page.getTotalElements()));
    }
}
