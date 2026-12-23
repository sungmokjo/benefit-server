package com.example.benefit.domain.contentfile.service;

import com.example.benefit.common.audit.AuditAction;
import com.example.benefit.common.audit.AuditLogger;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.error.FieldErrorReason;
import com.example.benefit.domain.contentfile.dto.ContentFileInfo;
import com.example.benefit.domain.contentfile.entity.ContentFile;
import com.example.benefit.domain.contentfile.entity.ContentFileData;
import com.example.benefit.domain.contentfile.repository.ContentFileDataRepository;
import com.example.benefit.domain.contentfile.repository.ContentFileRepository;
import com.example.benefit.domain.documentreview.service.DocumentFileType;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.text.Normalizer;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

/** 공지 첨부 파일·배너 이미지(ADM-04, API-138·139). */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ContentFileService {

    /** 어디에도 연결되지 않은 파일을 두는 시간 */
    static final Duration UNLINKED_RETENTION = Duration.ofHours(24);

    private static final long MAX_FILE_BYTES = 10L * 1024 * 1024;
    private static final int MAX_FILE_NAME = 255;
    private static final String TARGET_TYPE = "FILE";

    private static final Map<String, DocumentFileType> TYPE_BY_EXTENSION = Map.of(
            "pdf", DocumentFileType.PDF,
            "jpg", DocumentFileType.JPEG,
            "jpeg", DocumentFileType.JPEG,
            "png", DocumentFileType.PNG);
    private static final Map<DocumentFileType, String> CONTENT_TYPES = Map.of(
            DocumentFileType.PDF, "application/pdf",
            DocumentFileType.JPEG, "image/jpeg",
            DocumentFileType.PNG, "image/png");

    private final ContentFileRepository fileRepository;
    private final ContentFileDataRepository dataRepository;
    private final AuditLogger auditLogger;
    private final Clock clock;

    /** API-138 올리기. 확장자와 파일 앞부분(매직 바이트)이 같은 형식이어야 한다. */
    @Transactional
    public ContentFileInfo upload(MultipartFile file, String operator) {
        if (file.isEmpty()) {
            throw ApiException.invalidField("file", FieldErrorReason.REQUIRED, "필수 입력값이에요");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new ApiException(ErrorCode.FILE_TOO_LARGE);
        }
        String fileName = fileNameOf(file);
        byte[] content = bytesOf(file);
        String contentType = contentTypeOf(fileName, content);

        ContentFile saved = fileRepository.save(
                ContentFile.upload(fileName, contentType, content.length, operator, LocalDateTime.now(clock)));
        dataRepository.save(new ContentFileData(saved.getId(), content));
        auditLogger.log(operator, AuditAction.FILE_UPLOADED, TARGET_TYPE, saved.getId().toString(),
                "contentType=" + contentType + ", size=" + content.length);
        return ContentFileInfo.from(saved);
    }

    /** API-139 삭제. 공지나 배너에서 쓰는 중이면 409. 삭제한 공지에만 붙어 있던 파일은 지울 수 있다. */
    @Transactional
    public void delete(Long fileId, String actor) {
        ContentFile file = fileRepository.findAllForUpdate(List.of(fileId)).stream().findFirst()
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        if (fileRepository.isInUse(fileId)) {
            throw new ApiException(ErrorCode.FILE_IN_USE);
        }
        fileRepository.deleteRemainingLinks(fileId);
        fileRepository.deleteRow(fileId);
        auditLogger.log(actor, AuditAction.FILE_DELETED, TARGET_TYPE, fileId.toString(),
                "contentType=" + file.getContentType() + ", size=" + file.getFileSize());
    }

    /**
     * 파일 열기. 누구나 볼 수 있는 공지·배너에 연결된 파일만 주고, 그 밖의 파일(임시 저장한 공지의 첨부 등)은 운영자에게만 준다.
     */
    public OpenedFile open(Long fileId, boolean operator) {
        boolean isPublic = fileRepository.isPublic(fileId, OffsetDateTime.now(clock));
        if (!isPublic && !operator) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        ContentFile file = fileRepository.findById(fileId).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        byte[] content = dataRepository.findById(fileId).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND)).getContent();
        return new OpenedFile(file.getFileName(), file.getContentType(), file.isImage(), content, isPublic);
    }

    /** @param isPublic 로그인하지 않아도 볼 수 있는 파일인지 */
    public record OpenedFile(String fileName, String contentType, boolean image, byte[] content, boolean isPublic) {
    }

    /** 공지 첨부를 before에서 after로 바꿀 때 부른다. 없는 파일이면 {@code attachmentIds[i]} 오류. */
    @Transactional
    public void relinkAttachments(List<Long> before, List<Long> after) {
        Map<Long, ContentFile> found = relink(before, after);
        for (int i = 0; i < after.size(); i++) {
            if (!found.containsKey(after.get(i))) {
                throw missingFile("attachmentIds[" + i + "]");
            }
        }
    }

    /** 배너 이미지를 바꿀 때 부른다. 새로 등록하면 before가 null, 배너를 지우면 after가 null이다. */
    @Transactional
    public void relinkImage(Long before, Long after) {
        Map<Long, ContentFile> found = relink(
                before == null ? List.of() : List.of(before), after == null ? List.of() : List.of(after));
        if (after == null) {
            return;
        }
        ContentFile image = found.get(after);
        if (image == null) {
            throw missingFile("imageFileId");
        }
        if (!image.isImage()) {
            throw ApiException.invalidField("imageFileId", FieldErrorReason.FORMAT, "배너에는 JPG·PNG 이미지만 쓸 수 있어요");
        }
    }

    /**
     * 연결하는 동안 지워지지 않게 잠그고, 연결에서 빠진 파일은 지금 끊긴 것으로 적는다. 다른 곳에도 연결돼 있지 않으면 24시간 뒤에 지워진다.
     */
    private Map<Long, ContentFile> relink(List<Long> before, List<Long> after) {
        Set<Long> all = new HashSet<>(before);
        all.addAll(after);
        if (all.isEmpty()) {
            return Map.of();
        }
        Map<Long, ContentFile> found = byId(fileRepository.findAllForUpdate(all));
        List<Long> removed = before.stream().filter(fileId -> !after.contains(fileId)).toList();
        if (!removed.isEmpty()) {
            fileRepository.markUnlinked(removed, LocalDateTime.now(clock));
        }
        return found;
    }

    private static ApiException missingFile(String field) {
        return ApiException.invalidField(field, FieldErrorReason.FORMAT, "없는 파일이에요. 다시 올려 주세요");
    }

    /** 요청한 순서대로 돌려준다. */
    public List<ContentFileInfo> infosOf(List<Long> fileIds) {
        Map<Long, ContentFile> files = byId(fileRepository.findAllById(fileIds));
        return fileIds.stream().map(files::get).map(ContentFileInfo::from).toList();
    }

    List<Long> findExpired() {
        return fileRepository.findUnlinkedSince(LocalDateTime.now(clock).minus(UNLINKED_RETENTION));
    }

    private static Map<Long, ContentFile> byId(List<ContentFile> files) {
        return files.stream().collect(Collectors.toMap(ContentFile::getId, Function.identity()));
    }

    private static String contentTypeOf(String fileName, byte[] content) {
        String extension = StringUtils.getFilenameExtension(fileName);
        DocumentFileType byExtension = extension == null ? null
                : TYPE_BY_EXTENSION.get(extension.toLowerCase(Locale.ROOT));
        return DocumentFileType.detect(content)
                .filter(detected -> detected == byExtension)
                .map(CONTENT_TYPES::get)
                .orElseThrow(() -> new ApiException(ErrorCode.UNSUPPORTED_FILE_TYPE));
    }

    /** 경로가 섞여 오면 파일 이름만 남기고, macOS가 풀어서 보낸 한글 자모를 합친다. */
    private static String fileNameOf(MultipartFile file) {
        String original = StringUtils.cleanPath(String.valueOf(file.getOriginalFilename()));
        String fileName = Normalizer.normalize(original.substring(original.lastIndexOf('/') + 1), Normalizer.Form.NFC)
                .replaceAll("\\p{Cntrl}", "").strip();
        if (fileName.length() > MAX_FILE_NAME) {
            throw ApiException.invalidField("file", FieldErrorReason.RANGE, "파일 이름을 255자 이하로 줄여 주세요");
        }
        return fileName;
    }

    private static byte[] bytesOf(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
