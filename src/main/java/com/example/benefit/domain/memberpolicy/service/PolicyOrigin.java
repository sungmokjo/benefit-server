package com.example.benefit.domain.memberpolicy.service;

/** 회원이 정책을 갖게 된 경로. 같은 정책이 여럿에 걸리면 RECEIVING > APPLYING > FAVORITE 순으로 본다. */
public enum PolicyOrigin {
    FAVORITE,
    APPLYING,
    RECEIVING
}
