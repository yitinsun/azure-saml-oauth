package com.yitinsun.registration.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI registrationOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Azure SAML OAuth API")
                        .version("0.1.0")
                        .description("SAML session status, public protocol catalog, and scoped registration records."))
                .servers(List.of(new Server().url("/").description("Same origin")));
    }
}
