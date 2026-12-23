package com.example.benefit.domain.contentfile.controller;

import com.example.benefit.common.security.OperatorAuthentication;
import com.example.benefit.domain.contentfile.service.ContentFileService;
import com.example.benefit.domain.contentfile.service.ContentFileService.OpenedFile;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "첨부 파일", description = "공지 첨부 파일과 배너 이미지 열기")
@RestController
@RequiredArgsConstructor
public class ContentFileController {

    /** 숨긴 공지의 파일이 오래 남지 않을 만큼만 캐시한다. */
    private static final Duration PUBLIC_CACHE = Duration.ofMinutes(5);

    private final ContentFileService contentFileService;

    /**
     * 파일 열기 (공개, 명세 외). 게시 중인 공지·노출 중인 배너의 파일은 누구나, 그 밖의 파일은 운영자만 열 수 있다(아니면 404).
     * 이미지는 화면에 바로 보이고 PDF는 내려받아진다
     */
    @GetMapping("/api/v1/files/{fileId}")
    public ResponseEntity<byte[]> open(@PathVariable Long fileId, Authentication authentication) {
        OpenedFile file = contentFileService.open(fileId, OperatorAuthentication.isOperator(authentication));
        ContentDisposition.Builder disposition = file.image() ? ContentDisposition.inline() : ContentDisposition.attachment();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        disposition.filename(file.fileName(), StandardCharsets.UTF_8).build().toString())
                // 8KB보다 작은 파일에는 Spring Security가 이 헤더를 붙이기 전에 응답이 나가서 직접 넣는다
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(file.isPublic() ? CacheControl.maxAge(PUBLIC_CACHE).cachePublic() : CacheControl.noStore())
                .contentType(MediaType.parseMediaType(file.contentType()))
                .body(file.content());
    }
}
