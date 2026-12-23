package com.example.benefit.domain.banner.controller;

import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.response.PageResult;
import com.example.benefit.domain.banner.dto.AdminBannerCreateRequest;
import com.example.benefit.domain.banner.dto.AdminBannerItem;
import com.example.benefit.domain.banner.dto.AdminBannerUpdateRequest;
import com.example.benefit.domain.banner.service.BannerAdminService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "운영자 - 배너", description = "배너 등록·수정·삭제")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/banners")
public class AdminBannerController {

    private final BannerAdminService bannerAdminService;

    /**
     * API-145 배너 목록 (운영자 EDITOR, MANAGER). 화면에 보이는 순. 숨긴 것과 기간이 지난 것도 준다
     *
     * @param page 0부터
     * @param size 50까지
     */
    @GetMapping
    public ApiResponse<List<AdminBannerItem>> list(@RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "20") int size) {
        PageResult<AdminBannerItem> result = bannerAdminService.list(page, size);
        return ApiResponse.of(result.items(), result.meta());
    }

    /** API-146 배너 등록 (운영자 EDITOR) */
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping
    public ApiResponse<AdminBannerItem> create(@Valid @RequestBody AdminBannerCreateRequest request, Principal operator) {
        return ApiResponse.of(bannerAdminService.create(request, operator.getName()));
    }

    /** API-147 배너 수정 (운영자 EDITOR). 다른 운영자가 먼저 고쳤으면 409 VERSION_CONFLICT */
    @PutMapping("/{bannerId}")
    public ApiResponse<AdminBannerItem> update(@PathVariable Long bannerId,
                                               @Valid @RequestBody AdminBannerUpdateRequest request, Principal operator) {
        return ApiResponse.of(bannerAdminService.update(bannerId, request, operator.getName()));
    }

    /** API-148 배너 삭제 (운영자 EDITOR). 쓰던 이미지는 다른 곳에서 쓰지 않으면 24시간 뒤에 지워진다 */
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @DeleteMapping("/{bannerId}")
    public void delete(@PathVariable Long bannerId, Principal operator) {
        bannerAdminService.delete(bannerId, operator.getName());
    }
}
