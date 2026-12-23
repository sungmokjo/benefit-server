package com.example.benefit.domain.collection.service;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 정책의 대상 지역 코드(policies.region_code, DAT-01). 정책 검색의 지역 필터(API-036)와 같은 규칙이다:
 * null이면 전국, 2자리면 시·도 전역, 5자리면 그 시·군·구(행정표준 법정동 코드 앞자리).
 * <ul>
 *     <li>시도는 이름(정식·옛 이름·줄임)과 코드를 모두 안다. 강원·전북은 옛 코드(42·45)·옛 이름도 지금 코드(51·52)로 바꾼다.
 *     2026-07-01 광주광역시(29)·전라남도(46)는 전남광주통합특별시(12)로 합쳐져, 옛 코드·옛 이름도 12로 바꾼다(옛 시군구 코드는 12 전역으로 넓힌다).</li>
 *     <li>시군구 코드는 원천이 코드를 줄 때만(온통청년) 쓴다. 이름만 주는 원천(복지로 지자체, 정부24, 한국장학재단)은 시도 코드다.
 *     시군구 이름을 코드로 바꿀 공통 지역 코드표(API-014)가 아직 없어서다.</li>
 *     <li>코드가 하나뿐이라 여러 지역은 넓혀 담는다: 한 시도 안의 여러 시군구는 그 시도, 여러 시도에 걸치면 전국(null).
 *     지역을 알 수 없을 때도 null이다.</li>
 * </ul>
 */
public final class PolicyRegions {

    private static final Map<String, String> SIDO_NAMES = new LinkedHashMap<>();
    private static final Map<String, String> SIDO_CODES = new HashMap<>();
    private static final Map<String, String> LEGACY_CODES = Map.of("42", "51", "45", "52", "29", "12", "46", "12");
    private static final Pattern CODE = Pattern.compile("\\d{5}");
    private static final Pattern AREA_CODE = Pattern.compile("\\d{2}|\\d{5}");
    /** 세종은 시군구가 하나(세종시)뿐이라 이 코드가 곧 시도 전역이다. */
    private static final String SEJONG_SIGUNGU = "36110";

    static {
        sido("11", "서울특별시", "서울", "서울시");
        sido("12", "전남광주통합특별시", "전남광주", "광주광역시", "광주", "전라남도", "전남");
        sido("26", "부산광역시", "부산", "부산시");
        sido("27", "대구광역시", "대구", "대구시");
        sido("28", "인천광역시", "인천", "인천시");
        sido("30", "대전광역시", "대전", "대전시");
        sido("31", "울산광역시", "울산", "울산시");
        sido("36", "세종특별자치시", "세종", "세종시");
        sido("41", "경기도", "경기");
        sido("43", "충청북도", "충북");
        sido("44", "충청남도", "충남");
        sido("47", "경상북도", "경북");
        sido("48", "경상남도", "경남");
        sido("50", "제주특별자치도", "제주", "제주도");
        sido("51", "강원특별자치도", "강원", "강원도");
        sido("52", "전북특별자치도", "전북", "전라북도");
    }

    private PolicyRegions() {
    }

    private static void sido(String code, String name, String... aliases) {
        SIDO_NAMES.put(code, name);
        SIDO_CODES.put(name, code);
        for (String alias : aliases) {
            SIDO_CODES.put(alias, code);
        }
    }

    /** 시도 이름(정식·옛 이름·줄임)의 시도 코드. 모르는 이름이면 null */
    public static String ofSido(String sidoName) {
        return sidoName == null ? null : SIDO_CODES.get(sidoName.strip());
    }

    /**
     * 기관명이 지역 기관이면 그 시도 코드('서울특별시 마포구 복지정책과' → 11, '서울특별시교육청' → 11).
     * 첫 낱말이 시도가 아니면 null(지역 기관인지 모른다).
     */
    public static String ofOrganization(String organization) {
        if (organization == null || organization.isBlank()) {
            return null;
        }
        String first = organization.strip().split("\\s+")[0];
        String code = SIDO_CODES.get(first);
        if (code != null) {
            return code;
        }
        return SIDO_NAMES.entrySet().stream()
                .filter(sido -> first.startsWith(sido.getValue()))
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse(null);
    }

    /**
     * 온통청년 거주지역 코드(쉼표로 이은 5자리 법정동 코드). 시도 코드로 끝나는 것('11000')과 옛 강원·전북·광주·전남 코드는 그 시도 전역으로 본다.
     * 시군구 하나면 그 코드, 한 시도 안이면 시도 코드, 여러 시도에 걸치면 전국(null). 알아볼 코드가 하나도 없으면 whenUnknown.
     */
    public static String ofCodes(String codes, String whenUnknown) {
        if (codes == null) {
            return whenUnknown;
        }
        Set<String> sidos = new HashSet<>();
        Set<String> areas = new HashSet<>();
        for (String raw : codes.split(",")) {
            String code = raw.strip();
            if (!CODE.matcher(code).matches()) {
                continue;
            }
            String prefix = code.substring(0, 2);
            String sido = LEGACY_CODES.getOrDefault(prefix, prefix);
            if (!SIDO_NAMES.containsKey(sido)) {
                continue;
            }
            sidos.add(sido);
            areas.add(code.endsWith("000") || LEGACY_CODES.containsKey(prefix) ? sido : code);
        }
        if (sidos.isEmpty()) {
            return whenUnknown;
        }
        if (sidos.size() > 1) {
            return null;
        }
        return areas.size() == 1 ? areas.iterator().next() : sidos.iterator().next();
    }

    /**
     * 비교용으로 맞춘 지역 코드(정책 대상 지역과 회원 거주지에 같이 쓴다). 2자리면 시도, 5자리면 시군구.
     * 시도 전역 코드('11000'), 옛 강원·전북·광주·전남 코드(42·45·29·46), 세종시(36110)는 그 시도 코드로 줄인다.
     * 2·5자리 숫자가 아니거나 모르는 시도면 null.
     */
    public static String normalize(String code) {
        String value = code == null ? "" : code.strip();
        if (!AREA_CODE.matcher(value).matches()) {
            return null;
        }
        String prefix = value.substring(0, 2);
        String sido = LEGACY_CODES.getOrDefault(prefix, prefix);
        if (!SIDO_NAMES.containsKey(sido)) {
            return null;
        }
        boolean wholeSido = value.length() == 2 || value.endsWith("000") || LEGACY_CODES.containsKey(prefix)
                || value.equals(SEJONG_SIGUNGU);
        return wholeSido ? sido : value;
    }

    /** 지역 코드가 속한 시도의 정식 이름(옛 강원·전북 코드는 지금 이름). 모르는 코드면 null */
    public static String sidoName(String code) {
        String normalized = normalize(code);
        return normalized == null ? null : SIDO_NAMES.get(normalized.substring(0, 2));
    }
}
