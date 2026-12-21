package com.example.benefit.favorite;

import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.security.CurrentMember;
import com.example.benefit.favorite.dto.FavoriteList;
import com.example.benefit.favorite.dto.FavoriteSaveResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 관심 정책 API (NTF-01, S05·S06·S10·S12, 회원) / 담당: 이다원.
 * API-048 GET /favorites, API-049 PUT·API-050 DELETE /favorites/{policyId} (모두 /api/v1/me 아래).
 */
@RestController
@RequestMapping("/api/v1/me/favorites")
public class FavoriteController {

    private final FavoriteService favoriteService;

    public FavoriteController(FavoriteService favoriteService) {
        this.favoriteService = favoriteService;
    }

    /** API-048: 관심 정책 목록. sort: DEADLINE(기본) / SAVED_AT. */
    @GetMapping
    public ApiResponse<FavoriteList> list(@RequestParam(defaultValue = "DEADLINE") FavoriteSort sort,
                                          @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "20") int size) {
        FavoriteService.ListPage result = favoriteService.list(CurrentMember.id(), sort, page, size);
        return ApiResponse.of(result.list(), result.meta());
    }

    /** API-049: 관심 정책 저장(멱등). */
    @PutMapping("/{policyId}")
    public ApiResponse<FavoriteSaveResponse> save(@PathVariable Long policyId) {
        return ApiResponse.of(favoriteService.save(CurrentMember.id(), policyId));
    }

    /** API-050: 관심 정책 해제(멱등). */
    @DeleteMapping("/{policyId}")
    public ResponseEntity<Void> remove(@PathVariable Long policyId) {
        favoriteService.remove(CurrentMember.id(), policyId);
        return ResponseEntity.noContent().build();
    }
}
