package com.example.benefit.domain.consent.dto;

import com.example.benefit.domain.consent.entity.ConsentType;

import java.time.LocalDate;
import java.util.List;

/** API-010 동의 항목 목록. 가입 약관 화면 순서(이용약관 → 개인정보 → 만 14세 → 민감정보 → 서류 파일 → 알림). */
public record TermsResponse(List<Item> items) {

    /**
     * @param version      동의를 저장할 때(API-012) 그대로 보내는 약관 버전(시행일)
     * @param versionLabel 화면에 보여줄 버전(예: "1.0")
     * @param description  체크 항목 아래 한 줄 안내(예: "업로드할 때 다시 물어봐요."). 없으면 null
     * @param lead         본문 첫 줄. 없으면 null
     * @param rows         수집 항목·목적·보유 기간 표. 없으면 빈 목록
     * @param notice       본문 아래 안내 상자. 없으면 null
     */
    public record Item(
            ConsentType type,
            String title,
            boolean required,
            LocalDate version,
            String versionLabel,
            String description,
            String lead,
            List<Row> rows,
            Notice notice,
            String detailUrl
    ) {
    }

    public record Row(String items, String purpose, String retention) {
    }

    public record Notice(String title, String body) {
    }
}
