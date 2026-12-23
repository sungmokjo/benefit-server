package com.example.benefit.domain.document.parser;

import java.util.ArrayList;
import java.util.List;

/**
 * 머리말이나 줄 앞의 말이 그 아래 서류에 주는 뜻.
 *
 * @param official   담당 공무원이 확인하는 서류
 * @param note       '※' 설명이나 발급처 안내. 내라는 서류인지 확실하지 않다
 * @param optional   선택 서류
 * @param choice     여럿 중 하나만 내는 서류면 그렇게 적은 원문. 아니면 null
 * @param conditions 해당하는 사람만 내는 서류면 그 조건의 원문
 * @param validity   발급 유효기간의 원문. 없으면 null
 */
record Scope(boolean official, boolean note, boolean optional, String choice, List<String> conditions, String validity) {

    static final Scope NONE = new Scope(false, false, false, null, List.of(), null);
    static final Scope OFFICIAL = new Scope(true, false, false, null, List.of(), null);
    static final Scope NOTE = new Scope(false, true, false, null, List.of(), null);

    static Scope condition(String text) {
        return new Scope(false, false, false, null, List.of(text), null);
    }

    static Scope choice(String text) {
        return new Scope(false, false, false, text, List.of(), null);
    }

    Scope plus(Scope inner) {
        List<String> all = new ArrayList<>(conditions);
        inner.conditions.stream().filter(condition -> !all.contains(condition)).forEach(all::add);
        return new Scope(official || inner.official, note || inner.note, optional || inner.optional,
                inner.choice != null ? inner.choice : choice, all, inner.validity != null ? inner.validity : validity);
    }
}
