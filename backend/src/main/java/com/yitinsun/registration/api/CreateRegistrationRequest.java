package com.yitinsun.registration.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateRegistrationRequest(
        @NotBlank @Size(min = 2, max = 80) String serviceName) {
}
