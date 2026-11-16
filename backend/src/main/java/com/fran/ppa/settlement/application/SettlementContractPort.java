package com.fran.ppa.settlement.application;

import com.fran.ppa.settlement.domain.ContractForSettlement;
import java.util.List;

public interface SettlementContractPort {

    List<ContractForSettlement> findAll();
}
