package com.smartcourse.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class BackendApplication {

    public static void main(String[] args) {
        // Different domains have nested records named Filter, Review and Stats.
        var app = new SpringApplication(BackendApplication.class);
        app.setDefaultProperties(java.util.Map.of("springdoc.use-fqn", "true"));
        app.run(args);
    }

}
