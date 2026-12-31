package com.yitinsun.registration.application;

import com.yitinsun.registration.api.RegistrationRecord;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

@Service
public class RegistrationService {

    private final ConcurrentHashMap<String, RegistrationRecord> store = new ConcurrentHashMap<>();

    public RegistrationService() {
        RegistrationRecord seed = new RegistrationRecord(
                "reg-1001",
                "control-center-registration",
                "admin@examplecorp.com",
                "APPROVED",
                Instant.parse("2026-12-01T10:00:00Z"));
        store.put(seed.id(), seed);
    }

    public List<RegistrationRecord> list() {
        return List.copyOf(store.values());
    }

    public Optional<RegistrationRecord> find(String id) {
        return Optional.ofNullable(store.get(id));
    }

    public RegistrationRecord create(String serviceName, String owner) {
        String id = "reg-" + UUID.randomUUID().toString().substring(0, 8);
        RegistrationRecord created = new RegistrationRecord(
                id,
                serviceName.trim(),
                owner,
                "PENDING_REVIEW",
                Instant.now());
        store.put(id, created);
        return created;
    }

    public Optional<RegistrationRecord> delete(String id) {
        return Optional.ofNullable(store.remove(id));
    }

    public Optional<RegistrationRecord> approve(String id) {
        RegistrationRecord existing = store.get(id);
        if (existing == null) {
            return Optional.empty();
        }
        RegistrationRecord approved = new RegistrationRecord(
                existing.id(),
                existing.serviceName(),
                existing.owner(),
                "APPROVED",
                existing.createdAt());
        store.put(id, approved);
        return Optional.of(approved);
    }

    public int size() {
        return store.size();
    }
}
