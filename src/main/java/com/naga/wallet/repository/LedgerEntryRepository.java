package com.naga.wallet.repository;


import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class LedgerEntryRepository {
    JdbcTemplate jdbcTemplate;
    public LedgerEntryRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }
    public void addLedgerEntry(long transferId,long accountId,String direction,long amount){
        jdbcTemplate.update("INSERT INTO ledger_entries(transfer_id,account_id,direction,amount) VALUES(?,?,?,?) ",transferId,accountId,direction,amount);
    }
}
