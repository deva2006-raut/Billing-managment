package com.smartbiz.core;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class SmartBizApplicationTests {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void contextLoadsAndFlywayFoundationMigrationApplies() {
        String phase = jdbcTemplate.queryForObject(
                "SELECT phase FROM platform_foundation_info WHERE id = 1",
                String.class
        );
        assertThat(phase).isEqualTo("PHASE_1_FOUNDATION");
    }
}
