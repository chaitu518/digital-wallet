package com.naga.wallet.repository;

import java.time.OffsetDateTime;
import java.util.List;

import com.naga.wallet.model.StatementRow;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class StatementQueryRepository {

    private final JdbcTemplate jdbcTemplate;

    public StatementQueryRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // Completed transfers touching THIS user's wallets only, with the other party's name
    public List<StatementRow> findCompletedTransfers(long userId, OffsetDateTime from, OffsetDateTime toExclusive) {
        return jdbcTemplate.query(
                "WITH w AS (SELECT id FROM accounts WHERE user_id = ? AND kind = 'USER_WALLET') " +
                        "SELECT t.id, t.amount, t.created_at, " +
                        "       (t.from_account_id IN (SELECT id FROM w)) AS sent, " +
                        "       cu.name AS counterparty " +
                        "FROM transfers t " +
                        "LEFT JOIN accounts ca ON ca.id = CASE WHEN t.from_account_id IN (SELECT id FROM w) " +
                        "                                      THEN t.to_account_id ELSE t.from_account_id END " +
                        "LEFT JOIN users cu ON cu.id = ca.user_id " +
                        "WHERE t.status = 'COMPLETED' " +
                        "  AND (t.from_account_id IN (SELECT id FROM w) OR t.to_account_id IN (SELECT id FROM w)) " +
                        "  AND t.created_at >= ? AND t.created_at < ? " +
                        "ORDER BY t.created_at, t.id",
                (rs, n) -> new StatementRow(
                        rs.getLong("id"),
                        rs.getLong("amount"),
                        rs.getBoolean("sent"),
                        rs.getString("counterparty"),        // NULL for top-ups and withdrawals
                        rs.getObject("created_at", OffsetDateTime.class)),
                userId, from, toExclusive);
    }
}