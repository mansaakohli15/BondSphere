package com.bondsphere.audit;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;

/** Thread-safe in-memory audit store for standalone CLI, tests and batch runs. */
public final class InMemoryAuditStore implements AuditStore {

    private final ConcurrentHashMap<String, AuditRecord> byId = new ConcurrentHashMap<>();
    private final ConcurrentLinkedDeque<String> order = new ConcurrentLinkedDeque<>();

    @Override
    public void save(AuditRecord record) {
        if (byId.putIfAbsent(record.auditId(), record) == null) {
            order.addFirst(record.auditId());
        } else {
            byId.put(record.auditId(), record);
        }
    }

    @Override
    public Optional<AuditRecord> findById(String auditId) {
        return Optional.ofNullable(byId.get(auditId));
    }

    @Override
    public List<AuditRecord> recent(int limit) {
        if (limit <= 0) {
            return List.of();
        }
        List<AuditRecord> result = new ArrayList<>(Math.min(limit, byId.size()));
        for (String id : order) {
            AuditRecord rec = byId.get(id);
            if (rec != null) {
                result.add(rec);
                if (result.size() >= limit) {
                    break;
                }
            }
        }
        return List.copyOf(result);
    }

    @Override
    public long count() {
        return byId.size();
    }
}
