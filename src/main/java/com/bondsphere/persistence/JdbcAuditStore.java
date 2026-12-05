package com.bondsphere.persistence;

import com.bondsphere.audit.AuditRecord;
import com.bondsphere.audit.AuditStore;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** H2-backed JDBC implementation of {@link AuditStore}. */
@Repository
public class JdbcAuditStore implements AuditStore {

    private static final RowMapper<AuditRecord> ROW_MAPPER = (rs, rowNum) -> new AuditRecord(
            rs.getString("audit_id"),
            rs.getTimestamp("recorded_at").toInstant(),
            rs.getString("operation"),
            rs.getString("bond_id"),
            rs.getString("input_hash"),
            rs.getString("output_hash"),
            rs.getBigDecimal("clean_per_100"),
            rs.getBigDecimal("dirty_per_100"),
            rs.getBigDecimal("accrued_per_100"),
            rs.getBigDecimal("yield_or_spread"),
            rs.getBigDecimal("modified_duration"),
            rs.getBigDecimal("dv01_per_100"),
            rs.getBoolean("invariant_passed"),
            rs.getString("summary"),
            rs.getString("replay_spec"));

    private final JdbcTemplate jdbc;

    public JdbcAuditStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void save(AuditRecord record) {
        jdbc.update("""
                MERGE INTO valuation_audit (
                    audit_id, recorded_at, operation, bond_id, input_hash, output_hash,
                    clean_per_100, dirty_per_100, accrued_per_100, yield_or_spread,
                    modified_duration, dv01_per_100, invariant_passed, summary, replay_spec
                ) KEY (audit_id) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                record.auditId(),
                Timestamp.from(record.recordedAt()),
                record.operation(),
                record.bondId(),
                record.inputHash(),
                record.outputHash(),
                record.cleanPer100(),
                record.dirtyPer100(),
                record.accruedPer100(),
                record.yieldOrSpread(),
                record.modifiedDuration(),
                record.dv01Per100(),
                record.invariantPassed(),
                record.summary(),
                record.replaySpec());
    }

    @Override
    public Optional<AuditRecord> findById(String auditId) {
        List<AuditRecord> rows = jdbc.query(
                "SELECT * FROM valuation_audit WHERE audit_id = ?", ROW_MAPPER, auditId);
        return rows.stream().findFirst();
    }

    @Override
    public List<AuditRecord> recent(int limit) {
        if (limit <= 0) {
            return List.of();
        }
        return jdbc.query(
                "SELECT * FROM valuation_audit ORDER BY recorded_at DESC LIMIT ?",
                ROW_MAPPER, limit);
    }

    @Override
    public long count() {
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM valuation_audit", Long.class);
        return total == null ? 0L : total;
    }
}
