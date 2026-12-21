package com.example.benefit.support;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.flywaydb.core.api.ResourceProvider;
import org.flywaydb.core.api.resource.LoadableResource;
import org.springframework.boot.flyway.autoconfigure.FlywayConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/**
 * test 프로필은 운영과 같은 마이그레이션 파일을 H2(MySQL 모드)에서 실행한다.
 * H2가 읽지 못하는 MySQL 전용 문법(한 ALTER TABLE 문에 ADD/DROP/MODIFY COLUMN을 쉼표로 여러 개)을
 * 테스트에서만 ALTER TABLE 문 여러 개로 풀어서 넘긴다. 마이그레이션 파일 자체는 바꾸지 않는다(운영 DB 체크섬 유지).
 */
@Configuration(proxyBeanMethods = false)
@Profile("test")
class H2FlywayCompatConfig {

    private static final String LOCATION = "db/migration";

    private static final Pattern MULTI_CLAUSE_ALTER = Pattern.compile(
            "(?is)ALTER\\s+TABLE\\s+(\\w+)\\s+((?:ADD|DROP|MODIFY)\\s+COLUMN\\b[^;]*?,\\s*(?:ADD|DROP|MODIFY)\\s+COLUMN\\b[^;]*);");
    private static final Pattern CLAUSE_SEPARATOR = Pattern.compile("(?i),\\s*(?=(?:ADD|DROP|MODIFY)\\s+COLUMN\\b)");

    @Bean
    FlywayConfigurationCustomizer h2CompatibleMigrations() {
        return configuration -> configuration.resourceProvider(new H2CompatResourceProvider(loadMigrations()));
    }

    /** 한 ALTER TABLE 문에 컬럼 변경이 여러 개 있으면 컬럼마다 ALTER TABLE 문으로 나눈다. 다른 문장은 그대로 둔다. */
    static String toH2(String sql) {
        Matcher matcher = MULTI_CLAUSE_ALTER.matcher(sql);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String table = matcher.group(1);
            String clauses = CLAUSE_SEPARATOR.matcher(matcher.group(2)).replaceAll(";\nALTER TABLE " + table + " ");
            matcher.appendReplacement(out, Matcher.quoteReplacement("ALTER TABLE " + table + " " + clauses + ";"));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    private static List<LoadableResource> loadMigrations() {
        try {
            List<LoadableResource> migrations = new ArrayList<>();
            for (Resource resource : new PathMatchingResourcePatternResolver().getResources("classpath*:" + LOCATION + "/*.sql")) {
                migrations.add(new H2CompatResource(resource.getFilename(), toH2(resource.getContentAsString(StandardCharsets.UTF_8))));
            }
            return migrations;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private record H2CompatResourceProvider(List<LoadableResource> migrations) implements ResourceProvider {

        @Override
        public LoadableResource getResource(String name) {
            return migrations.stream()
                    .filter(migration -> migration.getRelativePath().equals(name) || migration.getAbsolutePath().equals(name))
                    .findFirst()
                    .orElse(null);
        }

        @Override
        public Collection<LoadableResource> getResources(String prefix, String[] suffixes) {
            return migrations.stream()
                    .filter(migration -> migration.getFilename().startsWith(prefix))
                    .filter(migration -> Arrays.stream(suffixes).anyMatch(migration.getFilename()::endsWith))
                    .toList();
        }
    }

    private static final class H2CompatResource extends LoadableResource {

        private final String filename;
        private final String sql;

        private H2CompatResource(String filename, String sql) {
            this.filename = filename;
            this.sql = sql;
        }

        @Override
        public Reader read() {
            return new StringReader(sql);
        }

        @Override
        public String getAbsolutePath() {
            return LOCATION + "/" + filename;
        }

        @Override
        public String getAbsolutePathOnDisk() {
            return getAbsolutePath();
        }

        @Override
        public String getFilename() {
            return filename;
        }

        @Override
        public String getRelativePath() {
            return filename;
        }
    }
}
