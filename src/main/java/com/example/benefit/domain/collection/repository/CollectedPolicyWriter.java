package com.example.benefit.domain.collection.repository;

import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.collection.service.PolicyDraft;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 수집 정규화본을 policies에 넣거나 고친다(DAT-01). 정책 엔티티는 읽기 전용이라 여기서 SQL로 쓴다.
 * 내용 열이 하나도 안 바뀌었으면 행을 건드리지 않는다. 그래서 updated_at('내용 변경'·POLICY_CHANGED 기준)과
 * source_modified_at('원천 수정')은 우리가 보여 주는 내용이 바뀔 때만 움직인다.
 */
@Repository
@RequiredArgsConstructor
public class CollectedPolicyWriter {

    public enum Result { CREATED, UPDATED, UNCHANGED }

    private enum Kind { TEXT, DATETIME, BOOLEAN }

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

    private static final String COLUMN_LIST = CONTENT.stream().map(Column::name).collect(Collectors.joining(", "));

    private final JdbcClient jdbcClient;

    public Result upsert(CollectionSource source, String sourcePolicyId, PolicyDraft draft) {
        Optional<Stored> stored = jdbcClient.sql("SELECT id, " + COLUMN_LIST
                        + " FROM policies WHERE source = :source AND source_policy_id = :sourcePolicyId")
                .param("source", source.name())
                .param("sourcePolicyId", sourcePolicyId)
                .query(CollectedPolicyWriter::stored)
                .optional();
        if (stored.isEmpty()) {
            insert(source, sourcePolicyId, draft);
            return Result.CREATED;
        }
        List<Object> next = values(draft);
        if (stored.get().values().equals(next)) {
            return Result.UNCHANGED;
        }
        update(stored.get().id(), draft);
        return Result.UPDATED;
    }

    private void insert(CollectionSource source, String sourcePolicyId, PolicyDraft draft) {
        String params = CONTENT.stream().map(column -> ":" + column.name()).collect(Collectors.joining(", "));
        JdbcClient.StatementSpec statement = jdbcClient.sql("INSERT INTO policies (source, source_policy_id, source_modified_at, "
                        + COLUMN_LIST + ") VALUES (:source, :sourcePolicyId, :sourceModifiedAt, " + params + ")")
                .param("source", source.name())
                .param("sourcePolicyId", sourcePolicyId);
        bind(statement, draft).update();
    }

    private void update(long id, PolicyDraft draft) {
        String assignments = CONTENT.stream().map(column -> column.name() + " = :" + column.name())
                .collect(Collectors.joining(", "));
        JdbcClient.StatementSpec statement = jdbcClient.sql("UPDATE policies SET source_modified_at = :sourceModifiedAt, "
                        + assignments + " WHERE id = :id")
                .param("id", id);
        bind(statement, draft).update();
    }

    private static JdbcClient.StatementSpec bind(JdbcClient.StatementSpec statement, PolicyDraft draft) {
        statement = statement.param("sourceModifiedAt", draft.sourceModifiedAt(), Types.TIMESTAMP);
        for (Column column : CONTENT) {
            statement = statement.param(column.name(), column.value().apply(draft), sqlType(column.kind()));
        }
        return statement;
    }

    private static List<Object> values(PolicyDraft draft) {
        List<Object> values = new ArrayList<>(CONTENT.size());
        for (Column column : CONTENT) {
            values.add(column.value().apply(draft));
        }
        return values;
    }

    private record Stored(long id, List<Object> values) {
    }

    private static Stored stored(ResultSet rs, int rowNum) throws SQLException {
        List<Object> values = new ArrayList<>(CONTENT.size());
        for (Column column : CONTENT) {
            values.add(switch (column.kind()) {
                case TEXT -> rs.getString(column.name());
                case DATETIME -> rs.getObject(column.name(), LocalDateTime.class);
                case BOOLEAN -> rs.getBoolean(column.name());
            });
        }
        return new Stored(rs.getLong("id"), values);
    }

    private static int sqlType(Kind kind) {
        return switch (kind) {
            case TEXT -> Types.VARCHAR;
            case DATETIME -> Types.TIMESTAMP;
            case BOOLEAN -> Types.BOOLEAN;
        };
    }
}
