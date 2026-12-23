package com.example.benefit.domain.collection.repository;

import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.collection.service.PolicyDraft;
import com.example.benefit.domain.collection.service.PolicyMergeKeys;
import com.example.benefit.domain.collection.service.PolicyTexts;
import com.example.benefit.domain.document.service.PolicyDocumentFiller;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 수집 정규화본을 policies에 넣거나 고친다(DAT-01). 정책 엔티티는 읽기 전용이라 여기서 SQL로 쓴다.
 * <ul>
 *   <li>내용 열(원천 원문)이 하나도 안 바뀌었으면 행을 건드리지 않는다. 그래서 updated_at('내용 변경'·POLICY_CHANGED 기준)과
 *       source_modified_at('원천 수정')은 우리가 보여 주는 원문이 바뀔 때만 움직인다.</li>
 *   <li>원문에서 뽑은 열(분야·금액·병합 키·대상 지역)만 바뀌면 그 열만 고치고 updated_at은 그대로 둔다(뽑는 규칙을 고쳐도 '내용 변경' 알림이 가지 않게).</li>
 *   <li>글을 다듬는 규칙(PolicyTexts)이 바뀌면 저장된 글을 따로 고치고(tidyAfter) updated_at은 그대로 둔다. 다음 수집은 같은 글로 본다.</li>
 *   <li>정부24 지원조건은 원천 값과 다를 때만 그 정책의 행을 통째로 바꾼다.</li>
 *   <li>서류 원문(documents_text)은 서류 목록(policy_documents)으로도 나눠 둔다(PolicyDocumentFiller). 운영자가 저장한 목록은 건드리지 않는다.
 *       원문이 그대로여도 맞춰 보므로, 나누는 규칙을 고치면 다음 수집 때 반영된다.</li>
 *   <li>다른 원천에 정책명·기관(병합 키, PolicyMergeKeys)이 같은 정책이 딱 하나 있으면 새 행을 만들지 않고 그 정책에 합친다
 *       (policy_merged_sources). 합친 원천은 정책 내용을 바꾸지 않고, 원문은 policy_raw에 남는다.
 *       한 정책에는 원천마다 하나만 합치고, 후보가 둘 이상이면 어느 쪽인지 모르므로 합치지 않는다.</li>
 * </ul>
 */
@Repository
@RequiredArgsConstructor
public class CollectedPolicyWriter {
    /** 원문(내용 열) 기준 결과. 뽑은 열·지원조건만 바뀌면 UNCHANGED. MERGED는 다른 원천의 같은 정책에 처음 합친 경우. */
    public enum Result { CREATED, UPDATED, UNCHANGED, MERGED }

    private enum Kind { TEXT, DATETIME, BOOLEAN, LONG }

    private record Column(String name, Kind kind, Function<PolicyDraft, Object> value) {
    }

    private static final List<Column> CONTENT = List.of(
            new Column("name", Kind.TEXT, PolicyDraft::name),
            new Column("organization", Kind.TEXT, PolicyDraft::organization),
            new Column("policy_type", Kind.TEXT, d -> d.policyType() == null ? null : d.policyType().name()),
            new Column("source_category", Kind.TEXT, PolicyDraft::sourceCategory),
            new Column("apply_start_at", Kind.DATETIME, PolicyDraft::applyStartAt),
            new Column("apply_end_at", Kind.DATETIME, PolicyDraft::applyEndAt),
            new Column("apply_always_open", Kind.BOOLEAN, PolicyDraft::applyAlwaysOpen),
            new Column("apply_period_text", Kind.TEXT, PolicyDraft::applyPeriodText),
            new Column("apply_place_text", Kind.TEXT, PolicyDraft::applyPlaceText),
            new Column("apply_method_text", Kind.TEXT, PolicyDraft::applyMethodText),
            new Column("apply_url", Kind.TEXT, PolicyDraft::applyUrl),
            new Column("source_url", Kind.TEXT, PolicyDraft::sourceUrl),
            new Column("target_text", Kind.TEXT, PolicyDraft::targetText),
            new Column("selection_criteria", Kind.TEXT, PolicyDraft::selectionCriteria),
            new Column("support_content", Kind.TEXT, PolicyDraft::supportContent),
            new Column("support_period_text", Kind.TEXT, PolicyDraft::supportPeriodText),
            new Column("contact_text", Kind.TEXT, PolicyDraft::contactText),
            new Column("law_basis", Kind.TEXT, PolicyDraft::lawBasis),
            new Column("documents_text", Kind.TEXT, PolicyDraft::documentsText));

    /** 원문에서 뽑은 열 */
    private static final List<Column> DERIVED = List.of(
            new Column("category", Kind.TEXT, d -> d.category() == null ? null : d.category().name()),
            new Column("amount_text", Kind.TEXT, PolicyDraft::amountText),
            new Column("amount_value", Kind.LONG, PolicyDraft::amountValue),
            new Column("amount_cycle", Kind.TEXT, d -> d.amountCycle() == null ? null : d.amountCycle().name()),
            new Column("amount_exact", Kind.BOOLEAN, PolicyDraft::amountExact),
            new Column("merge_key", Kind.TEXT, d -> PolicyMergeKeys.of(d.name(), d.organization())),
            new Column("region_code", Kind.TEXT, PolicyDraft::regionCode),
            new Column("region_codes", Kind.TEXT, PolicyDraft::regionCodes));

    private static final List<Column> ALL = Stream.concat(CONTENT.stream(), DERIVED.stream()).toList();
    private static final String COLUMN_LIST = ALL.stream().map(Column::name).collect(Collectors.joining(", "));
    private static final int TIDY_CHUNK_SIZE = 500;

    private final JdbcClient jdbcClient;
    private final PolicyDocumentFiller documentFiller;
    private final Clock clock;

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Result upsert(CollectionSource source, String sourcePolicyId, PolicyDraft draft) {
        Optional<Stored> stored = find(source, sourcePolicyId);
        long id;
        Result result;
        if (stored.isEmpty()) {
            Optional<Long> merged = mergedInto(source, sourcePolicyId);
            Optional<Long> target = merged.isPresent() ? Optional.empty() : mergeTarget(source, draft);
            if (merged.isPresent()) {
                id = merged.get();
                result = Result.UNCHANGED;
            } else if (target.isPresent()) {
                id = target.get();
                merge(source, sourcePolicyId, id);
                result = Result.MERGED;
            } else {
                insert(source, sourcePolicyId, draft);
                id = find(source, sourcePolicyId).orElseThrow().id();
                result = Result.CREATED;
            }
        } else {
            id = stored.get().id();
            if (!stored.get().content().equals(values(CONTENT, draft))) {
                update(id, draft);
                result = Result.UPDATED;
            } else {
                if (!stored.get().derived().equals(values(DERIVED, draft))) {
                    updateDerived(id, draft);
                }
                result = Result.UNCHANGED;
            }
        }
        if (draft.supportConditions() != null) {
            syncConditions(id, draft.supportConditions());
        }
        if (stored.isPresent() || result == Result.CREATED) {
            // 다른 원천의 정책에 합친 것이면 그 정책의 원문이 따로 있어 채우지 않는다
            documentFiller.fill(id, draft.documentsText());
        }
        return result;
    }

    /**
     * 이 ID 다음 정책 한 묶음의 저장된 글을 지금 규칙({@link PolicyTexts})으로 다시 다듬는다. 이미 다듬은 글이면 아무것도 쓰지 않는다.
     * 원천의 내용이 바뀐 것이 아니므로 updated_at은 그대로 둔다. 읽은 뒤 수집이 고친 정책(updated_at이 달라진 정책)은 이미 지금 규칙으로
     * 저장됐으니 건너뛴다.
     *
     * @return 남은 정책이 없으면 empty
     */
    public Optional<TidiedChunk> tidyAfter(long policyId) {
        List<StoredTexts> policies = jdbcClient.sql("SELECT id, updated_at, " + COLUMN_LIST
                        + " FROM policies WHERE id > :policyId AND source IS NOT NULL ORDER BY id LIMIT :limit")
                .param("policyId", policyId)
                .param("limit", TIDY_CHUNK_SIZE)
                .query(CollectedPolicyWriter::storedTexts)
                .list();
        if (policies.isEmpty()) {
            return Optional.empty();
        }
        int tidied = 0;
        for (StoredTexts policy : policies) {
            if (!policy.tidied().isEmpty() && updateTexts(policy)) {
                tidied++;
                if (policy.tidied().containsKey("documents_text")) {
                    documentFiller.fill(policy.id(), policy.tidied().get("documents_text"));
                }
            }
        }
        return Optional.of(new TidiedChunk(policies.getLast().id(), tidied));
    }

    private boolean updateTexts(StoredTexts policy) {
        String assignments = policy.tidied().keySet().stream().map(name -> name + " = :" + name).collect(Collectors.joining(", "));
        return jdbcClient.sql("UPDATE policies SET " + assignments
                        + ", updated_at = updated_at WHERE id = :id AND updated_at = :updatedAt")
                .params(policy.tidied())
                .param("id", policy.id())
                .param("updatedAt", policy.updatedAt(), Types.TIMESTAMP)
                .update() > 0;
    }

    private Optional<Stored> find(CollectionSource source, String sourcePolicyId) {
        return jdbcClient.sql("SELECT id, " + COLUMN_LIST
                        + " FROM policies WHERE source = :source AND source_policy_id = :sourcePolicyId")
                .param("source", source.name())
                .param("sourcePolicyId", sourcePolicyId)
                .query(CollectedPolicyWriter::stored)
                .optional();
    }

    /** 이미 다른 원천의 정책에 합쳐 둔 원천 정책이면 그 정책 ID */
    private Optional<Long> mergedInto(CollectionSource source, String sourcePolicyId) {
        return jdbcClient.sql("""
                        SELECT policy_id FROM policy_merged_sources
                        WHERE source = :source AND source_policy_id = :sourcePolicyId
                        """)
                .param("source", source.name())
                .param("sourcePolicyId", sourcePolicyId)
                .query(Long.class)
                .optional();
    }

    /**
     * 합칠 정책: 다른 원천에서 수집한 정책 가운데 병합 키가 같고 이 원천을 아직 합치지 않은 것이 딱 하나일 때 그 정책.
     * 같은 원천의 정책에는 합치지 않는다(원천이 서로 다른 정책으로 둔 것이므로).
     */
    private Optional<Long> mergeTarget(CollectionSource source, PolicyDraft draft) {
        String mergeKey = PolicyMergeKeys.of(draft.name(), draft.organization());
        if (mergeKey == null) {
            return Optional.empty();
        }
        List<Long> candidates = jdbcClient.sql("""
                        SELECT p.id FROM policies p
                        WHERE p.merge_key = :mergeKey AND p.source IS NOT NULL AND p.source <> :source
                          AND NOT EXISTS (SELECT 1 FROM policy_merged_sources m WHERE m.policy_id = p.id AND m.source = :source)
                        ORDER BY p.id
                        LIMIT 2
                        """)
                .param("mergeKey", mergeKey)
                .param("source", source.name())
                .query(Long.class)
                .list();
        return candidates.size() == 1 ? Optional.of(candidates.get(0)) : Optional.empty();
    }

    private void merge(CollectionSource source, String sourcePolicyId, long policyId) {
        jdbcClient.sql("""
                        INSERT INTO policy_merged_sources (source, source_policy_id, policy_id, merged_at)
                        VALUES (:source, :sourcePolicyId, :policyId, :mergedAt)
                        """)
                .param("source", source.name())
                .param("sourcePolicyId", sourcePolicyId)
                .param("policyId", policyId)
                .param("mergedAt", LocalDateTime.now(clock), Types.TIMESTAMP)
                .update();
    }

    private void insert(CollectionSource source, String sourcePolicyId, PolicyDraft draft) {
        String params = ALL.stream().map(column -> ":" + column.name()).collect(Collectors.joining(", "));
        JdbcClient.StatementSpec statement = jdbcClient.sql("INSERT INTO policies (source, source_policy_id, source_modified_at, "
                        + COLUMN_LIST + ") VALUES (:source, :sourcePolicyId, :sourceModifiedAt, " + params + ")")
                .param("source", source.name())
                .param("sourcePolicyId", sourcePolicyId)
                .param("sourceModifiedAt", draft.sourceModifiedAt(), Types.TIMESTAMP);
        bind(statement, ALL, draft).update();
    }

    private void update(long id, PolicyDraft draft) {
        JdbcClient.StatementSpec statement = jdbcClient.sql("UPDATE policies SET source_modified_at = :sourceModifiedAt, "
                        + assignments(ALL) + " WHERE id = :id")
                .param("id", id)
                .param("sourceModifiedAt", draft.sourceModifiedAt(), Types.TIMESTAMP);
        bind(statement, ALL, draft).update();
    }

    /** 뽑은 열만 고친다. updated_at을 제 값으로 적어 ON UPDATE로 바뀌지 않게 한다. */
    private void updateDerived(long id, PolicyDraft draft) {
        JdbcClient.StatementSpec statement = jdbcClient.sql("UPDATE policies SET " + assignments(DERIVED)
                        + ", updated_at = updated_at WHERE id = :id")
                .param("id", id);
        bind(statement, DERIVED, draft).update();
    }

    /** 정부24 지원조건을 원천 값으로 맞춘다. 같으면 건드리지 않는다. */
    private void syncConditions(long policyId, Map<String, String> conditions) {
        Map<String, String> stored = jdbcClient.sql(
                        "SELECT ja_code, condition_value FROM policy_conditions_gov24 WHERE policy_id = :policyId")
                .param("policyId", policyId)
                .query((rs, rowNum) -> Map.entry(rs.getString("ja_code"), rs.getString("condition_value")))
                .list()
                .stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        if (stored.equals(conditions)) {
            return;
        }
        jdbcClient.sql("DELETE FROM policy_conditions_gov24 WHERE policy_id = :policyId")
                .param("policyId", policyId)
                .update();
        conditions.forEach((code, value) -> jdbcClient.sql("""
                        INSERT INTO policy_conditions_gov24 (policy_id, ja_code, condition_value)
                        VALUES (:policyId, :code, :value)
                        """)
                .param("policyId", policyId)
                .param("code", code)
                .param("value", value)
                .update());
    }

    private static String assignments(List<Column> columns) {
        return columns.stream().map(column -> column.name() + " = :" + column.name()).collect(Collectors.joining(", "));
    }

    private static JdbcClient.StatementSpec bind(JdbcClient.StatementSpec statement, List<Column> columns, PolicyDraft draft) {
        for (Column column : columns) {
            statement = statement.param(column.name(), column.value().apply(draft), sqlType(column.kind()));
        }
        return statement;
    }

    private static List<Object> values(List<Column> columns, PolicyDraft draft) {
        List<Object> values = new ArrayList<>(columns.size());
        for (Column column : columns) {
            values.add(column.value().apply(draft));
        }
        return values;
    }

    private record Stored(long id, List<Object> content, List<Object> derived) {
    }

    private static Stored stored(ResultSet rs, int rowNum) throws SQLException {
        return new Stored(rs.getLong("id"), read(rs, CONTENT), read(rs, DERIVED));
    }

    /** @param tidied 다시 다듬으면 달라지는 열과 그 글. 없으면 고칠 것이 없는 정책 */
    private record StoredTexts(long id, LocalDateTime updatedAt, Map<String, String> tidied) {
    }

    private static StoredTexts storedTexts(ResultSet rs, int rowNum) throws SQLException {
        Map<String, String> tidied = new LinkedHashMap<>();
        for (Column column : ALL) {
            if (column.kind() == Kind.TEXT) {
                String text = rs.getString(column.name());
                String tidy = PolicyTexts.tidy(text);
                if (tidy != null && !tidy.equals(text)) {
                    tidied.put(column.name(), tidy);
                }
            }
        }
        if (tidied.containsKey("name") || tidied.containsKey("organization")) {
            tidied.put("merge_key", PolicyMergeKeys.of(tidied.getOrDefault("name", rs.getString("name")),
                    tidied.getOrDefault("organization", rs.getString("organization"))));
        }
        return new StoredTexts(rs.getLong("id"), rs.getObject("updated_at", LocalDateTime.class), tidied);
    }

    /**
     * 다시 다듬은 한 묶음의 결과.
     *
     * @param lastPolicyId 마지막으로 본 정책
     * @param tidied       글을 고친 정책 수
     */
    public record TidiedChunk(long lastPolicyId, int tidied) {
    }

    private static List<Object> read(ResultSet rs, List<Column> columns) throws SQLException {
        List<Object> values = new ArrayList<>(columns.size());
        for (Column column : columns) {
            values.add(switch (column.kind()) {
                case TEXT -> rs.getString(column.name());
                case DATETIME -> rs.getObject(column.name(), LocalDateTime.class);
                case BOOLEAN -> rs.getBoolean(column.name());
                case LONG -> rs.getObject(column.name(), Long.class);
            });
        }
        return values;
    }

    private static int sqlType(Kind kind) {
        return switch (kind) {
            case TEXT -> Types.VARCHAR;
            case DATETIME -> Types.TIMESTAMP;
            case BOOLEAN -> Types.BOOLEAN;
            case LONG -> Types.BIGINT;
        };
    }
}
