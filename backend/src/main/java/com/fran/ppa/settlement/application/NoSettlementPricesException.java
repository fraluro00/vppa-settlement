package com.fran.ppa.settlement.application;

import com.fran.ppa.shared.error.ConflictException;
import java.time.YearMonth;

public class NoSettlementPricesException extends ConflictException {

    public NoSettlementPricesException(YearMonth period) {
        super("No hay precios cargados para el período " + period + "; liquide después de ingestar precios");
    }
}
