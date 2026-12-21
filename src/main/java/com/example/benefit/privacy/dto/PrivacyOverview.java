package com.example.benefit.privacy.dto;

import java.util.List;

/**
 * API-022 개인정보 열람.
 * items[].deletable: API-025로 지울 수 있는지(회원 정보·필수 항목은 false — 탈퇴로만 파기).
 */
public record PrivacyOverview(
        List<Item> items,
        String thirdPartyProvision,
        AiProcessing aiProcessing,
        int uploadedDocuments
) {

    public record Item(String itemKey, String label, boolean stored, String purpose, String retention,
                       boolean encrypted, boolean deletable) {
    }

    public record AiProcessing(boolean entrusted, String detail) {
    }
}
