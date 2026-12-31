package com.yitinsun.registration.config;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component
public class ObservabilityConfig {

    private final Counter samlLoginSuccess;
    private final Counter samlLoginFailure;
    private final Counter oauthTokenAccepted;
    private final Counter oauthTokenRejected;

    public ObservabilityConfig(MeterRegistry registry) {
        this.samlLoginSuccess = Counter.builder("saml.login.success").register(registry);
        this.samlLoginFailure = Counter.builder("saml.login.failure").register(registry);
        this.oauthTokenAccepted = Counter.builder("oauth.token.accepted").register(registry);
        this.oauthTokenRejected = Counter.builder("oauth.token.rejected").register(registry);
    }

    public void samlLoginSuccess() {
        samlLoginSuccess.increment();
    }

    public void samlLoginFailure() {
        samlLoginFailure.increment();
    }

    public void oauthTokenAccepted() {
        oauthTokenAccepted.increment();
    }

    public void oauthTokenRejected() {
        oauthTokenRejected.increment();
    }
}
