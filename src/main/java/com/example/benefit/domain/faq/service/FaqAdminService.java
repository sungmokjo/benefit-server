package com.example.benefit.domain.faq.service;

import com.example.benefit.common.audit.AuditAction;
import com.example.benefit.common.audit.AuditLogger;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.error.FieldErrorReason;
import com.example.benefit.common.response.PageResult;
import com.example.benefit.domain.faq.dto.AdminFaqCreateRequest;
import com.example.benefit.domain.faq.dto.AdminFaqItem;
import com.example.benefit.domain.faq.dto.AdminFaqUpdateRequest;
import com.example.benefit.domain.faq.entity.AdminFaq;
import com.example.benefit.domain.faq.repository.AdminFaqRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 자주 묻는 질문 관리(ADM-04, API-140~144). */
@Service
@RequiredArgsConstructor
public class FaqAdminService {

    private static final String TARGET_TYPE = "FAQ";
    private static final Sort DISPLAY_ORDER = Sort.by("sortOrder", "id");

    private final AdminFaqRepository faqRepository;
    private final AuditLogger auditLogger;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PageResult<AdminFaqItem> list(int page, int size) {
        return PageResult.of(faqRepository.findAll(PageResult.pageable(page, size, DISPLAY_ORDER)), AdminFaqItem::from);
    }

    @Transactional
    public AdminFaqItem create(AdminFaqCreateRequest request, String operator) {
        AdminFaq faq = faqRepository.saveAndFlush(AdminFaq.create(request.category(), request.question().strip(),
                request.answer().strip(), request.visible(), faqRepository.findLastSortOrder() + 1,
                OffsetDateTime.now(clock)));
        audit(operator, faq.getId().toString(), "created");
        return AdminFaqItem.from(faq);
    }

    @Transactional
    public AdminFaqItem update(Long faqId, AdminFaqUpdateRequest request, String operator) {
        AdminFaq faq = findForUpdate(faqId);
        if (faq.getVersion() != request.version()) {
            throw new ApiException(ErrorCode.VERSION_CONFLICT);
        }
        faq.edit(request.category(), request.question().strip(), request.answer().strip(), request.visible(),
                OffsetDateTime.now(clock));
        faqRepository.flush();
        audit(operator, faqId.toString(), "updated, version=" + faq.getVersion());
        return AdminFaqItem.from(faq);
    }

    @Transactional
    public void delete(Long faqId, String operator) {
        faqRepository.delete(findForUpdate(faqId));
        audit(operator, faqId.toString(), "deleted");
    }

    /** API-144 순서 변경. 그 사이 FAQ가 늘거나 줄어 받은 목록과 다르면 409. */
    @Transactional
    public List<AdminFaqItem> reorder(List<Long> faqIds, String operator) {
        Set<Long> requested = new HashSet<>();
        for (int i = 0; i < faqIds.size(); i++) {
            if (!requested.add(faqIds.get(i))) {
                throw ApiException.invalidField("faqIds[" + i + "]", FieldErrorReason.DUPLICATE, "같은 FAQ가 두 번 들어 있어요");
            }
        }
        Map<Long, AdminFaq> faqs = faqRepository.findAllForUpdate().stream()
                .collect(Collectors.toMap(AdminFaq::getId, Function.identity()));
        if (!faqs.keySet().equals(requested)) {
            throw new ApiException(ErrorCode.VERSION_CONFLICT);
        }
        List<AdminFaqItem> ordered = new ArrayList<>();
        for (Long faqId : faqIds) {
            AdminFaq faq = faqs.get(faqId);
            faq.moveTo(ordered.size() + 1);
            ordered.add(AdminFaqItem.from(faq));
        }
        audit(operator, "ALL", "reordered, count=" + ordered.size());
        return ordered;
    }

    private AdminFaq findForUpdate(Long faqId) {
        return faqRepository.findForUpdate(faqId).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    }

    private void audit(String operator, String targetId, String detail) {
        auditLogger.log(operator, AuditAction.FAQ_CHANGED, TARGET_TYPE, targetId, detail);
    }
}
