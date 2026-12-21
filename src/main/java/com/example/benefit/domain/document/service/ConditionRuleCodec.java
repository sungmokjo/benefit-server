package com.example.benefit.domain.document.service;

import com.example.benefit.domain.document.entity.PolicyDocument;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
public class ConditionRuleCodec {

    private final JsonMapper jsonMapper;

    public String encodeValue(Object value) {
        return value == null ? null : jsonMapper.writeValueAsString(value);
    }

    public Optional<ConditionRule> ruleOf(PolicyDocument document) {
        if (document.getConditionField() == null || document.getConditionOperator() == null) {
            return Optional.empty();
        }
        Object value = document.getConditionValue() == null ? null
                : jsonMapper.readValue(document.getConditionValue(), Object.class);
        return Optional.of(new ConditionRule(document.getConditionField(), document.getConditionOperator(), value));
    }
}
