package com.example.benefit.domain.notice.service;

import com.example.benefit.common.audit.AuditAction;
import com.example.benefit.common.audit.AuditLogger;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.error.FieldErrorReason;
import com.example.benefit.common.response.PageResult;
import com.example.benefit.common.time.StorableTime;
import com.example.benefit.common.web.HttpsUrl;
import com.example.benefit.domain.contentfile.service.ContentFileService;
import com.example.benefit.domain.member.entity.Member;
import com.example.benefit.domain.member.repository.MemberRepository;
import com.example.benefit.domain.notice.dto.AdminNoticeBody;
import com.example.benefit.domain.notice.dto.AdminNoticeCreateRequest;
import com.example.benefit.domain.notice.dto.AdminNoticeDetail;
import com.example.benefit.domain.notice.dto.AdminNoticeLink;
import com.example.benefit.domain.notice.dto.AdminNoticePinRequest;
import com.example.benefit.domain.notice.dto.AdminNoticeSaveResponse;
import com.example.benefit.domain.notice.dto.AdminNoticeStatusRequest;
import com.example.benefit.domain.notice.dto.AdminNoticeSummary;
import com.example.benefit.domain.notice.dto.AdminNoticeUpdateRequest;
import com.example.benefit.domain.notice.entity.AdminNotice;
import com.example.benefit.domain.notice.entity.NoticeCategory;
import com.example.benefit.domain.notice.entity.NoticeContent;
import com.example.benefit.domain.notice.entity.NoticeStatus;
import com.example.benefit.domain.notice.repository.AdminNoticeRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** 공지 관리(ADM-04, API-131~137). */
@Service
@RequiredArgsConstructor
public class NoticeAdminService {

    private static final int MAX_PINNED = 3;
    private static final int MAX_IDEMPOTENCY_KEY = 100;
    private static final String TARGET_TYPE = "NOTICE";
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "id");

    private final AdminNoticeRepository noticeRepository;
    private final MemberRepository memberRepository;
    private final ContentFileService contentFileService;
    private final AuditLogger auditLogger;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PageResult<AdminNoticeSummary> list(NoticeStatus status, NoticeCategory category, Boolean pinned,
                                               String keyword, int page, int size) {
        return PageResult.of(
                noticeRepository.search(status, category, pinned, stripToNull(keyword),
                        PageResult.pageable(page, size, NEWEST_FIRST)),
                AdminNoticeSummary::from);
    }

    @Transactional(readOnly = true)
    public AdminNoticeDetail get(Long noticeId) {
        AdminNotice notice = noticeRepository.findByIdAndDeletedAtIsNull(noticeId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        return AdminNoticeDetail.of(notice, contentFileService.infosOf(notice.getAttachmentIds()));
    }

    /**
     * API-133 등록. 같은 운영자가 같은 Idempotency-Key로 다시 보내면 새로 만들지 않고 처음 등록한 공지를 돌려준다.
     * 동시에 온 같은 요청이 유니크 키에 걸리면 그 저장은 롤백하고 먼저 저장된 공지를 돌려준다.
     */
    public AdminNoticeSaveResponse create(AdminNoticeCreateRequest request, String idempotencyKey, String operator) {
        String key = idempotencyKeyOf(idempotencyKey);
        try {
            return transactionTemplate.execute(status -> {
                lockIfPinning(Boolean.TRUE.equals(request.pinned()));
                return findCreated(operator, key).orElseGet(() -> createNew(request, key, operator));
            });
        } catch (DataIntegrityViolationException e) {
            return findCreated(operator, key).orElseThrow(() -> e);
        }
    }

    private AdminNoticeSaveResponse createNew(AdminNoticeCreateRequest request, String key, String operator) {
        if (request.status() == NoticeStatus.HIDDEN) {
            throw ApiException.invalidField("status", FieldErrorReason.FORMAT, "임시 저장·예약·게시 중에서 골라 주세요");
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        NoticeContent content = contentOf(request);
        requireText(request.status(), content.text());
        OffsetDateTime scheduledAt = scheduledAtOf(request.status(), request.scheduledAt(), now);
        if (content.pinned()) {
            requirePinCapacity();
        }
        contentFileService.relinkAttachments(List.of(), content.attachmentIds());

        AdminNotice notice = AdminNotice.draft(content, operator, nameOf(operator), key, now);
        if (request.status() != NoticeStatus.DRAFT) {
            notice.changeStatus(request.status(), scheduledAt, now);
        }
        noticeRepository.saveAndFlush(notice);
        audit(operator, AuditAction.NOTICE_CREATED, notice, "status=" + notice.getStatus());
        return AdminNoticeSaveResponse.from(notice);
    }

    @Transactional
    public AdminNoticeSaveResponse update(Long noticeId, AdminNoticeUpdateRequest request, String operator) {
        NoticeContent content = contentOf(request);
        lockIfPinning(content.pinned());
        AdminNotice notice = findForUpdate(noticeId, request.version());
        requireText(notice.getStatus(), content.text());
        if (content.pinned() && !notice.isPinned()) {
            requirePinCapacity();
        }
        contentFileService.relinkAttachments(List.copyOf(notice.getAttachmentIds()), content.attachmentIds());

        notice.edit(content, OffsetDateTime.now(clock));
        noticeRepository.flush();
        audit(operator, AuditAction.NOTICE_UPDATED, notice, "version=" + notice.getVersion());
        return AdminNoticeSaveResponse.from(notice);
    }

    @Transactional
    public AdminNoticeSaveResponse changeStatus(Long noticeId, AdminNoticeStatusRequest request, String operator) {
        AdminNotice notice = findForUpdate(noticeId, request.version());
        NoticeStatus before = notice.getStatus();
        if (!before.canChangeTo(request.status())) {
            throw new ApiException(ErrorCode.INVALID_STATUS_TRANSITION);
        }
        requireText(request.status(), notice.getContent());
        OffsetDateTime now = OffsetDateTime.now(clock);

        notice.changeStatus(request.status(), scheduledAtOf(request.status(), request.scheduledAt(), now), now);
        noticeRepository.flush();
        audit(operator, AuditAction.NOTICE_STATUS_CHANGED, notice, before + " -> " + notice.getStatus());
        return AdminNoticeSaveResponse.from(notice);
    }

    @Transactional
    public AdminNoticeSaveResponse pin(Long noticeId, AdminNoticePinRequest request, String operator) {
        lockIfPinning(request.pinned());
        AdminNotice notice = findForUpdate(noticeId, request.version());
        if (request.pinned() && !notice.isPinned()) {
            requirePinCapacity();
        }

        notice.pin(request.pinned(), OffsetDateTime.now(clock));
        noticeRepository.flush();
        audit(operator, AuditAction.NOTICE_PINNED, notice, "pinned=" + notice.isPinned());
        return AdminNoticeSaveResponse.from(notice);
    }

    /** API-137 소프트 삭제. 첨부 파일은 공지 기록과 함께 남긴다. */
    @Transactional
    public void delete(Long noticeId, String operator) {
        AdminNotice notice = noticeRepository.findForUpdate(noticeId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        notice.delete(OffsetDateTime.now(clock));
        audit(operator, AuditAction.NOTICE_DELETED, notice, "status=" + notice.getStatus());
    }

    @Transactional(readOnly = true)
    public List<Long> findDueIds() {
        return noticeRepository.findDueIds(OffsetDateTime.now(clock));
    }

    /** 예약 시각이 된 공지를 게시 중으로 바꾼다. 그 사이 운영자가 상태를 바꿨으면 그대로 둔다. */
    @Transactional
    public void publishDue(Long noticeId) {
        noticeRepository.findForUpdate(noticeId)
                .filter(notice -> notice.isDue(OffsetDateTime.now(clock)))
                .ifPresent(notice -> {
                    notice.publishAsScheduled();
                    audit(AuditLogger.SCHEDULER, AuditAction.NOTICE_STATUS_CHANGED, notice,
                            NoticeStatus.SCHEDULED + " -> " + NoticeStatus.PUBLISHED);
                });
    }

    private Optional<AdminNoticeSaveResponse> findCreated(String operator, String key) {
        return key == null ? Optional.empty()
                : noticeRepository.findByCreatedByAndIdempotencyKey(operator, key).map(AdminNoticeSaveResponse::from);
    }

    private AdminNotice findForUpdate(Long noticeId, long version) {
        AdminNotice notice = noticeRepository.findForUpdate(noticeId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        if (notice.getVersion() != version) {
            throw new ApiException(ErrorCode.VERSION_CONFLICT);
        }
        return notice;
    }

    private void lockIfPinning(boolean pinned) {
        if (pinned) {
            noticeRepository.lockPinning();
        }
    }

    private void requirePinCapacity() {
        if (noticeRepository.countPinned() >= MAX_PINNED) {
            throw new ApiException(ErrorCode.PIN_LIMIT_EXCEEDED);
        }
    }

    private static NoticeContent contentOf(AdminNoticeBody body) {
        AdminNoticeLink link = body.link();
        if (link != null && !HttpsUrl.isValid(link.url().strip())) {
            throw ApiException.invalidField("link.url", FieldErrorReason.FORMAT, "링크는 https:// 주소만 넣을 수 있어요");
        }
        List<Long> attachmentIds = body.attachmentIds() == null ? List.of() : body.attachmentIds();
        Set<Long> seen = new HashSet<>();
        for (int i = 0; i < attachmentIds.size(); i++) {
            if (!seen.add(attachmentIds.get(i))) {
                throw ApiException.invalidField("attachmentIds[" + i + "]", FieldErrorReason.DUPLICATE,
                        "같은 파일이 두 번 들어 있어요");
            }
        }
        return new NoticeContent(
                body.title().strip(),
                body.category(),
                body.content() == null || body.content().isBlank() ? "" : body.content(),
                link == null ? null : link.label().strip(),
                link == null ? null : link.url().strip(),
                attachmentIds,
                Boolean.TRUE.equals(body.pinned()));
    }

    /** 회원에게 보일 공지(게시·예약)는 본문이 있어야 한다. */
    private static void requireText(NoticeStatus status, String text) {
        boolean shown = status == NoticeStatus.PUBLISHED || status == NoticeStatus.SCHEDULED;
        if (shown && text.isEmpty()) {
            throw ApiException.invalidField("content", FieldErrorReason.REQUIRED, "게시하거나 예약하려면 본문을 넣어 주세요");
        }
    }

    private static OffsetDateTime scheduledAtOf(NoticeStatus status, OffsetDateTime scheduledAt, OffsetDateTime now) {
        if (status != NoticeStatus.SCHEDULED) {
            return null;
        }
        if (scheduledAt == null) {
            throw ApiException.invalidField("scheduledAt", FieldErrorReason.REQUIRED, "예약 시각을 넣어 주세요");
        }
        if (!scheduledAt.isAfter(now)) {
            throw ApiException.invalidField("scheduledAt", FieldErrorReason.RANGE, "예약 시각은 지금보다 뒤여야 해요");
        }
        StorableTime.check("scheduledAt", scheduledAt);
        return scheduledAt;
    }

    /** 운영자 계정(ADM-03)이 생기기 전까지는 관리자 권한을 받은 회원이 운영자라 회원 이름을 쓴다. 이름이 없으면 운영자 ID. */
    private String nameOf(String operator) {
        return operator.matches("\\d{1,18}")
                ? memberRepository.findById(Long.valueOf(operator)).map(Member::getName).orElse(operator)
                : operator;
    }

    private static String idempotencyKeyOf(String header) {
        String key = stripToNull(header);
        if (key != null && key.length() > MAX_IDEMPOTENCY_KEY) {
            throw ApiException.invalidField("Idempotency-Key", FieldErrorReason.RANGE, "100자 이하로 보내 주세요");
        }
        return key;
    }

    private static String stripToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private void audit(String actor, AuditAction action, AdminNotice notice, String detail) {
        auditLogger.log(actor, action, TARGET_TYPE, notice.getId().toString(), detail);
    }
}
