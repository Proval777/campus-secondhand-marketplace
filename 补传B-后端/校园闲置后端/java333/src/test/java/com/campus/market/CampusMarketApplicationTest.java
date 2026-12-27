package com.campus.market;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
class CampusMarketApplicationTest {
    @Autowired JdbcTemplate jdbc;

    @Test
    void flywayCreatesSchemaAndSeedCategories() {
        Integer tables = jdbc.queryForObject(
                "select count(*) from information_schema.tables where table_schema='public'", Integer.class);
        Integer categories = jdbc.queryForObject("select count(*) from categories", Integer.class);
        assertThat(tables).isGreaterThanOrEqualTo(8);
        assertThat(categories).isEqualTo(6);
    }
}
