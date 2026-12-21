package com.example.benefit.legal;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.legal.dto.LegalDocument;
import com.example.benefit.legal.dto.LegalDocumentCreateRequest;
import com.example.benefit.legal.dto.LegalDocumentVersion;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * {@link LegalDocumentService} JPA 구현체.
 */
@Service
@Transactional(readOnly = true)
public class LegalDocumentServiceImpl implements LegalDocumentService {

    private final LegalDocumentRepository repository;

    public LegalDocumentServiceImpl(LegalDocumentRepository repository) {
        this.repository = repository;
    }

    @Override
    public LegalDocument get(LegalDocumentType type, String version) {
        LocalDate today = KstTime.today();
        Long currentId = currentId(type, today);
        LegalDocumentEntity e = (version == null || version.isBlank())
                ? repository.findFirstByTypeAndEffectiveFromLessThanEqualOrderByEffectiveFromDescIdDesc(type, today)
                        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND))
                : repository.findByTypeAndVersion(type, version.trim())
                        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        return new LegalDocument(e.getType(), e.getVersion(), e.getTitle(), e.getContent(), e.getEffectiveFrom(),
                e.getId().equals(currentId));
    }

    @Override
    public List<LegalDocumentVersion> versions(LegalDocumentType type) {
        LocalDate today = KstTime.today();
        Long currentId = currentId(type, today);
        return repository.findByTypeOrderByEffectiveFromDescIdDesc(type).stream()
                .map(e -> new LegalDocumentVersion(
                        e.getVersion(),
                        e.getTitle(),
                        e.getEffectiveFrom(),
                        e.getId().equals(currentId),
                        e.getEffectiveFrom().isAfter(today)))
                .toList();
    }

    @Override
    @Transactional
    public LegalDocument create(LegalDocumentCreateRequest request) {
        LegalDocumentType type = LegalDocumentType.from(request.type());
        String version = request.version().trim();
        LocalDate today = KstTime.today();
        if (request.effectiveFrom().isBefore(today)) {
            // 이미 지난 날짜로 넣으면 그 사이 사용자가 본 문서 이력이 바뀐다
            throw new ApiException(ErrorCode.INVALID_INPUT, ErrorCode.INVALID_INPUT.userMessage(),
                    List.of(new ApiException.FieldError("effectiveFrom", "RANGE", "시행일은 오늘 이후여야 해요")));
        }
        if (repository.findByTypeAndVersion(type, version).isPresent()) {
            throw new ApiException(ErrorCode.LEGAL_DOCUMENT_VERSION_EXISTS);
        }
        LegalDocumentEntity saved;
        try {
            saved = repository.saveAndFlush(LegalDocumentEntity.create(
                    type, version, request.title().trim(), request.content(), request.effectiveFrom()));
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(ErrorCode.LEGAL_DOCUMENT_VERSION_EXISTS);
        }
        return new LegalDocument(saved.getType(), saved.getVersion(), saved.getTitle(), saved.getContent(),
                saved.getEffectiveFrom(), saved.getId().equals(currentId(type, today)));
    }

    private Long currentId(LegalDocumentType type, LocalDate today) {
        return repository.findFirstByTypeAndEffectiveFromLessThanEqualOrderByEffectiveFromDescIdDesc(type, today)
                .map(LegalDocumentEntity::getId)
                .orElse(null);
    }
}
