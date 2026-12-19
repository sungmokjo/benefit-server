package com.example.benefit.common.error;

import java.util.UUID;

public final class TraceIds {

    private TraceIds() {
    }

    public static String next() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }
}
