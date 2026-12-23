package com.example.benefit.common.web;

import java.net.URI;
import java.net.URISyntaxException;

/** 운영자가 넣는 바깥 링크 확인. */
public final class HttpsUrl {

    private HttpsUrl() {
    }

    /** {@code https://}로 시작하고 호스트가 있는 주소인지. */
    public static boolean isValid(String value) {
        try {
            URI uri = new URI(value);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getRawAuthority() != null;
        } catch (URISyntaxException e) {
            return false;
        }
    }
}
