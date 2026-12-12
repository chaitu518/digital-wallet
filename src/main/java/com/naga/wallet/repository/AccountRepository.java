package com.naga.wallet.repository;


import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AccountRepository {
    private JdbcTemplate jdbcTemplate;
    public AccountRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }
    public long findBalance(long accountId) {
        // handle exceptions
        long balance = jdbcTemplate.queryForObject("select balance from accounts where id = ?", Long.class, accountId);
        return balance;
    }
    public void updateBalance(long accountId, long balance) {
        jdbcTemplate.update("update accounts set balance = ? where id = ?", balance, accountId);
    }
    public long findBalanceForUpdate(long accountId) {
        long balance = jdbcTemplate.queryForObject("select balance from accounts where id = ? for update", Long.class, accountId);
        return balance;
    }

}
