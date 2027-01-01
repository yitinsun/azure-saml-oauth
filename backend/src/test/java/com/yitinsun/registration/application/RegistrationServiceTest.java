package com.yitinsun.registration.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.yitinsun.registration.api.RegistrationRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RegistrationServiceTest {

    private RegistrationService service;

    @BeforeEach
    void setUp() {
        service = new RegistrationService();
    }

    @Test
    void seedStoreContainsApprovedRecord() {
        RegistrationRecord seed = service.find("reg-1001").orElseThrow();
        assertEquals("APPROVED", seed.status());
        assertEquals("control-center-registration", seed.serviceName());
    }

    @Test
    void createAssignsOwnerAndPendingStatus() {
        RegistrationRecord created = service.create("claims-portal", "writer@examplecorp.com");
        assertTrue(created.id().startsWith("reg-"));
        assertEquals("writer@examplecorp.com", created.owner());
        assertEquals("PENDING_REVIEW", created.status());
        assertEquals("claims-portal", created.serviceName());
    }

    @Test
    void getUnknownIdIsEmpty() {
        assertTrue(service.find("missing").isEmpty());
    }

    @Test
    void deleteUnknownIdIsEmpty() {
        assertTrue(service.delete("missing").isEmpty());
    }

    @Test
    void approvePendingRecord() {
        RegistrationRecord created = service.create("claims-portal", "writer@examplecorp.com");
        RegistrationRecord approved = service.approve(created.id()).orElseThrow();
        assertEquals("APPROVED", approved.status());
        assertEquals(created.id(), approved.id());
    }

    @Test
    void approveUnknownIdIsEmpty() {
        assertTrue(service.approve("missing").isEmpty());
    }
}
