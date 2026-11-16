package com.fran.ppa.settlement.infrastructure.persistence;

import com.fran.ppa.settlement.application.SettlementContractPort;
import com.fran.ppa.settlement.domain.ContractForSettlement;
import com.fran.ppa.settlement.domain.EnergySource;
import com.fran.ppa.settlement.domain.SettlementType;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class SettlementContractJdbcAdapter implements SettlementContractPort {

    private static final Logger log = LoggerFactory.getLogger(SettlementContractJdbcAdapter.class);

    private final JdbcTemplate jdbc;

    public SettlementContractJdbcAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<ContractForSettlement> findAll() {
        var result = new ArrayList<ContractForSettlement>();
        jdbc.query(
                "SELECT id, type, technology, fixed_price_eur_mwh, capacity_mw, start_date, end_date FROM ppa_contract",
                rs -> {
                    var id = rs.getObject("id", UUID.class);
                    try {
                        var type = SettlementType.valueOf(rs.getString("type"));
                        var source = EnergySource.valueOf(rs.getString("technology"));
                        var endDate = rs.getDate("end_date");
                        result.add(new ContractForSettlement(
                                id, source, type,
                                rs.getBigDecimal("fixed_price_eur_mwh"),
                                rs.getBigDecimal("capacity_mw"),
                                rs.getDate("start_date").toLocalDate(),
                                endDate != null ? endDate.toLocalDate() : null));
                    } catch (IllegalArgumentException e) {
                        log.warn("Contrato {} tiene type/technology desconocido; se descarta", id);
                    }
                });
        return result;
    }
}
