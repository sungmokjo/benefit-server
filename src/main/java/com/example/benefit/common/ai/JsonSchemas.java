package com.example.benefit.common.ai;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 출력 레코드에서 JSON Schema를 만든다. 형식을 보장하는 출력(strict)의 규칙대로 모든 필드를 필수로 하고 다른 필드를 막는다.
 * 감싼 숫자·참거짓 타입(Long 등)은 값이 없을 수 있으므로 null을 허용한다.
 */
final class JsonSchemas {

    private JsonSchemas() {
    }

    static Map<String, Object> of(Type type) {
        if (type instanceof ParameterizedType list && list.getRawType() == List.class) {
            return schema("array", "items", of(list.getActualTypeArguments()[0]));
        }
        if (type == String.class) {
            return schema("string");
        }
        if (type == int.class || type == long.class) {
            return schema("integer");
        }
        if (type == Integer.class || type == Long.class) {
            return schema(List.of("integer", "null"));
        }
        if (type == double.class) {
            return schema("number");
        }
        if (type == Double.class) {
            return schema(List.of("number", "null"));
        }
        if (type == boolean.class) {
            return schema("boolean");
        }
        if (type == Boolean.class) {
            return schema(List.of("boolean", "null"));
        }
        if (type instanceof Class<?> record && record.isRecord()) {
            return object(record);
        }
        throw new IllegalArgumentException("Unsupported AI output type: " + type);
    }

    private static Map<String, Object> object(Class<?> record) {
        Map<String, Object> properties = new LinkedHashMap<>();
        for (RecordComponent component : record.getRecordComponents()) {
            Map<String, Object> property = of(component.getGenericType());
            JsonPropertyDescription description = component.getAccessor().getAnnotation(JsonPropertyDescription.class);
            if (description != null) {
                property.put("description", description.value());
            }
            properties.put(component.getName(), property);
        }
        Map<String, Object> schema = schema("object", "properties", properties);
        schema.put("required", new ArrayList<>(properties.keySet()));
        schema.put("additionalProperties", false);
        return schema;
    }

    private static Map<String, Object> schema(Object type) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", type);
        return schema;
    }

    private static Map<String, Object> schema(Object type, String key, Object value) {
        Map<String, Object> schema = schema(type);
        schema.put(key, value);
        return schema;
    }
}
