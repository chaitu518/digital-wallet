package com.naga.wallet.repository;

import com.naga.wallet.model.IdempotencyRecord;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public class IdempotencyKeyRepository {
    private JdbcTemplate jdbcTemplate;
    public IdempotencyKeyRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public IdempotencyRecord find(long userId, UUID key) {
        return jdbcTemplate.queryForObject(
                "SELECT request_hash, status, response_code, response_body " +
                        "FROM idempotency_keys WHERE user_id = ? AND idempotency_key = ?",
                (rs, rowNum) -> new IdempotencyRecord(
                        rs.getString("request_hash"),
                        rs.getString("status"),
                        (Integer) rs.getObject("response_code"),
                        rs.getString("response_body")),
                userId, key);
    }

    public void insert(long userId, UUID key, String requestHash) {
        jdbcTemplate.update(
                "INSERT INTO idempotency_keys (user_id, idempotency_key, request_hash, status) " +
                        "VALUES (?, ?, ?, 'IN_PROGRESS')",
                userId, key, requestHash);
    }

    public void markCompleted(long userId, UUID key, int responseCode, String responseBody) {
        int updated = jdbcTemplate.update(
                "UPDATE idempotency_keys " +
                        "SET status = 'COMPLETED', response_code = ?, response_body = ? " +
                        "WHERE user_id = ? AND idempotency_key = ?",
                responseCode, responseBody, userId, key);
        if (updated != 1) {
            throw new IllegalStateException("Idempotency key not found: " + key);
        }
    }
}
