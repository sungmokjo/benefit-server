package com.example.benefit.domain.document.parser;

import com.example.benefit.domain.document.entity.DocumentRequirement;

/**
 * 구비서류 원문에서 나눈 서류 한 줄. 값의 뜻은 정책별 서류(PolicyDocument)와 같다.
 *
 * @param name          서류 마스터 이름({@link DocumentNames})
 * @param conditionText 조건부면 원문의 조건 문구, '그 밖의 서류'면 마스터에 없는 서류의 원문. 없으면 null
 * @param validityText  원문에 적힌 발급 유효기간. 없으면 null
 */
public record ParsedDocument(String name, DocumentRequirement requirement, String conditionText, boolean govCheck,
                             boolean needsAgencyCheck, String validityText, String sourceText) {

    /** 내야 하는 서류가 더 있을 수 있어 기관에 확인해야 하는 서류로 바꾼 것. */
    ParsedDocument askingAgency() {
        return new ParsedDocument(name, requirement, conditionText, govCheck, true, validityText, sourceText);
    }
}
