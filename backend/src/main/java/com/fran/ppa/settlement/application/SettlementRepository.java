package com.fran.ppa.settlement.application;

import com.fran.ppa.settlement.domain.Settlement;
import com.fran.ppa.shared.PageQuery;
import com.fran.ppa.shared.PageResult;
import java.util.UUID;

public interface SettlementRepository {

    Settlement save(Settlement settlement);

    PageResult<Settlement> findByContractId(UUID contractId, PageQuery query);
}
