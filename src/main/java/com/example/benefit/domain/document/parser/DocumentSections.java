package com.example.benefit.domain.document.parser;

/** 정부24 구비서류 세 필드를 한 원문(policies.documents_text)으로 이을 때 넣는 제목. 수집이 '[제목]' 줄로 넣고 {@link DocumentTextParser}가 읽는다. */
public final class DocumentSections {

    /** 공무원확인구비서류: 신청인이 행정정보 공동이용에 동의하면 담당 공무원이 확인하는 서류 */
    public static final String OFFICIAL_CHECK = "담당 공무원이 확인하는 서류";
    /** 본인확인필요구비서류 */
    public static final String IDENTITY_CHECK = "본인 확인이 필요한 서류";

    private DocumentSections() {
    }

    static String title(String section) {
        return "[" + section + "]";
    }
}
