package com.example.benefit.domain.document.service;

import com.example.benefit.domain.document.entity.DocumentListOrigin;
import com.example.benefit.domain.document.entity.DocumentMaster;
import com.example.benefit.domain.document.parser.DocumentTextParser;
import com.example.benefit.domain.document.parser.ParsedDocument;
import com.example.benefit.domain.document.repository.DocumentMasterRepository;
import com.example.benefit.domain.document.repository.PolicyDocumentListRepository;
import com.example.benefit.domain.document.repository.PolicyDocumentListRepository.DocumentRow;
import com.example.benefit.domain.document.repository.PolicyDocumentListRepository.DocumentsText;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 수집한 원문의 서류 문구를 나눠({@link DocumentTextParser}) 정책 서류 목록을 채운다(DOC-01). 서류 문구에 서류가 없으면 신청 방법 글에서 찾는다.
 * 운영자가 저장한 목록은 건드리지 않고, 나눈 결과가 지금 목록과 같으면 아무것도 쓰지 않는다. 그래서 몇 번을 돌려도 결과가 같다.
 * 회원의 준비 체크는 정책·서류 기준으로 따로 저장돼 있어 목록을 다시 만들어도 남는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PolicyDocumentFiller {

    private static final int CHUNK_SIZE = 200;

    private final PolicyDocumentListRepository listRepository;
    private final DocumentMasterRepository masterRepository;

    /** 정책 하나의 목록을 저장된 원문으로 채운다. 정책을 넣거나 고친 트랜잭션 안에서 부르면 정책과 함께 커밋된다. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void fill(long policyId) {
        List<DocumentsText> texts = listRepository.findTexts(List.of(policyId));
        if (!texts.isEmpty()) {
            fill(texts);
        }
    }

    /**
     * 이 ID 다음 정책들의 목록을 한 묶음 채운다. 잠금을 오래 쥐지 않도록 묶음마다 커밋한다.
     *
     * @return 남은 정책이 없으면 empty
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Optional<Chunk> fillAfter(long policyId) {
        List<DocumentsText> texts = listRepository.findTextsAfter(policyId, CHUNK_SIZE);
        return texts.isEmpty() ? Optional.empty() : Optional.of(fill(texts));
    }

    private Chunk fill(List<DocumentsText> texts) {
        List<Long> policyIds = texts.stream().map(DocumentsText::policyId).toList();
        Map<Long, DocumentListOrigin> origins = listRepository.findOrigins(policyIds);
        Map<Long, List<DocumentRow>> stored = listRepository.findRows(policyIds);
        Map<String, Long> masterIds = masterRepository.findAllByOrderByIdAsc().stream()
                .collect(Collectors.toMap(DocumentMaster::getName, DocumentMaster::getId));
        Map<DocumentsText, List<DocumentRow>> changed = new LinkedHashMap<>();
        int kept = 0;
        for (DocumentsText text : texts) {
            DocumentListOrigin origin = origins.get(text.policyId());
            List<DocumentRow> current = stored.getOrDefault(text.policyId(), List.of());
            // 만든 쪽을 모르는 목록은 운영자가 넣었을 수 있어 그대로 둔다
            if (origin == DocumentListOrigin.OPERATOR || origin == null && !current.isEmpty()) {
                kept++;
                continue;
            }
            rowsOf(text, masterIds).filter(rows -> !rows.equals(current)).ifPresent(rows -> changed.put(text, rows));
        }
        return new Chunk(policyIds.getLast(), texts.size(), changed.isEmpty() ? 0 : replace(changed, masterIds), kept);
    }

    /** @return 바꾼 정책 수 */
    private int replace(Map<DocumentsText, List<DocumentRow>> changed, Map<String, Long> masterIds) {
        List<Long> locked = listRepository.lockForFill(changed.keySet().stream().map(DocumentsText::policyId).toList());
        if (locked.isEmpty()) {
            return 0;
        }
        List<Long> policyIds = new ArrayList<>();
        List<DocumentRow> rows = new ArrayList<>();
        for (DocumentsText latest : listRepository.findTexts(locked)) {
            // 잠그기를 기다리는 동안 수집이 원문을 바꿨으면 새 원문으로 다시 나눈다
            Optional.ofNullable(changed.get(latest)).or(() -> rowsOf(latest, masterIds)).ifPresent(found -> {
                policyIds.add(latest.policyId());
                rows.addAll(found);
            });
        }
        if (!policyIds.isEmpty()) {
            listRepository.replaceRows(policyIds, rows);
        }
        return policyIds.size();
    }

    /** 원문에서 나눈 목록. 나누다 실패하면 empty(지금 목록을 그대로 두고, 수집도 멈추지 않게 한다). */
    private static Optional<List<DocumentRow>> rowsOf(DocumentsText text, Map<String, Long> masterIds) {
        List<ParsedDocument> documents;
        try {
            documents = DocumentTextParser.parse(text.documentsText(), text.applyMethodText());
        } catch (RuntimeException | StackOverflowError e) {
            log.warn("Could not split the document text of policy {}: {}", text.policyId(), e.toString());
            return Optional.empty();
        }
        List<DocumentRow> rows = new ArrayList<>();
        for (ParsedDocument document : documents) {
            Long documentId = masterIds.get(document.name());
            if (documentId == null) {
                log.warn("Document '{}' of policy {} is not in document_masters", document.name(), text.policyId());
                continue;
            }
            rows.add(new DocumentRow(text.policyId(), documentId, document.requirement(), document.conditionText(), document.govCheck(),
                    document.needsAgencyCheck(), document.validityText(), document.sourceText(), rows.size()));
        }
        return Optional.of(rows);
    }

    /**
     * 한 묶음의 결과.
     *
     * @param lastPolicyId 마지막으로 본 정책
     * @param policies     본 정책 수
     * @param filled       목록을 새로 만들거나 바꾼 정책 수
     * @param kept         운영자 목록이라 그대로 둔 정책 수
     */
    public record Chunk(long lastPolicyId, int policies, int filled, int kept) {
    }
}
