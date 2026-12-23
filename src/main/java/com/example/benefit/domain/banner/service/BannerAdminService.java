package com.example.benefit.domain.banner.service;

import com.example.benefit.common.audit.AuditAction;
import com.example.benefit.common.audit.AuditLogger;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.error.FieldErrorReason;
import com.example.benefit.common.response.PageResult;
import com.example.benefit.common.time.StorableTime;
import com.example.benefit.common.web.HttpsUrl;
import com.example.benefit.domain.banner.dto.AdminBannerBody;
import com.example.benefit.domain.banner.dto.AdminBannerCreateRequest;
import com.example.benefit.domain.banner.dto.AdminBannerItem;
import com.example.benefit.domain.banner.dto.AdminBannerUpdateRequest;
import com.example.benefit.domain.banner.entity.AdminBanner;
import com.example.benefit.domain.banner.entity.BannerContent;
import com.example.benefit.domain.banner.repository.AdminBannerRepository;
import com.example.benefit.domain.contentfile.service.ContentFileService;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 배너 관리(ADM-04, API-145~148). */
@Service
@RequiredArgsConstructor
public class BannerAdminService {

    private static final String TARGET_TYPE = "BANNER";
    private static final Sort DISPLAY_ORDER = Sort.by("sortOrder", "id");
    /** 서비스 안의 경로. //나 /\로 시작하면 브라우저가 다른 사이트로 보내므로 막는다 */
    private static final Pattern INTERNAL_PATH = Pattern.compile("/(?![/\\\\])\\S*");

    private final AdminBannerRepository bannerRepository;
    private final ContentFileService contentFileService;
    private final AuditLogger auditLogger;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PageResult<AdminBannerItem> list(int page, int size) {
        return PageResult.of(bannerRepository.findAll(PageResult.pageable(page, size, DISPLAY_ORDER)),
                AdminBannerItem::from);
    }

    @Transactional
    public AdminBannerItem create(AdminBannerCreateRequest request, String operator) {
        BannerContent content = contentOf(request);
        contentFileService.relinkImage(null, content.imageFileId());
        AdminBanner banner = bannerRepository.saveAndFlush(AdminBanner.create(content, OffsetDateTime.now(clock)));
        audit(operator, banner.getId(), "created");
        return AdminBannerItem.from(banner);
    }

    @Transactional
    public AdminBannerItem update(Long bannerId, AdminBannerUpdateRequest request, String operator) {
        BannerContent content = contentOf(request);
        AdminBanner banner = findForUpdate(bannerId);
        if (banner.getVersion() != request.version()) {
            throw new ApiException(ErrorCode.VERSION_CONFLICT);
        }
        contentFileService.relinkImage(banner.getImageFileId(), content.imageFileId());
        banner.edit(content, OffsetDateTime.now(clock));
        bannerRepository.flush();
        audit(operator, bannerId, "updated, version=" + banner.getVersion());
        return AdminBannerItem.from(banner);
    }

    @Transactional
    public void delete(Long bannerId, String operator) {
        AdminBanner banner = findForUpdate(bannerId);
        contentFileService.relinkImage(banner.getImageFileId(), null);
        bannerRepository.delete(banner);
        audit(operator, bannerId, "deleted");
    }

    private AdminBanner findForUpdate(Long bannerId) {
        return bannerRepository.findForUpdate(bannerId).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    }

    private static BannerContent contentOf(AdminBannerBody body) {
        String linkUrl = body.linkUrl() == null || body.linkUrl().isBlank() ? null : body.linkUrl().strip();
        if (linkUrl != null && !HttpsUrl.isValid(linkUrl) && !INTERNAL_PATH.matcher(linkUrl).matches()) {
            throw ApiException.invalidField("linkUrl", FieldErrorReason.FORMAT,
                    "https:// 주소나 /로 시작하는 서비스 안의 경로만 넣을 수 있어요");
        }
        StorableTime.check("startsAt", body.startsAt());
        StorableTime.check("endsAt", body.endsAt());
        if (body.startsAt() != null && body.endsAt() != null && !body.endsAt().isAfter(body.startsAt())) {
            throw ApiException.invalidField("endsAt", FieldErrorReason.RANGE, "종료 시각은 시작 시각보다 뒤여야 해요");
        }
        return new BannerContent(body.title().strip(), body.imageFileId(), body.altText().strip(), linkUrl,
                body.startsAt(), body.endsAt(), body.visible(), body.sortOrder());
    }

    private void audit(String operator, Long bannerId, String detail) {
        auditLogger.log(operator, AuditAction.BANNER_CHANGED, TARGET_TYPE, bannerId.toString(), detail);
    }
}
