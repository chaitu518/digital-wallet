package com.naga.wallet.repository;


import com.naga.wallet.model.StatementEntry;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class LedgerEntryRepository {
    JdbcTemplate jdbcTemplate;
    public LedgerEntryRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }
    public void addLedgerEntry(long transferId,long accountId,String direction,long amount){
        jdbcTemplate.update("INSERT INTO ledger_entries(transfer_id,account_id,direction,amount) VALUES(?,?,?,?) ",transferId,accountId,direction,amount);
    }
    public List<StatementEntry> findStatement(long accountId, int limit, int offset) {
        return jdbcTemplate.query(
                "SELECT e.id, e.transfer_id, t.type, e.direction, e.amount, e.created_at " +
                        "FROM ledger_entries e JOIN transfers t ON t.id = e.transfer_id " +
                        "WHERE e.account_id = ? " +
                        "ORDER BY e.created_at DESC, e.id DESC " +
                        "LIMIT ? OFFSET ?",
                (rs, rowNum) -> new StatementEntry(
                        rs.getLong("id"),
                        rs.getLong("transfer_id"),
                        rs.getString("type"),
                        rs.getString("direction"),
                        rs.getLong("amount"),
                        rs.getObject("created_at", java.time.OffsetDateTime.class)),
                accountId, limit, offset);
    }
}
