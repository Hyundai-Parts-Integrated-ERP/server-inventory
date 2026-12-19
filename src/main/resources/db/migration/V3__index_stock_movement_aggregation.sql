CREATE INDEX idx_movement_inbound_outbound_time ON stock_movements (occurred_at)
WHERE type IN ('INBOUND', 'OUTBOUND');
