package com.example.benefit.common.config;

import com.fasterxml.jackson.databind.DeserializationFeature;
import io.swagger.v3.core.util.Yaml;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import org.springframework.core.io.ClassPathResource;

/**
 * API 문서에 붙일 설명(swagger/descriptions.yaml). 적는 방법은 그 파일 맨 위에 있다.
 *
 * @param apis       'GET /api/v1/...' → API별 설명
 * @param parameters 파라미터 이름 → 설명
 * @param fields     '필드' 또는 'DTO.필드' → 설명
 * @param enums      enum 이름 → 값 → 뜻
 */
record SwaggerDescriptions(Map<String, Api> apis, Map<String, String> parameters, Map<String, String> fields,
                           Map<String, Map<String, String>> enums) {

    private static final String FILE = "swagger/descriptions.yaml";

    enum Login { optional }

    record Api(String summary, Login login, Integer success, List<String> errors, List<String> produces,
               Map<String, String> parameters) {

        static final Api EMPTY = new Api(null, null, null, null, null, null);

        Api {
            errors = errors == null ? List.of() : errors;
            produces = produces == null ? List.of() : produces;
            parameters = parameters == null ? Map.of() : parameters;
        }
    }

    static SwaggerDescriptions load() {
        try (InputStream in = new ClassPathResource(FILE).getInputStream()) {
            return Yaml.mapper().readerFor(SwaggerDescriptions.class)
                    .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .readValue(in);
        } catch (IOException e) {
            throw new UncheckedIOException(FILE + "을 읽지 못했어요", e);
        }
    }

    Api api(String methodAndPath) {
        return apis.getOrDefault(methodAndPath, Api.EMPTY);
    }

    String parameter(Api api, String name) {
        return api.parameters().getOrDefault(name, parameters.get(name));
    }

    String field(String schema, String name) {
        return fields.getOrDefault(schema + "." + name, fields.get(name));
    }

    String enumValue(String type, String value) {
        return enums.getOrDefault(type, Map.of()).get(value);
    }
}
