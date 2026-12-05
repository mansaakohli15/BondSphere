CREATE TABLE IF NOT EXISTS valuation_audit (
    audit_id VARCHAR(64) PRIMARY KEY,
    recorded_at TIMESTAMP WITH TIME ZONE NOT NULL,
    operation VARCHAR(32) NOT NULL,
    bond_id VARCHAR(64) NOT NULL,
    input_hash VARCHAR(64) NOT NULL,
    output_hash VARCHAR(64) NOT NULL,
    clean_per_100 DECIMAL(24, 8) NOT NULL,
    dirty_per_100 DECIMAL(24, 8) NOT NULL,
    accrued_per_100 DECIMAL(24, 8) NOT NULL,
    yield_or_spread DECIMAL(24, 10) NOT NULL,
    modified_duration DECIMAL(24, 10),
    dv01_per_100 DECIMAL(24, 10),
    invariant_passed BOOLEAN NOT NULL,
    summary VARCHAR(512) NOT NULL,
    replay_spec VARCHAR(1024)
);

CREATE INDEX IF NOT EXISTS idx_valuation_audit_recorded
    ON valuation_audit (recorded_at DESC);
