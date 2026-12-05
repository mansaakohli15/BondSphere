package com.bondsphere.audit;

import java.util.List;
import java.util.Optional;

/** Persistence abstraction for valuation audit records. */
public interface AuditStore {

    void save(AuditRecord record);

    Optional<AuditRecord> findById(String auditId);

    List<AuditRecord> recent(int limit);

    long count();
}
