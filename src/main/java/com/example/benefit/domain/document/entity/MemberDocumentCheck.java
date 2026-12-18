package com.example.benefit.domain.document.entity;

import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Getter
@Table("member_document_checks")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MemberDocumentCheck {

    @Id
    private Long id;
    private Long memberId;
    private Long policyId;
    private Long documentId;
    private boolean checked;
    private LocalDateTime updatedAt;

    public static MemberDocumentCheck create(Long memberId, Long policyId, Long documentId, boolean checked,
                                             LocalDateTime now) {
        MemberDocumentCheck check = new MemberDocumentCheck();
        check.memberId = memberId;
        check.policyId = policyId;
        check.documentId = documentId;
        check.checked = checked;
        check.updatedAt = now;
        return check;
    }
}
