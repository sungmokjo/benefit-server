package com.example.benefit.domain.collection.service;

import com.example.benefit.domain.collection.entity.CollectionSource;

/** 수집이 끝났고 정책이 새로 생기거나 내용이 바뀌었다. */
public record PoliciesCollectedEvent(CollectionSource source) {
}
