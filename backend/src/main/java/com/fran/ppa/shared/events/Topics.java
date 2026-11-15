package com.fran.ppa.shared.events;

/** Nombres de los topics de Kafka. Ver .claude/rules/kafka-conventions.md. */
public final class Topics {

    public static final String PRICES_INGESTED = "market.prices.ingested";
    public static final String CONTRACTS_EVENTS = "contracts.events";
    public static final String SETTLEMENT_CALCULATED = "settlement.calculated";
    public static final String DEAD_LETTER = "events.dlt";

    private Topics() {
    }
}
