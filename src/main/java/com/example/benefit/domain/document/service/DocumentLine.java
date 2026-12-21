package com.example.benefit.domain.document.service;

import com.example.benefit.domain.document.entity.DocumentMaster;
import com.example.benefit.domain.document.entity.PolicyDocument;

/**
 * 정책 서류 한 줄과 회원 기준 판단값.
 *
 * @param myNeed  내게 필요한 서류면 true. 비로그인이면 null
 * @param checked 준비 체크 여부. 비로그인이면 null
 */
record DocumentLine(PolicyDocument document, DocumentMaster master, Boolean myNeed, Boolean checked) {

    boolean countsForReadiness() {
        return Boolean.TRUE.equals(myNeed) && !document.isGovCheck();
    }

    boolean isChecked() {
        return Boolean.TRUE.equals(checked);
    }

    String name() {
        return master == null ? null : master.getName();
    }

    String issuer() {
        return master == null ? null : master.getIssuer();
    }

    String issueUrl() {
        return master == null ? null : master.getIssueUrl();
    }
}
