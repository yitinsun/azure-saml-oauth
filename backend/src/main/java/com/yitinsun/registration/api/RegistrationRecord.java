package com.yitinsun.registration.api;

import java.time.Instant;

public record RegistrationRecord(
        String id,
        String serviceName,
        String owner,
        String status,
        Instant createdAt) {
}
