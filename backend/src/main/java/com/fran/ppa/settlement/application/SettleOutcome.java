package com.fran.ppa.settlement.application;

import com.fran.ppa.settlement.domain.Settlement;
import java.util.UUID;

public sealed interface SettleOutcome permits SettleOutcome.Settled, SettleOutcome.Skipped {

    record Settled(Settlement settlement) implements SettleOutcome {}

    record Skipped(UUID contractId, String reason) implements SettleOutcome {}
}
