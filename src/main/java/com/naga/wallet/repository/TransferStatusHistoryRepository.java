package com.naga.wallet.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class TransferStatusHistoryRepository {

    private final JdbcTemplate jdbcTemplate;

    public TransferStatusHistoryRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // Append-only: there is no update or delete method, same as LedgerEntryRepository
    public void record(long transferId, String oldStatus, String newStatus, String changedBy) {
        jdbcTemplate.update(
                "INSERT INTO transfer_status_history (transfer_id, old_status, new_status, changed_by) " +
                        "VALUES (?, ?, ?, ?)",
                transferId, oldStatus, newStatus, changedBy);
    }
}