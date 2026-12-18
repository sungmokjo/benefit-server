package com.example.benefit.support;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;

import com.example.benefit.domain.profile.service.MemberProfileReader;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public abstract class ApiTestSupport {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected JdbcClient jdbcClient;

    @MockitoBean
    protected MemberProfileReader memberProfileReader;

    protected static RequestPostProcessor member(long memberId) {
        return authentication(new UsernamePasswordAuthenticationToken(String.valueOf(memberId), null,
                List.of(new SimpleGrantedAuthority("ROLE_MEMBER"))));
    }

    protected static RequestPostProcessor editor() {
        return authentication(new UsernamePasswordAuthenticationToken("operator-1", null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN_EDITOR"))));
    }

    protected long insertPolicy(String name) {
        return insertPolicy(name, null, null, null);
    }

    protected long insertPolicy(String name, String organization, LocalDateTime applyStart, LocalDateTime applyEnd) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql("""
                        INSERT INTO policies (name, organization, apply_start_at, apply_end_at, source_url)
                        VALUES (:name, :organization, :applyStart, :applyEnd, :sourceUrl)
                        """)
                .param("name", name)
                .param("organization", organization)
                .param("applyStart", applyStart)
                .param("applyEnd", applyEnd)
                .param("sourceUrl", "https://www.gov.kr/portal/rcvfvrSvc/dtlEx/0001")
                .update(keyHolder, "id");
        return keyHolder.getKey().longValue();
    }
}
