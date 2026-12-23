package com.example.benefit.domain.document.parser;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.support.ApiTestSupport;
import java.util.List;
import org.junit.jupiter.api.Test;

class DocumentNamesTest extends ApiTestSupport {

    @Test
    void 원문에서_찾는_서류와_서류_마스터의_이름이_같다() {
        List<String> masters = jdbcClient.sql("SELECT name FROM document_masters").query(String.class).list();

        assertThat(DocumentNames.all()).as("이름이 다르면 그 서류는 목록에 들어가지 못한다").containsExactlyInAnyOrderElementsOf(masters);
    }
}
