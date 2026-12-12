package com.naga.wallet.repository;

import java.util.List;

import com.naga.wallet.model.RiskRule;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class RiskRepository {

    private final JdbcTemplate jdbcTemplate;

    public RiskRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<RiskRule> findEnabledRules() {
        return jdbcTemplate.query(
                "SELECT code, action, amount_threshold, count_threshold, window_minutes " +
                        "FROM risk_rules WHERE enabled",
                (rs, rowNum) -> new RiskRule(
                        rs.getString("code"),
                        rs.getString("action"),
                        (Long) rs.getObject("amount_threshold"),
                        (Integer) rs.getObject("count_threshold"),
                        (Integer) rs.getObject("window_minutes")));
    }

    // Total paise this account sent in the last N minutes
    public long amountSentSince(long accountId, int minutes) {
        return jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(amount), 0) FROM ledger_entries " +
                        "WHERE account_id = ? AND direction = 'DEBIT' " +
                        "  AND created_at > now() - make_interval(mins => ?)",
                Long.class, accountId, minutes);
    }

    // Number of transfers this account sent in the last N minutes
    public long countSentSince(long accountId, int minutes) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ledger_entries " +
                        "WHERE account_id = ? AND direction = 'DEBIT' " +
                        "  AND created_at > now() - make_interval(mins => ?)",
                Long.class, accountId, minutes);
    }

    public void insertFlag(long transferId, String ruleCode, String action) {
        jdbcTemplate.update(
                "INSERT INTO risk_flags (transfer_id, rule_code, action) VALUES (?, ?, ?)",
                transferId, ruleCode, action);
    }
}