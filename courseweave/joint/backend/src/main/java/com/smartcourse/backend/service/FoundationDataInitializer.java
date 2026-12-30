package com.smartcourse.backend.service;

import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name="smart-course.seed-foundation", havingValue="true")
@Component
public class FoundationDataInitializer implements CommandLineRunner {

    private final FoundationDataService foundationDataService;

    public FoundationDataInitializer(FoundationDataService foundationDataService) {
        this.foundationDataService = foundationDataService;
    }

    @Override
    public void run(String... args) {
        foundationDataService.ensureSeedData();
    }
}