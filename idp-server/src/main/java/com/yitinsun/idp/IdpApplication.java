package com.yitinsun.idp;

import org.opensaml.core.config.InitializationService;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class IdpApplication {

    public static void main(String[] args) throws Exception {
        InitializationService.initialize();
        SpringApplication.run(IdpApplication.class, args);
    }
}
