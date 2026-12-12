package com.naga.wallet.repository;

import java.util.List;

import com.naga.wallet.model.RiskRule;
import com.naga.wallet.model.TransferSummary;
import com.naga.wallet.model.UnexplainedFlag;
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
    public List<UnexplainedFlag> findUnexplainedFlags(int limit) {
        return jdbcTemplate.query(
                "SELECT f.id, f.rule_code, f.action, t.id AS transfer_id, t.from_account_id " +
                        "FROM risk_flags f JOIN transfers t ON t.id = f.transfer_id " +
                        "WHERE f.llm_label IS NULL ORDER BY f.id LIMIT ?",
                (rs, n) -> new UnexplainedFlag(
                        rs.getLong("id"), rs.getString("rule_code"), rs.getString("action"),
                        rs.getLong("transfer_id"), rs.getLong("from_account_id")),
                limit);
    }

    public List<TransferSummary> recentTransfers(long accountId, int limit) {
        return jdbcTemplate.query(
                "SELECT id, type, status, amount, from_account_id, to_account_id, note, created_at " +
                        "FROM transfers WHERE from_account_id = ? OR to_account_id = ? " +
                        "ORDER BY created_at DESC, id DESC LIMIT ?",
                (rs, n) -> new TransferSummary(
                        rs.getLong("id"), rs.getString("type"), rs.getString("status"), rs.getLong("amount"),
                        (Long) rs.getObject("from_account_id"), (Long) rs.getObject("to_account_id"),
                        rs.getString("note"), rs.getObject("created_at", java.time.OffsetDateTime.class)),
                accountId, accountId, limit);
    }

    public void saveExplanation(long flagId, String label, String explanation) {
        jdbcTemplate.update(
                "UPDATE risk_flags SET llm_label = ?, llm_explanation = ? WHERE id = ?",
                label, explanation, flagId);
    }
}