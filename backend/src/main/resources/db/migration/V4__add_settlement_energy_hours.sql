ALTER TABLE settlement
    ADD COLUMN energy_mwh     NUMERIC(14, 2) NOT NULL DEFAULT 0,
    ADD COLUMN hours_settled  INT            NOT NULL DEFAULT 0,
    ADD COLUMN expected_hours INT            NOT NULL DEFAULT 0;
