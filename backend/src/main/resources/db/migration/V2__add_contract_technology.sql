ALTER TABLE ppa_contract
    ADD COLUMN technology VARCHAR(10) NOT NULL DEFAULT 'SOLAR'
        CHECK (technology IN ('SOLAR', 'WIND'));

ALTER TABLE ppa_contract ALTER COLUMN technology DROP DEFAULT;
