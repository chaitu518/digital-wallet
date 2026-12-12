package com.naga.wallet.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class UserRepository {

    private final JdbcTemplate jdbcTemplate;

    public UserRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public long insert(String name, String phone, String email) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO users (name, phone, email) VALUES (?, ?, ?) RETURNING id",
                Long.class, name, phone, email);
    }
}