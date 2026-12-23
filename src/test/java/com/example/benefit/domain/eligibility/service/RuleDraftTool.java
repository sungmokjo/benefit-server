package com.example.benefit.domain.eligibility.service;

import com.example.benefit.domain.collection.entity.CollectionSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * 규칙 파일 초안 도구. 쓰는 법은 docs/eligibility-rules.md에 있다.
 * DB는 읽기만 하고, 초안은 git에 올라가지 않는 build/rule-drafts에 원문과 함께 쓴다.
 */
final class RuleDraftTool {

    private static final Path OUTPUT = Path.of("build", "rule-drafts");
    private static final JsonMapper JSON = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();

    private RuleDraftTool() {
    }

    /** @param args 원천:원천 정책 ID(예: YOUTH_CENTER:20250101005400210001) 여러 개 */
    public static void main(String[] args) throws SQLException, IOException {
        if (args.length == 0) {
            throw new IllegalArgumentException("정책을 원천:원천 정책 ID로 적어 주세요. 예: YOUTH_CENTER:20250101005400210001");
        }
        Files.createDirectories(OUTPUT);
        try (Connection connection = DriverManager.getConnection(
                env("DB_URL"), env("DB_USERNAME"), env("DB_PASSWORD"))) {
            connection.setReadOnly(true);
            for (String arg : args) {
                String[] key = arg.split(":", 2);
                write(connection, CollectionSource.valueOf(key[0]), key[1]);
            }
        }
    }

    private static void write(Connection connection, CollectionSource source, String sourcePolicyId)
            throws SQLException, IOException {
        try (PreparedStatement select = connection.prepareStatement("""
                SELECT id, name, source_url, target_text, selection_criteria, support_content FROM policies
                 WHERE source = ? AND source_policy_id = ?
                """)) {
            select.setString(1, source.name());
            select.setString(2, sourcePolicyId);
            ResultSet policy = select.executeQuery();
            if (!policy.next()) {
                System.out.println("없는 정책(다른 원천에 합쳐졌을 수 있음): " + source + ":" + sourcePolicyId);
                return;
            }
            JsonNode raw = source == CollectionSource.YOUTH_CENTER ? latestRaw(connection, source, sourcePolicyId)
                    : JSON.createObjectNode();
            RuleDraft draft = RuleDraft.of(new RuleDraft.Source(source, sourcePolicyId, policy.getString("name"),
                    policy.getString("source_url"), text(policy, "target_text") + "\n" + text(policy, "selection_criteria") + "\n"
                    + text(policy, "support_content"), conditions(connection, policy.getLong("id")),
                    new RuleDraft.YouthAge("Y".equals(raw.path("sprtTrgtAgeLmtYn").asString("")),
                            raw.path("sprtTrgtMinAge").asInt(0), raw.path("sprtTrgtMaxAge").asInt(0))));

            String fileName = RuleFile.fileName(source, sourcePolicyId);
            Files.writeString(OUTPUT.resolve(fileName), JSON.writeValueAsString(draft.json()) + "\n");
            Files.writeString(OUTPUT.resolve(fileName.replace(".json", ".txt")), String.join("\n",
                    policy.getString("name"), "", "[확인할 것]", "- " + String.join("\n- ", draft.notes()), "",
                    "[지원 대상]", text(policy, "target_text"), "", "[선정 기준]", text(policy, "selection_criteria"), "",
                    "[지원 내용]", text(policy, "support_content"), ""));
            System.out.println(OUTPUT.resolve(fileName));
        }
    }

    private static Map<String, String> conditions(Connection connection, long policyId) throws SQLException {
        Map<String, String> conditions = new HashMap<>();
        try (PreparedStatement select = connection.prepareStatement(
                "SELECT ja_code, condition_value FROM policy_conditions_gov24 WHERE policy_id = ?")) {
            select.setLong(1, policyId);
            ResultSet rows = select.executeQuery();
            while (rows.next()) {
                conditions.put(rows.getString(1), rows.getString(2));
            }
        }
        return conditions;
    }

    private static JsonNode latestRaw(Connection connection, CollectionSource source, String sourcePolicyId) throws SQLException {
        try (PreparedStatement select = connection.prepareStatement(
                "SELECT payload FROM policy_raw WHERE source = ? AND source_id = ? ORDER BY collected_at DESC, id DESC LIMIT 1")) {
            select.setString(1, source.name());
            select.setString(2, sourcePolicyId);
            ResultSet rows = select.executeQuery();
            return rows.next() ? JSON.readTree(rows.getString(1)) : JSON.createObjectNode();
        }
    }

    private static String text(ResultSet row, String column) throws SQLException {
        String text = row.getString(column);
        return text == null ? "(없음)" : text;
    }

    private static String env(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("환경 변수 " + name + "이 필요해요");
        }
        return value;
    }
}
