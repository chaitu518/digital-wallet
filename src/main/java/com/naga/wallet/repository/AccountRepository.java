package com.naga.wallet.repository;


import com.naga.wallet.model.AccountOwner;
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
    public AccountOwner findOwner(long accountId) {
        return jdbcTemplate.queryForObject(
                "SELECT user_id, kind FROM accounts WHERE id = ?",
                (rs, rowNum) -> new AccountOwner((Long) rs.getObject("user_id"), rs.getString("kind")),
                accountId);
    }
    public long findSystemAccountId(String kind) {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM accounts WHERE kind = ? AND user_id IS NULL",
                Long.class, kind);
    }
    public long insertWallet(long userId, String label) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO accounts (user_id, kind, label) VALUES (?, 'USER_WALLET', ?) RETURNING id",
                Long.class, userId, label);
    }

}
