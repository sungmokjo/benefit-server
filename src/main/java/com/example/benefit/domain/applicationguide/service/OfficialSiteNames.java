package com.example.benefit.domain.applicationguide.service;

import java.util.Comparator;
import java.util.Map;
import java.util.Optional;

/**
 * 신청 링크 주소로 알려진 신청 사이트 이름을 찾는다("복지로", "정부24"). 주소가 그 도메인이거나 하위 도메인이면
 * 해당하고, 여럿이 맞으면 가장 긴 도메인을 쓴다. 모르는 주소면 빈 값이다(비교표는 "온라인"만 보여준다).
 */
public final class OfficialSiteNames {

    private static final Map<String, String> NAMES = Map.of(
            "bokjiro.go.kr", "복지로",
            "gov.kr", "정부24",
            "kosaf.go.kr", "한국장학재단",
            "work24.go.kr", "고용24",
            "youthcenter.go.kr", "온통청년",
            "myhome.go.kr", "마이홈",
            "housing.seoul.go.kr", "서울주거포털",
            "hometax.go.kr", "홈택스",
            "korea-pass.kr", "K-패스");

    private OfficialSiteNames() {
    }

    public static Optional<String> of(String url) {
        String host = OfficialSiteDomainPolicy.httpHostOf(url);
        if (host == null) {
            return Optional.empty();
        }
        return NAMES.entrySet().stream()
                .filter(entry -> host.equals(entry.getKey()) || host.endsWith("." + entry.getKey()))
                .max(Comparator.comparingInt(entry -> entry.getKey().length()))
                .map(Map.Entry::getValue);
    }
}
