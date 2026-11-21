CREATE TABLE alert_notification (
    id              UUID PRIMARY KEY,
    alert_id        UUID NOT NULL REFERENCES price_alert(id) ON DELETE CASCADE,
    owner           VARCHAR(80)    NOT NULL,
    hour            TIMESTAMPTZ    NOT NULL,
    price_eur_mwh   NUMERIC(10, 2) NOT NULL,
    direction       VARCHAR(5)     NOT NULL CHECK (direction IN ('ABOVE', 'BELOW')),
    notified_at     TIMESTAMPTZ    NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_alert_notif_alert_hour ON alert_notification(alert_id, hour);
CREATE INDEX idx_alert_notif_owner_hour ON alert_notification(owner, hour DESC);
