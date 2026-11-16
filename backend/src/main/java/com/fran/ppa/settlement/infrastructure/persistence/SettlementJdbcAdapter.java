package com.fran.ppa.settlement.infrastructure.persistence;

import com.fran.ppa.settlement.application.SettlementRepository;
import com.fran.ppa.settlement.domain.Settlement;
import com.fran.ppa.shared.PageQuery;
import com.fran.ppa.shared.PageResult;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

@Component
public class SettlementJdbcAdapter implements SettlementRepository {

    private final JdbcTemplate jdbc;

    public SettlementJdbcAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Settlement save(Settlement s) {
        var rows = jdbc.query("""
                INSERT INTO settlement (id, contract_id, period, amount_eur, energy_mwh,
                    hours_settled, expected_hours, calculated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (contract_id, period) DO UPDATE
                  SET amount_eur    = EXCLUDED.amount_eur,
                      energy_mwh    = EXCLUDED.energy_mwh,
                      hours_settled = EXCLUDED.hours_settled,
                      expected_hours= EXCLUDED.expected_hours,
                      calculated_at = EXCLUDED.calculated_at
                RETURNING id, contract_id, period, amount_eur, energy_mwh,
                          hours_settled, expected_hours, calculated_at
                """,
                ROW_MAPPER,
                s.id(), s.contractId(), s.period().toString(),
                s.amountEur(), s.totalEnergyMwh(),
                s.hoursSettled(), s.expectedHours(), s.calculatedAt());
        return rows.get(0);
    }

    @Override
    public PageResult<Settlement> findByContractId(UUID contractId, PageQuery query) {
        var content = jdbc.query(
                "SELECT id, contract_id, period, amount_eur, energy_mwh, hours_settled, expected_hours, calculated_at " +
                "FROM settlement WHERE contract_id = ? ORDER BY period DESC LIMIT ? OFFSET ?",
                ROW_MAPPER, contractId, query.size(), (long) query.page() * query.size());
        long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM settlement WHERE contract_id = ?", Long.class, contractId);
        int totalPages = (int) Math.ceil((double) total / query.size());
        return new PageResult<>(content, query.page(), query.size(), total, totalPages);
    }

    private static final RowMapper<Settlement> ROW_MAPPER = (rs, row) -> mapRow(rs);

    private static Settlement mapRow(ResultSet rs) throws SQLException {
        return new Settlement(
                rs.getObject("id", UUID.class),
                rs.getObject("contract_id", UUID.class),
                YearMonth.parse(rs.getString("period")),
                rs.getBigDecimal("amount_eur"),
                rs.getBigDecimal("energy_mwh"),
                rs.getInt("hours_settled"),
                rs.getInt("expected_hours"),
                rs.getObject("calculated_at", OffsetDateTime.class));
    }
}
