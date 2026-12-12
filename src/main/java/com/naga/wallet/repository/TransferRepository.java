package com.naga.wallet.repository;


import com.naga.wallet.model.HeldTransfer;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class TransferRepository {
    private JdbcTemplate jdbcTemplate;
    public TransferRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }
    public long addTransfer(String type, String status, long amount, long fromAccountId, long toAccountId) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO transfers (type, status, amount, from_account_id, to_account_id) " +
                        "VALUES (?, ?, ?, ?, ?) RETURNING id",
                Long.class, type, status, amount, fromAccountId, toAccountId);
    }

    public HeldTransfer findForUpdate(long transferId) {
        return jdbcTemplate.queryForObject(
                "SELECT id, status, amount, from_account_id, to_account_id " +
                        "FROM transfers WHERE id = ? FOR UPDATE",
                (rs, rowNum) -> new HeldTransfer(
                        rs.getLong("id"),
                        rs.getString("status"),
                        rs.getLong("amount"),
                        rs.getLong("from_account_id"),
                        rs.getLong("to_account_id")),
                transferId);
    }

    public void updateStatus(long transferId, String newStatus) {
        jdbcTemplate.update("UPDATE transfers SET status = ? WHERE id = ?", newStatus, transferId);
    }

}
