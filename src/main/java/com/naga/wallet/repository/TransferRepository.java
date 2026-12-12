package com.naga.wallet.repository;


import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class TransferRepository {
    private JdbcTemplate jdbcTemplate;
    public TransferRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }
    public long addTransfer(String type, String status, long amount) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO transfers (type, status, amount) VALUES (?, ?, ?) RETURNING id",
                Long.class,
                type, status, amount);
    }

}
