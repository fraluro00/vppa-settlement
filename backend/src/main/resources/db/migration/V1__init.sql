CREATE TABLE ppa_contract (
    id                  UUID PRIMARY KEY,
    counterparty        VARCHAR(120)   NOT NULL,
    type                VARCHAR(30)    NOT NULL,
    fixed_price_eur_mwh NUMERIC(10, 2) NOT NULL CHECK (fixed_price_eur_mwh > 0),
    capacity_mw         NUMERIC(10, 2) NOT NULL,
    start_date          DATE           NOT NULL,
    end_date            DATE,
    created_at          TIMESTAMPTZ    NOT NULL DEFAULT now()
);

CREATE TABLE hourly_price (
    hour            TIMESTAMPTZ PRIMARY KEY,
    price_eur_mwh   NUMERIC(10, 2) NOT NULL,
    source          VARCHAR(30)    NOT NULL DEFAULT 'REE'
);

CREATE TABLE settlement (
    id           UUID PRIMARY KEY,
    contract_id  UUID           NOT NULL REFERENCES ppa_contract (id),
    period       VARCHAR(7)     NOT NULL,           -- YYYY-MM
    amount_eur   NUMERIC(14, 2) NOT NULL,
    calculated_at TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT uk_settlement_contract_period UNIQUE (contract_id, period)  -- idempotencia
);

CREATE TABLE price_alert (
    id              UUID PRIMARY KEY,
    owner           VARCHAR(80)    NOT NULL,
    threshold_eur_mwh NUMERIC(10, 2) NOT NULL,
    direction       VARCHAR(5)     NOT NULL CHECK (direction IN ('ABOVE', 'BELOW')),
    active          BOOLEAN        NOT NULL DEFAULT TRUE
);
