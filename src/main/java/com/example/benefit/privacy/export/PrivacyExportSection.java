package com.example.benefit.privacy.export;

/**
 * 개인정보 내보내기(API-023)에 들어갈 한 묶음. 각 기능이 자기 데이터를 빈으로 등록하면 자동으로 포함된다.
 * 반환값은 JSON으로 바꿀 수 있는 값(record·Map·List 등)이어야 한다. 없으면 null 또는 빈 목록.
 * 예) 신청 이력을 넣으려면 application 패키지에 이 인터페이스를 구현한 @Component를 하나 만들면 된다.
 */
public interface PrivacyExportSection {

    /** 파일 안 묶음 이름(영문 camelCase). 예: account, profile */
    String name();

    /** 파일 안 순서(작을수록 앞). */
    int order();

    Object export(Long memberId);
}
