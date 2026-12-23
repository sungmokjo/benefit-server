package com.example.benefit.common.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class JsonSchemasTest {

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Test
    void 모든_필드를_필수로_하고_다른_필드를_막는다() {
        JsonNode schema = jsonMapper.valueToTree(JsonSchemas.of(Outer.class));

        assertThat((Object) schema).isEqualTo(jsonMapper.readTree("""
                {"type":"object","properties":{
                  "id":{"type":["integer","null"],"description":"번호"},
                  "score":{"type":"number"},
                  "items":{"type":"array","items":{"type":"object","properties":{
                    "line":{"type":"integer"},"text":{"type":"string"}},
                    "required":["line","text"],"additionalProperties":false}}},
                 "required":["id","score","items"],"additionalProperties":false}
                """));
    }

    @Test
    void 다루지_않는_타입이면_알린다() {
        assertThatThrownBy(() -> JsonSchemas.of(LocalDate.class)).isInstanceOf(IllegalArgumentException.class);
    }

    record Outer(@JsonPropertyDescription("번호") Long id, double score, List<Inner> items) {
    }

    record Inner(int line, String text) {
    }
}
